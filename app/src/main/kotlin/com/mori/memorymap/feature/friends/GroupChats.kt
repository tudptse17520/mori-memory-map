package com.mori.memorymap.feature.friends

import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.cloud.CloudStoreException
import com.mori.memorymap.feature.cloud.MoriFirestore
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

@Immutable
internal data class GroupMember(val uid: String, val name: String, val joinedAt: Timestamp)

@Immutable
internal data class GroupRoom(
    val id: String,
    val name: String,
    val owner: String,
    val members: List<GroupMember>,
    val moderators: Set<String>,
    val mine: String,
    val membersCanInvite: Boolean,
    val membersCanWrite: Boolean,
    val showHistory: Boolean,
    val pinned: String?,
    val createdAt: Long,
    /** The group's look, set by any member: a [ChatThemes] id, the one-tap quick reaction, the group photo. */
    val theme: String = "mori",
    val quick: String = DEFAULT_GROUP_QUICK,
    val photo: ByteArray? = null,
) {
    val manages get() = mine == owner || mine in moderators
    val canInvite get() = membersCanInvite || manages
    val awaitingMember get() = members.size < 2
    val canWrite get() = !awaitingMember && (membersCanWrite || manages)
}

@Immutable
internal data class GroupInvitation(
    val id: String, val roomId: String, val roomName: String, val fromName: String, val createdAt: Long,
)

@Immutable
internal data class GroupMessage(
    val id: String, val uid: String, val author: String, val body: String, val replyTo: String?, val edited: Boolean,
    val reactions: Map<String, String>, val sentAt: Long,
    /** A small JPEG (at most [CHAT_PHOTO_MAX_BYTES]); the text may then be empty. */
    val photo: ByteArray? = null,
    /** A poll whose question is [body]; [votes] holds each member's chosen option indexes. */
    val poll: GroupPoll? = null,
    val votes: Map<String, List<Int>> = emptyMap(),
    /** Shown at once on my side until the server has it ("Đang gửi"). */
    val pending: Boolean = false,
)

@Immutable
internal data class GroupPoll(val options: List<String>, val multi: Boolean)

internal const val DEFAULT_GROUP_QUICK = "❤️"
internal const val GROUP_PHOTO_MAX_BYTES = 40_960
internal const val GROUP_POLL_MAX_OPTIONS = 10

internal fun groupChatId() = UUID.randomUUID().toString().replace("-", "").take(20)
internal const val GROUP_ROOMS = "groupChats"
internal const val GROUP_INVITATIONS = "groupChatInvites"
internal const val GROUP_READD_BLOCKS = "groupChatReaddBlocks"
internal const val GROUP_REACTION_RECORDS = "groupChatReactionRecords"

