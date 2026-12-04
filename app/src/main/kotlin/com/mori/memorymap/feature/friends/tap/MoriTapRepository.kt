package com.mori.memorymap.feature.friends.tap

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.cloud.CloudStoreException
import com.mori.memorymap.feature.cloud.MoriFirestore
import com.mori.memorymap.feature.friends.pairOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

internal data class TapPerson(val name: String, val avatar: ByteArray?)

internal data class TapMatch(
    val pair: String,
    val mine: TapPerson,
    val theirs: TapPerson,
    val iConfirmed: Boolean,
    val theyConfirmed: Boolean,
)

internal sealed interface TapUpdate {
    data object Waiting : TapUpdate
    data class Matched(val match: TapMatch) : TapUpdate
    data object Connected : TapUpdate
    data object Cancelled : TapUpdate
    data object Offline : TapUpdate
}

internal enum class TapExisting { Friends, Pending }

internal interface MoriTapRepository {
    suspend fun share(token: String)
    suspend fun claim(token: String)
    fun observe(token: String): Flow<TapUpdate>
    suspend fun existing(pair: String): TapExisting?
    suspend fun confirm(token: String)
    fun cancel(token: String)
}

internal class TapOwnSession : Exception()

internal class FirestoreMoriTapRepository(
    private val uid: () -> String?,
    private val displayName: () -> String?,
    private val onCloudUse: (String) -> Unit,
    private val scope: CoroutineScope,
) : MoriTapRepository {
    private fun me() = uid() ?: throw CloudStoreException(CloudFailure.PermissionDenied)
    private fun sessions() = MoriFirestore.get().collection("moriTapSessions")
    private fun friendships() = MoriFirestore.get().collection("friendships")

    /** A transaction has bounded retries and does not enqueue a write for delivery after going offline. */
    override suspend fun share(token: String) {
        val user = me()
        onCloudUse(user)
        MoriFirestore.call {
            MoriFirestore.get().runTransaction { tx ->
                val preview = ownPreview(tx, user)
                tx.set(sessions().document(token), mapOf(
                    "owner" to user, "peer" to null, "ownerPreview" to preview, "peerPreview" to null,
                    "ownerConfirmed" to false, "peerConfirmed" to false, "phase" to "open",
                    "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp(),
                ))
            }.await()
        }
    }

    override suspend fun claim(token: String) {
        val user = me()
        onCloudUse(user)
        val session = sessions().document(token)
        try {
            MoriFirestore.call {
                MoriFirestore.get().runTransaction { tx ->
                    val preview = ownPreview(tx, user)
                    tx.update(session, mapOf(
                        "peer" to user, "peerPreview" to preview, "updatedAt" to FieldValue.serverTimestamp(),
                    ))
                }.await()
            }
        } catch (failure: CloudStoreException) {
            if (failure.failure == CloudFailure.PermissionDenied) {
                val own = try {
                    MoriFirestore.call(timeoutMillis = 4_000) {
                        session.get(Source.SERVER).await().getString("owner") == user
                    }
                } catch (_: CloudStoreException) { false }
                if (own) throw TapOwnSession()
            }
            throw failure
        }
    }

    override fun observe(token: String): Flow<TapUpdate> = callbackFlow {
        val user = me()
        val registration = sessions().document(token).addSnapshotListener(MetadataChanges.INCLUDE) { doc, error ->
            when {
                error != null -> close(CloudStoreException(MoriFirestore.failureOf(error.code)))
                doc == null -> close(CloudStoreException(CloudFailure.Other))
                doc.metadata.hasPendingWrites() -> Unit
                doc.metadata.isFromCache -> trySend(TapUpdate.Offline)
                uid() != user -> close(CloudStoreException(CloudFailure.PermissionDenied))
                else -> when (doc.getString("phase")) {
                    "cancelled" -> trySend(TapUpdate.Cancelled)
                    "connected" -> trySend(TapUpdate.Connected)
                    "open" -> trySend(matchOf(doc, user)?.let(TapUpdate::Matched) ?: TapUpdate.Waiting)
                    else -> close(CloudStoreException(CloudFailure.Other))
                }
            }
        }
        awaitClose { registration.remove() }
    }

    override suspend fun existing(pair: String): TapExisting? = MoriFirestore.call {
        val doc = friendships().document(pair).get(Source.SERVER).await()
        when (doc.getString("status")) {
            "accepted" -> TapExisting.Friends
            "pending" -> TapExisting.Pending
            else -> null
        }
    }

    override suspend fun confirm(token: String) {
        val user = me()
        try {
            recordConsent(token, user)
        } catch (failure: CloudStoreException) {
            if (failure.failure != CloudFailure.PermissionDenied || uid() != user) throw failure
            // Rules can reject a stale first-consent write before the SDK sees a transaction conflict.
            val latest = MoriFirestore.call { sessions().document(token).get(Source.SERVER).await() }
            if (latest.getString("phase") == "connected") return
            if (latest.getString("phase") != "open") throw failure
            val match = matchOf(latest, user) ?: throw failure
            if (match.iConfirmed) return
            if (!match.theyConfirmed) throw failure
            recordConsent(token, user)
        }
    }

    private suspend fun recordConsent(token: String, user: String) {
        MoriFirestore.call {
            val ref = sessions().document(token)
            MoriFirestore.get().runTransaction { tx ->
                val doc = tx.get(ref)
                if (doc.getString("phase") == "connected") return@runTransaction
                if (doc.getString("phase") != "open") throw CloudStoreException(CloudFailure.PermissionDenied)
                val match = matchOf(doc, user) ?: throw CloudStoreException(CloudFailure.PermissionDenied)
                if (match.iConfirmed) return@runTransaction
                val owner = checkNotNull(doc.getString("owner"))
                val peer = checkNotNull(doc.getString("peer"))
                val update = mutableMapOf<String, Any?>(
                    (if (user == owner) "ownerConfirmed" else "peerConfirmed") to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (match.theyConfirmed) {
                    val ownerName = if (user == owner) match.mine.name else match.theirs.name
                    val peerName = if (user == peer) match.mine.name else match.theirs.name
                    tx.set(friendships().document(match.pair), mapOf(
                        "uids" to listOf(owner, peer).sorted(), "inviterUid" to owner, "inviteeUid" to peer,
                        "inviterName" to ownerName, "inviteeName" to peerName, "inviteCode" to token,
                        "status" to "accepted", "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp(),
                    ))
                    update.putAll(closedFields("connected"))
                }
                tx.update(ref, update)
            }.await()
        }
    }

    override fun cancel(token: String) {
        val user = uid() ?: return
        scope.launch {
            try {
                if (uid() != user) return@launch
                MoriFirestore.call(timeoutMillis = 5_000) {
                    MoriFirestore.get().runTransaction { tx ->
                        tx.update(sessions().document(token), closedFields("cancelled") +
                            ("updatedAt" to FieldValue.serverTimestamp()))
                    }.await()
                }
            } catch (_: CloudStoreException) {
                // If cancellation could not reach the server, the original 60-second expiry still applies.
            }
        }
    }

    private fun ownPreview(tx: Transaction, user: String): Map<String, Any?> {
        val ref = MoriFirestore.get().collection("users").document(user)
        val profile = tx.get(ref)
        val name = profile.getString("displayName") ?: displayName()?.trim()?.take(60)?.ifEmpty { null } ?: "Bạn Mori"
        if (!profile.exists()) {
            tx.set(ref, mapOf(
                "displayName" to name, "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp(),
            ))
        }
        return mapOf("name" to name, "avatar" to profile.getBlob("avatar"))
    }

    private fun matchOf(doc: DocumentSnapshot, user: String): TapMatch? {
        val owner = doc.getString("owner") ?: return null
        val peer = doc.getString("peer") ?: return null
        if (user != owner && user != peer) return null
        val local = if (user == owner) "owner" else "peer"
        val remote = if (user == owner) "peer" else "owner"
        fun preview(role: String) = TapPerson(
            checkNotNull(doc.getString("${role}Preview.name")), doc.getBlob("${role}Preview.avatar")?.toBytes(),
        )
        return TapMatch(pairOf(owner, peer), preview(local), preview(remote),
            doc.getBoolean("${local}Confirmed") == true, doc.getBoolean("${remote}Confirmed") == true)
    }

    private fun closedFields(phase: String): Map<String, Any?> =
        mapOf("phase" to phase, "ownerPreview" to null, "peerPreview" to null)
}
