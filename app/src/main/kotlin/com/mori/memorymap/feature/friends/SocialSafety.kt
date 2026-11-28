package com.mori.memorymap.feature.friends

import androidx.compose.runtime.Immutable
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.cloud.CloudStoreException
import com.mori.memorymap.feature.cloud.MoriFirestore
import kotlinx.coroutines.tasks.await

@Immutable
data class BlockedPerson(val uid: String, val name: String?)
@Immutable
data class SafetyLists(val blocked: List<BlockedPerson> = emptyList(), val close: Set<String> = emptySet())
enum class ReportReason(val wire: String) { Harassment("harassment"), Inappropriate("inappropriate"), Spam("spam"), Other("other") }

/** Private safety lists and write-once moderation reports; every success is a server acknowledgement. */
interface SocialSafetyRepository {
    suspend fun lists(): FriendsResult<SafetyLists>
    suspend fun saveCloseFriends(selected: Set<String>): FriendsResult<Unit>
    suspend fun block(friend: Friend): FriendsResult<Unit>
    suspend fun unblock(uid: String): FriendsResult<Unit>
    suspend fun report(targetUid: String, reason: ReportReason, shareId: String? = null): FriendsResult<Unit>
}

class FirestoreSocialSafetyRepository(
    private val uid: () -> String?,
    private val onCloudUse: (String) -> Unit,
    private val firestore: () -> FirebaseFirestore = MoriFirestore::get,
) : SocialSafetyRepository {
    private fun me(): String = (uid() ?: throw CloudStoreException(CloudFailure.PermissionDenied)).also(onCloudUse)
    private suspend fun <T> result(block: suspend () -> T): FriendsResult<T> = try {
        FriendsResult.Ok(MoriFirestore.call { block() })
    } catch (e: CloudStoreException) { FriendsResult.Failed(e.failure) }

    override suspend fun lists(): FriendsResult<SafetyLists> = result {
        val mine = firestore().collection("users").document(me())
        val blocks = mine.collection("blocks").get(Source.SERVER).await().documents
        val close = mine.collection("closeFriends").get(Source.SERVER).await().documents
        SafetyLists(blocks.map { BlockedPerson(it.id, it.getString("displayName")) }, close.map { it.id }.toSet())
    }

    override suspend fun saveCloseFriends(selected: Set<String>): FriendsResult<Unit> = result {
        val db = firestore()
        val list = db.collection("users").document(me()).collection("closeFriends")
        val current = list.get(Source.SERVER).await().documents.map { it.id }.toSet()
        // Chunk only if necessary; on partial failure no success is returned. Retrying reconciles actual server data.
        val changes = (current - selected).map { it to false } + (selected - current).map { it to true }
        for (chunk in changes.chunked(400)) {
            val batch = db.batch()
            for ((other, add) in chunk) {
                if (add) batch.set(list.document(other), mapOf("createdAt" to FieldValue.serverTimestamp()))
                else batch.delete(list.document(other))
            }
            batch.commit().await()
        }
    }

    override suspend fun block(friend: Friend): FriendsResult<Unit> = result {
        val me = me()
        if (friend.uid == me || pairOf(me, friend.uid) != friend.pairId) throw CloudStoreException(CloudFailure.PermissionDenied)
        val db = firestore()
        val mine = db.collection("users").document(me)
        val block = mine.collection("blocks").document(friend.uid)
        // An earlier acknowledged batch may have completed before a process/network interruption.
        if (!block.get(Source.SERVER).await().exists()) {
            db.batch().also { batch ->
                batch.set(block, mapOf("createdAt" to FieldValue.serverTimestamp(), "displayName" to friend.name.take(60)))
                batch.delete(mine.collection("closeFriends").document(friend.uid))
                // Keep the accepted pair as proof of who may read the conversation's history.
            }.commit().await()
        }
    }

    override suspend fun unblock(uid: String): FriendsResult<Unit> = result {
        firestore().collection("users").document(me()).collection("blocks").document(uid).delete().await()
    }

    override suspend fun report(targetUid: String, reason: ReportReason, shareId: String?): FriendsResult<Unit> = result {
        val me = me()
        if (targetUid == me) throw CloudStoreException(CloudFailure.PermissionDenied)
        firestore().collection("reports").document("${me}_$targetUid").set(mapOf(
            "reporterUid" to me, "targetUid" to targetUid, "shareId" to shareId,
            "reason" to reason.wire, "createdAt" to FieldValue.serverTimestamp(),
        )).await()
    }
}