internal class GroupChatRepository(
    private val uid: () -> String?,
    private val name: () -> String?,
    private val markUsed: (String) -> Unit,
    private val firestore: () -> FirebaseFirestore = MoriFirestore::get,
) {
    private val rooms get() = firestore().collection(GROUP_ROOMS)
    private val invites get() = firestore().collection(GROUP_INVITATIONS)
    private fun uidOrThrow() = uid() ?: throw CloudStoreException(CloudFailure.PermissionDenied)
    private fun myName() = name()?.trim()?.take(60)?.takeIf { it.isNotBlank() } ?: "Mori"
    private fun membership(name: String = myName()) = mapOf("name" to name, "joinedAt" to FieldValue.serverTimestamp())

    fun groups(): Flow<FriendsResult<List<GroupRoom>>> = serverQuery {
        val me = uidOrThrow()
        rooms.whereArrayContains("memberIds", me) to { rows: List<DocumentSnapshot> ->
            rows.mapNotNull { it.room(me) }.sortedByDescending(GroupRoom::createdAt)
        }
    }

    fun incoming(): Flow<FriendsResult<List<GroupInvitation>>> = serverQuery {
        val me = uidOrThrow()
        invites.whereEqualTo("targetUid", me) to { rows: List<DocumentSnapshot> ->
            rows.mapNotNull { row ->
                val id = row.getString("roomId") ?: return@mapNotNull null
                val at = row.getTimestamp("createdAt")?.toDate()?.time ?: return@mapNotNull null
                if (System.currentTimeMillis() - at > INVITE_LIFETIME) return@mapNotNull null
                GroupInvitation(row.id, id, row.getString("roomName").orEmpty(), row.getString("fromName").orEmpty(), at)
            }.sortedByDescending(GroupInvitation::createdAt)
        }
    }

    fun room(id: String): Flow<FriendsResult<GroupRoom>> = callbackFlow {
        val me = uid()
        if (me == null || !GROUP_ID.matches(id)) {
            trySend(FriendsResult.Failed(CloudFailure.PermissionDenied))
            return@callbackFlow
        }
        val listener = rooms.document(id).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            when {
                uid() != me -> trySend(FriendsResult.Failed(CloudFailure.PermissionDenied))
                error != null -> trySend(FriendsResult.Failed(MoriFirestore.failureOf(error.code)))
                snapshot == null || snapshot.metadata.hasPendingWrites() -> Unit
                snapshot.metadata.isFromCache -> trySend(FriendsResult.Failed(CloudFailure.Offline))
                else -> trySend(snapshot.room(me)?.let { FriendsResult.Ok(it) }
                    ?: FriendsResult.Failed(CloudFailure.PermissionDenied))
            }
        }
        awaitClose { listener.remove() }
    }

    fun messages(room: GroupRoom): Flow<FriendsResult<List<GroupMessage>>> = serverQuery {
        val mine = room.members.first { it.uid == room.mine }
        val from = rooms.document(room.id).collection("messages")
        val query = if (room.showHistory) from else from.whereGreaterThanOrEqualTo("createdAt", mine.joinedAt)
        query.orderBy("createdAt", Query.Direction.DESCENDING).limit(100) to { rows: List<DocumentSnapshot> ->
            rows.mapNotNull { it.message() }.asReversed()
        }
    }

    suspend fun load(id: String): FriendsResult<GroupRoom> = result {
        rooms.document(id).get(Source.SERVER).await().room(uidOrThrow())
            ?: throw CloudStoreException(CloudFailure.PermissionDenied)
    }

    suspend fun create(id: String, proposed: String, firstFriend: Friend): FriendsResult<Unit> = write { db, me ->
        val title = proposed.trim()
        val ref = rooms.document(id)
        val target = firstFriend.uid
        if (title.isEmpty() || title.length > 60 || target == me) throw CloudStoreException(CloudFailure.Other)
        try {
            db.runTransaction { tx ->
                tx.set(ref, mapOf("name" to title, "owner" to me, "memberIds" to listOf(me, target),
                    "members" to mapOf(me to membership(), target to membership(firstFriend.name)),
                    "moderators" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(), "membersCanInvite" to true,
                    "membersCanWrite" to true, "showHistory" to false, "pinnedMessage" to null))
                Unit
            }.await()
        } catch (denied: FirebaseFirestoreException) {
            val alreadyMade = if (denied.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                runCatching { ref.get(Source.SERVER).await().room(me) }.getOrNull() else null
            if (alreadyMade?.owner != me || alreadyMade.name != title) throw denied
        }
    }

    suspend fun addFriend(roomId: String, friend: Friend): FriendsResult<Unit> = editRoom(roomId) { room, ref, tx ->
        if (room.members.none { it.uid == friend.uid }) {
            tx.update(ref, FieldPath.of("members", friend.uid), membership(friend.name),
                FieldPath.of("memberIds"), FieldValue.arrayUnion(friend.uid))
        }
    }

    suspend fun invite(room: GroupRoom, friend: Friend): FriendsResult<Unit> = write { db, me ->
        val ref = invites.document(room.id + ":" + friend.uid)
        val sender = room.members.firstOrNull { it.uid == me } ?: throw CloudStoreException(CloudFailure.PermissionDenied)
        try {
            db.runTransaction { tx ->
                tx.set(ref, inviteFields(room.id, room.name, friend.uid, me, sender.name))
                Unit
            }.await()
        } catch (denied: FirebaseFirestoreException) {
            val existing = if (denied.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                runCatching { ref.get(Source.SERVER).await() }.getOrNull() else null
            if (existing?.getString("fromUid") != me) throw denied
        }
    }

    suspend fun reply(invitation: GroupInvitation, accept: Boolean): FriendsResult<Unit> = write { db, me ->
        val ref = invites.document(invitation.id)
        db.runTransaction { tx ->
            val recorded = tx.get(ref)
            val roomId = recorded.getString("roomId") ?: throw noAccess()
            if (roomId != invitation.roomId || recorded.getString("targetUid") != me) {
                throw FirebaseFirestoreException("Invitation unavailable", FirebaseFirestoreException.Code.PERMISSION_DENIED)
            }
            if (accept) tx.update(rooms.document(roomId), FieldPath.of("members", me), membership(),
                FieldPath.of("memberIds"), FieldValue.arrayUnion(me))
            tx.delete(ref)
            Unit
        }.await()
    }

    private fun inviteFields(room: String, title: String, target: String, from: String, senderName: String) =
        mapOf("roomId" to room, "roomName" to title, "targetUid" to target, "fromUid" to from, "fromName" to senderName,
            "createdAt" to FieldValue.serverTimestamp())

    suspend fun send(roomId: String, id: String, body: String, replyTo: String?, photo: ByteArray? = null,
        poll: GroupPoll? = null): FriendsResult<Unit> = write { db, me ->
        val text = (if (photo != null && body.isBlank()) "" else chatSendable(body))?.takeIf { it.length <= 2000 }
            ?: throw CloudStoreException(CloudFailure.Other)
        if (photo != null && photo.size > CHAT_PHOTO_MAX_BYTES) throw CloudStoreException(CloudFailure.Other)
        if (poll != null && (poll.options.size !in 2..GROUP_POLL_MAX_OPTIONS || poll.options.any { it.isBlank() || it.length > 80 })) {
            throw CloudStoreException(CloudFailure.Other)
        }
        val ref = rooms.document(roomId)
        val message = ref.collection("messages").document(id)
        db.runTransaction { tx ->
            val group = tx.get(ref).room(me)
            val author = group?.takeIf(GroupRoom::canWrite)?.members?.firstOrNull { it.uid == me } ?: throw noAccess()
            if (!tx.get(message).exists()) {
                tx.set(message, buildMap {
                    put("fromUid", me); put("author", author.name); put("text", text)
                    put("createdAt", FieldValue.serverTimestamp()); put("editedAt", null); put("replyTo", replyTo)
                    put("reactions", emptyMap<String, String>())
                    photo?.let { put("photo", Blob.fromBytes(it)) }
                    poll?.let {
                        put("poll", mapOf("options" to it.options, "multi" to it.multi))
                        put("votes", emptyMap<String, Any>())
                    }
                })
            }
            Unit
        }.await()
    }

    suspend fun react(roomId: String, id: String, emoji: String?): FriendsResult<Unit> = editRoom(roomId) { room, ref, tx ->
        val message = ref.collection("messages").document(id)
        val record = firestore().collection(GROUP_REACTION_RECORDS).document(roomId + ":" + id + ":" + room.mine)
        tx.update(message, FieldPath.of("reactions", room.mine), emoji ?: FieldValue.delete())
        if (emoji == null) tx.delete(record)
        else tx.set(record, mapOf("roomId" to roomId, "messageId" to id, "fromUid" to room.mine))
    }

    /** My choice in a poll: option indexes, or null to take my vote back. */
    suspend fun vote(roomId: String, id: String, choice: List<Int>?): FriendsResult<Unit> = editRoom(roomId) { room, ref, tx ->
        tx.update(ref.collection("messages").document(id), FieldPath.of("votes", room.mine),
            choice?.distinct()?.sorted()?.takeIf { it.isNotEmpty() } ?: FieldValue.delete())
    }

    /** The group's look (theme, quick reaction, photo): any member may change it. */
    suspend fun restyle(roomId: String, changes: Map<String, Any?>): FriendsResult<Unit> = editRoom(roomId) { _, ref, tx ->
        tx.update(ref, changes.mapValues { (_, v) -> if (v is ByteArray) Blob.fromBytes(v) else v })
    }

    /** The newest message I can see in [room] (the inbox's preview), null when none. */
    fun latest(room: GroupRoom): Flow<GroupMessage?> = callbackFlow {
        val mine = room.members.firstOrNull { it.uid == room.mine }
        if (uid() == null || mine == null) { trySend(null); awaitClose { }; return@callbackFlow }
        val from = rooms.document(room.id).collection("messages")
        val query = (if (room.showHistory) from else from.whereGreaterThanOrEqualTo("createdAt", mine.joinedAt))
            .orderBy("createdAt", Query.Direction.DESCENDING).limit(1)
        val listener = query.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null || snapshot.metadata.hasPendingWrites()) return@addSnapshotListener
            trySend(snapshot.documents.firstOrNull()?.message())
        }
        awaitClose { listener.remove() }
    }

    /** How far each member has read (uid to millis), for "Đã xem". */
    fun reads(roomId: String): Flow<Map<String, Long>> = subcollection(roomId, "reads") { it.getTimestamp("at")?.toDate()?.time }

    suspend fun markRead(roomId: String): FriendsResult<Unit> = result {
        val me = uidOrThrow()
        rooms.document(roomId).collection("reads").document(me).set(mapOf("at" to FieldValue.serverTimestamp())).await()
        Unit
    }

    /** Nicknames inside the group (uid to nickname). */
    fun nicknames(roomId: String): Flow<Map<String, String>> = subcollection(roomId, "nicknames") { it.getString("nick") }

    suspend fun nickname(roomId: String, member: String, nick: String?): FriendsResult<Unit> = write { _, me ->
        val ref = rooms.document(roomId).collection("nicknames").document(member)
        val clean = nick?.trim()?.take(40)?.takeIf { it.isNotEmpty() }
        if (clean == null) ref.delete().await()
        else ref.set(mapOf("nick" to clean, "by" to me, "at" to FieldValue.serverTimestamp())).await()
    }

    /** The owner leaves, handing the group to [heir] in the same write. */
    suspend fun ownerLeave(roomId: String, heir: String): FriendsResult<Unit> = editRoom(roomId) { room, ref, tx ->
        if (room.mine != room.owner || heir == room.mine || room.members.none { it.uid == heir }) throw noAccess()
        tx.update(ref, FieldPath.of("owner"), heir, FieldPath.of("moderators"), (room.moderators - heir).sorted(),
            FieldPath.of("members", room.mine), FieldValue.delete(), FieldPath.of("memberIds"), FieldValue.arrayRemove(room.mine))
    }

    /** Deletes the group when its owner is the last one in it. */
    suspend fun deleteAlone(roomId: String): FriendsResult<Unit> = write { _, _ ->
        rooms.document(roomId).delete().await()
    }

    private fun <T : Any> subcollection(roomId: String, name: String, value: (DocumentSnapshot) -> T?): Flow<Map<String, T>> = callbackFlow {
        if (uid() == null || !GROUP_ID.matches(roomId)) { trySend(emptyMap()); awaitClose { }; return@callbackFlow }
        val listener = rooms.document(roomId).collection(name).addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            trySend(snapshot.documents.mapNotNull { doc -> value(doc)?.let { doc.id to it } }.toMap())
        }
        awaitClose { listener.remove() }
    }

    suspend fun edit(roomId: String, id: String, body: String): FriendsResult<Unit> = editRoom(roomId) { _, ref, tx ->
        val text = chatSendable(body)?.takeIf { it.length <= 2000 } ?: throw noAccess()
        tx.update(ref.collection("messages").document(id), mapOf("text" to text, "editedAt" to FieldValue.serverTimestamp()))
    }

    suspend fun removeMessage(roomId: String, id: String): FriendsResult<Unit> = editRoom(roomId) { _, ref, tx ->
        tx.delete(ref.collection("messages").document(id))
    }

    suspend fun settings(roomId: String, changes: Map<String, Any?>): FriendsResult<Unit> = editRoom(roomId) { _, ref, tx ->
        tx.update(ref, changes)
    }

    suspend fun removeMember(roomId: String, member: String, blockReadd: Boolean = false): FriendsResult<Unit> = editRoom(roomId) { room, ref, tx ->
        if (blockReadd && member == room.mine) {
            val block = firestore().collection(GROUP_READD_BLOCKS).document(roomId + ":" + member)
            tx.set(block, mapOf("roomId" to roomId, "uid" to member, "createdAt" to FieldValue.serverTimestamp()))
        }
        tx.update(ref, FieldPath.of("members", member), FieldValue.delete(),
            FieldPath.of("memberIds"), FieldValue.arrayRemove(member),
            FieldPath.of("moderators"), FieldValue.arrayRemove(member))
    }

    suspend fun toggleModerator(roomId: String, member: String): FriendsResult<Unit> = editRoom(roomId) { room, ref, tx ->
        val current = room.moderators
        tx.update(ref, "moderators", if (member in current) (current - member).sorted() else (current + member).sorted())
    }

    suspend fun transfer(roomId: String, member: String): FriendsResult<Unit> = editRoom(roomId) { room, ref, tx ->
        tx.update(ref, mapOf("owner" to member, "moderators" to (room.moderators - member).sorted()))
    }

    private suspend fun editRoom(
        roomId: String,
        change: (GroupRoom, DocumentReference, Transaction) -> Unit,
    ): FriendsResult<Unit> = write { db, me ->
        val ref = rooms.document(roomId)
        db.runTransaction { tx ->
            val room = tx.get(ref).room(me) ?: throw noAccess()
            change(room, ref, tx)
        }.await()
    }

    private suspend fun write(block: suspend (FirebaseFirestore, String) -> Unit): FriendsResult<Unit> = result {
        val me = uidOrThrow()
        markUsed(me)
        block(firestore(), me)
    }

    private suspend fun <T> result(block: suspend () -> T): FriendsResult<T> =
        try {
            FriendsResult.Ok(MoriFirestore.call { block() })
        } catch (failure: CloudStoreException) {
            FriendsResult.Failed(failure.failure)
        }

    private fun <T> serverQuery(query: () -> Pair<Query, (List<DocumentSnapshot>) -> T>): Flow<FriendsResult<T>> = callbackFlow {
        val me = uid()
        if (me == null) {
            trySend(FriendsResult.Failed(CloudFailure.PermissionDenied))
            return@callbackFlow
        }
        val (source, decode) = query()
        val listener = source.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            when {
                uid() != me -> trySend(FriendsResult.Failed(CloudFailure.PermissionDenied))
                error != null -> trySend(FriendsResult.Failed(MoriFirestore.failureOf(error.code)))
                snapshot == null || snapshot.metadata.hasPendingWrites() -> Unit
                snapshot.metadata.isFromCache -> trySend(FriendsResult.Failed(CloudFailure.Offline))
                else -> trySend(FriendsResult.Ok(decode(snapshot.documents)))
            }
        }
        awaitClose { listener.remove() }
    }

    private fun DocumentSnapshot.room(me: String): GroupRoom? {
        val owner = getString("owner") ?: return null
        val ids = (get("memberIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
        if (me !in ids) return null
        val details = get("members") as? Map<*, *> ?: return null
        val members = ids.mapNotNull { id ->
            val member = details[id] as? Map<*, *> ?: return@mapNotNull null
            val joined = member["joinedAt"] as? Timestamp ?: return@mapNotNull null
            GroupMember(id, member["name"] as? String ?: "Mori", joined)
        }
        if (members.none { it.uid == me }) return null
        return GroupRoom(id, getString("name").orEmpty(), owner, members,
            (get("moderators") as? List<*>)?.filterIsInstance<String>().orEmpty().toSet(),
            me, getBoolean("membersCanInvite") == true, getBoolean("membersCanWrite") == true,
            getBoolean("showHistory") == true, getString("pinnedMessage"), getTimestamp("createdAt")?.toDate()?.time ?: 0,
            getString("theme") ?: "mori", getString("quick")?.takeIf { it.isNotEmpty() } ?: DEFAULT_GROUP_QUICK,
            getBlob("photo")?.toBytes())
    }

    private fun DocumentSnapshot.message(): GroupMessage? {
        val uid = getString("fromUid") ?: return null
        val text = getString("text") ?: return null
        val reactions = (get("reactions") as? Map<*, *>)?.entries.orEmpty().mapNotNull { (key, value) ->
            if (key is String && value is String) key to value else null
        }.toMap()
        val poll = (get("poll") as? Map<*, *>)?.let { p ->
            val options = (p["options"] as? List<*>)?.filterIsInstance<String>().orEmpty()
            if (options.size < 2) null else GroupPoll(options, p["multi"] == true)
        }
        val votes = (get("votes") as? Map<*, *>)?.entries.orEmpty().mapNotNull { (key, value) ->
            if (key !is String || value !is List<*>) null else key to value.mapNotNull { (it as? Number)?.toInt() }
        }.toMap()
        return GroupMessage(id, uid, getString("author").orEmpty(), text, getString("replyTo"),
            getTimestamp("editedAt") != null, reactions, getTimestamp("createdAt")?.toDate()?.time ?: 0,
            getBlob("photo")?.toBytes(), poll, votes)
    }

    private fun noAccess() = FirebaseFirestoreException("Group access unavailable", FirebaseFirestoreException.Code.PERMISSION_DENIED)

    private companion object {
        val GROUP_ID = Regex("[A-Za-z0-9]{20}")
        const val INVITE_LIFETIME = 7 * 24 * 60 * 60 * 1000L
    }
}
