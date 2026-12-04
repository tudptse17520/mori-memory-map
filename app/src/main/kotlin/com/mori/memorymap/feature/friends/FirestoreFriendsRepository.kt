package com.mori.memorymap.feature.friends

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.Flow
import android.graphics.Bitmap
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.mori.memorymap.feature.capture.decodeSampled
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.cloud.CloudStoreException
import com.mori.memorymap.feature.cloud.MoriFirestore
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Date
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import com.mori.memorymap.feature.map.MEMORY_VIEWS
import com.mori.memorymap.feature.map.memoryViewDocuments
import com.google.firebase.firestore.FirebaseFirestoreException

/**
 * [FriendsRepository] on Cloud Firestore (UI16 E2/E3). Reads always from the server. [uid]/[displayName] come from
 * Firebase Authentication's session at call time; [onCloudUse] marks the account so that account deletion cleans its
 * cloud data (UI16 D2). The display name is the only thing about the user that friends can read (no email).
 */
class FirestoreFriendsRepository(
    private val uid: () -> String?,
    private val displayName: () -> String?,
    private val onCloudUse: (String) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val firestore: () -> FirebaseFirestore = MoriFirestore::get,
) : FriendsRepository {
    private val people by lazy { android.util.LruCache<Pair<String, String>, FriendProfile>(96) }
    private fun me(): String = uid() ?: throw CloudStoreException(CloudFailure.PermissionDenied)

    override fun cachedProfile(pairId: String): FriendProfile? =
        uid()?.let { me -> chatPeer(pairId, me)?.let { other -> people.get(me to other) } }

    private fun rememberProfile(viewer: String, other: String, doc: DocumentSnapshot?, fallback: String? = null): FriendProfile {
        val key = viewer to other
        val profile = FriendProfile(other, doc?.getString("displayName") ?: fallback, doc?.getBlob("avatar")?.toBytes(),
            doc?.getTimestamp("avatarAt")?.toDate()?.time ?: 0L, doc?.getBoolean("plusBadge") == true, doc?.getString("birthday"))
        return people.get(key)?.takeIf { it == profile } ?: profile.also { if (uid() == viewer) people.put(key, it) }
    }

    /** 1–60 characters, as the rules require; an account without a name is shown as "Bạn Mori" (inferred). */
    private fun myName(): String = displayName()?.trim()?.take(60)?.ifEmpty { null } ?: FALLBACK_NAME

    private suspend fun <T> result(block: suspend () -> T): FriendsResult<T> = try {
        FriendsResult.Ok(MoriFirestore.call { block() })
    } catch (failure: CloudStoreException) {
        FriendsResult.Failed(failure.failure)
    }

    /** users/{me}: created once (createdAt = server time), then only the name and updatedAt change. */
    private suspend fun ensureProfile(me: String) {
        onCloudUse(me)
        val ref = firestore().collection("users").document(me)
        if (ref.get(Source.SERVER).await().exists()) {
            ref.update(mapOf("displayName" to myName(), "updatedAt" to FieldValue.serverTimestamp())).await()
        } else {
            ref.set(mapOf("displayName" to myName(), "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp())).await()
        }
    }

    /** users/{me}.plusBadge: what friends see; written only when it changes (see PlusBadgeSync). */
    override suspend fun setPlusBadge(uid: String, on: Boolean): FriendsResult<Unit> = result {
        val me = me()
        if (me != uid) throw CloudStoreException(CloudFailure.PermissionDenied)
        ensureProfile(me)
        firestore().collection("users").document(me)
            .update(mapOf("plusBadge" to on, "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    override suspend fun markActive(day: String): FriendsResult<Unit> = result {
        val me = me()
        ensureProfile(me)
        val ref = firestore().collection("users").document(me)
        @Suppress("UNCHECKED_CAST")
        val current = ref.get(Source.SERVER).await().get("activeDays") as? List<String>
        val next = ActiveDays.next(current, day)
        if (next != null) ref.update(mapOf("activeDays" to next, "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    override suspend fun writeSignals(
        device: com.mori.memorymap.feature.stats.DeviceInfo,
        stats: com.mori.memorymap.feature.stats.MemoryStats,
        health: com.mori.memorymap.feature.stats.HealthDelta,
        today: java.time.LocalDate,
    ): FriendsResult<Unit> = result {
        val me = me()
        onCloudUse(me)
        // signals/{me}, not the profile: friends can read the profile, only I and Mori Admin read this.
        val ref = firestore().collection("signals").document(me)
        val existing = (ref.get(Source.SERVER).await().get("health") as? Map<*, *>)?.keys?.filterIsInstance<String>()?.toSet().orEmpty()
        // A counter waiting since before the kept window is dropped, never written into a key that is being removed.
        val cutoff = today.minusDays(com.mori.memorymap.feature.stats.ProfileSignals.KEEP_DAYS - 1).toString()
        fun fresh(m: Map<String, Long>) = m.filterKeys { it.substringBefore('_') >= cutoff }
        val delta = com.mori.memorymap.feature.stats.HealthDelta(fresh(health.sessions), fresh(health.crashes), fresh(health.anrs))
        val health = mutableMapOf<String, Any>()
        com.mori.memorymap.feature.stats.ProfileSignals.prune(existing, delta, today).forEach { health[it] = FieldValue.delete() }
        for (key in delta.keys) {
            health[key] = buildMap<String, Any> {
                delta.sessions[key]?.let { put("s", FieldValue.increment(it)) }
                delta.crashes[key]?.let { put("c", FieldValue.increment(it)) }
                delta.anrs[key]?.let { put("a", FieldValue.increment(it)) }
            }
        }
        ref.set(mapOf("device" to device.toMap(), "stats" to stats.toMap(), "health" to health, "updatedAt" to FieldValue.serverTimestamp()),
            com.google.firebase.firestore.SetOptions.merge()).await()
    }

    override suspend fun writeOrigin(province: String?, source: String?): FriendsResult<Unit> = result {
        val me = me()
        onCloudUse(me)
        firestore().collection("signals").document(me).set(mapOf(
            "province" to (province?.take(40) ?: FieldValue.delete()), "source" to (source ?: FieldValue.delete()),
            "updatedAt" to FieldValue.serverTimestamp()), com.google.firebase.firestore.SetOptions.merge()).await()
    }

    override suspend fun createInvite(): FriendsResult<Invite> = result {
        val me = me()
        ensureProfile(me)
        val code = InviteCodes.generate()
        val expires = clock() + InviteCodes.LIFETIME_MILLIS - InviteCodes.CLOCK_MARGIN_MILLIS
        val db = firestore()
        val invite = db.collection("invites").document(code)
        val batch = db.batch()
        batch.set(invite, mapOf(
            "inviterUid" to me, "inviterName" to myName(), "createdAt" to FieldValue.serverTimestamp(),
            "expiresAt" to Timestamp(Date(expires)), "used" to false, "usedBy" to null,
        ))
        batch.set(invite.collection("appearance").document("plus"), mapOf("edition" to "plus"))
        batch.commit().await()
        Invite(code, expires)
    }

    override suspend fun redeem(input: String): RedeemResult {
        val code = InviteCodes.normalize(input) ?: return RedeemResult.Malformed
        return try {
            MoriFirestore.call {
                val me = me()
                val db = firestore()
                val invite = db.collection("invites").document(code).get(Source.SERVER).await()
                val inviter = invite.getString("inviterUid")
                val inviterName = invite.getString("inviterName")
                val expires = invite.getTimestamp("expiresAt")?.toDate()?.time ?: 0
                when {
                    !invite.exists() || inviter == null || inviterName == null -> RedeemResult.NotUsable
                    inviter == me -> RedeemResult.Own
                    invite.getBoolean("used") != false || expires <= clock() -> RedeemResult.NotUsable
                    myFriendships(me).any { it.id == pairOf(inviter, me) } -> RedeemResult.AlreadyFriends
                    else -> {
                        ensureProfile(me)
                        val batch = db.batch()
                        batch.update(invite.reference, mapOf("used" to true, "usedBy" to me))
                        batch.set(db.collection("friendships").document(pairOf(inviter, me)), mapOf(
                            "uids" to listOf(inviter, me).sorted(), "inviterUid" to inviter, "inviteeUid" to me,
                            "inviterName" to inviterName, "inviteeName" to myName(), "inviteCode" to code,
                            "status" to "pending", "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ))
                        batch.commit().await()
                        RedeemResult.Sent(inviterName)
                    }
                }
            }
        } catch (failure: CloudStoreException) {
            RedeemResult.Failed(failure.failure)
        }
    }

    private suspend fun myFriendships(me: String): List<DocumentSnapshot> =
        firestore().collection("friendships").whereArrayContains("uids", me).get(Source.SERVER).await().documents

    override suspend fun overview(): FriendsResult<FriendsOverview> = result { coroutineScope {
        val me = me()
        onCloudUse(me)
        val db = firestore()
        val pairs = async { myFriendships(me) }
        val owner = db.collection("users").document(me)
        val ownBlocks = async { owner.collection("blocks").get(Source.SERVER).await().documents.mapTo(hashSetOf()) { it.id } }
        val closeFriends = async { owner.collection("closeFriends").get(Source.SERVER).await().documents.mapTo(hashSetOf()) { it.id } }
        val sentDocs = async { db.collection("shares").whereEqualTo("fromUid", me).get(Source.SERVER).await().documents }
        val names = mutableMapOf<String, String>()
        val friends = mutableListOf<Friend>()
        val blocked = mutableListOf<Friend>()
        val requests = mutableListOf<FriendRequest>()
        val close = closeFriends.await()
        val blocks = ownBlocks.await()
        val cards = pairs.await().mapNotNull { pair ->
            val iInvited = pair.getString("inviterUid") == me
            val other = (pair.get("uids") as? List<*>)?.filterIsInstance<String>()?.firstOrNull { it != me } ?: return@mapNotNull null
            val snapshotName = pair.getString(if (iInvited) "inviteeName" else "inviterName").orEmpty()
            if (pair.getString("status") == "accepted") {
                async {
                    when {
                        other in blocks -> Friend(pair.id, other, snapshotName, chatAccess = ChatAccess.BlockedByMe)
                        else -> try {
                            // A readable profile already proves this pair has no block in either direction.
                            val doc = db.collection("users").document(other).get(Source.SERVER).await()
                            val profile = rememberProfile(me, other, doc, snapshotName)
                            Friend(pair.id, other, profile.name ?: snapshotName, plus = profile.plus, closeFriend = other in close)
                        } catch (denied: FirebaseFirestoreException) {
                            if (denied.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw denied
                            people.remove(me to other)
                            Friend(pair.id, other, snapshotName, chatAccess = ChatAccess.Unavailable)
                        }
                    }
                }
            } else {
                requests += FriendRequest(pair.id, snapshotName, incoming = iInvited)
                null
            }
        }
        for (friend in cards.awaitAll()) {
            names[friend.pairId] = friend.name
            if (friend.chatAccess == ChatAccess.Open) friends += friend else {
                people.remove(me to friend.uid)
                blocked += friend
            }
        }
        val received = friends.map { friend -> async {
            try {
                db.collection("shares").whereEqualTo("toUid", me).whereEqualTo("pairId", friend.pairId)
                    .get(Source.SERVER).await().documents.mapNotNull { share(it, incoming = true, names) }
            } catch (denied: FirebaseFirestoreException) {
                // A block can arrive as the list refreshes. Only this person's shared content is lost.
                if (denied.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw denied
                emptyList()
            }
        } }.awaitAll().flatten()
        if (uid() != me) throw CloudStoreException(CloudFailure.PermissionDenied)
        val sent = sentDocs.await().mapNotNull { share(it, incoming = false, names) }
        val counts = (received + sent).groupingBy { it.pairId }.eachCount()
        FriendsOverview(
            friends = friends.map { it.copy(sharedCount = counts[it.pairId] ?: 0) }.sortedBy { it.name.lowercase() },
            requests = requests.sortedBy { it.name.lowercase() },
            received = received.sortedByDescending { it.capturedAt },
            sent = sent.sortedByDescending { it.capturedAt },
            blockedChats = blocked.sortedBy { it.name.lowercase() },
        )
    } }

    override fun chatAccess(pairId: String): Flow<ChatAccess> = callbackFlow {
        val me = uid()
        val other = me?.let { chatPeer(pairId, it) }
        if (me == null || other == null) {
            trySend(ChatAccess.Unavailable)
            close()
            return@callbackFlow
        }
        val users = firestore().collection("users")
        val observed = arrayOf<Boolean?>(null, null)
        fun update(index: Int, exists: Boolean) {
            observed[index] = exists
            if (observed[0] != null && observed[1] != null) trySend(when {
                observed[0] == true -> ChatAccess.BlockedByMe
                observed[1] == true -> ChatAccess.Unavailable
                else -> ChatAccess.Open
            })
        }
        val mine = users.document(me).collection("blocks").document(other)
            .addSnapshotListener { doc, error -> if (doc != null || error != null) update(0, doc?.exists() == true) }
        val theirs = users.document(other).collection("blocks").document(me)
            .addSnapshotListener { doc, error -> if (doc != null || error != null) update(1, doc?.exists() == true) }
        awaitClose { mine.remove(); theirs.remove() }
    }

    private fun share(doc: DocumentSnapshot, incoming: Boolean, names: Map<String, String>): SharedMemory? {
        val pairId = doc.getString("pairId") ?: return null
        val location = doc.get("location") as? Map<*, *>
        return SharedMemory(
            id = doc.id,
            pairId = pairId,
            incoming = incoming,
            otherName = if (incoming) doc.getString("fromName").orEmpty() else names[pairId].orEmpty(),
            title = doc.getString("title"),
            note = doc.getString("note"),
            capturedAt = doc.getLong("capturedAt") ?: return null,
            placeName = doc.getString("placeName"),
            latitude = (location?.get("lat") as? Number)?.toDouble(),
            longitude = (location?.get("lon") as? Number)?.toDouble(),
            thumbnail = doc.getBlob("thumbnail")?.toBytes(),
            hidden = doc.getBoolean("hidden") == true,
            placeLock = doc.getBoolean("placeLock") == true && location != null,
            sentAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time,
        )
    }

    override fun profiles(uids: Set<String>): Flow<Map<String, FriendProfile>> = callbackFlow {
        val me = uid()
        if (me == null || uids.isEmpty()) { trySend(emptyMap()); awaitClose { }; return@callbackFlow }
        val now = java.util.concurrent.ConcurrentHashMap<String, FriendProfile>()
        uids.forEach { other -> people.get(me to other)?.let { now[other] = it } }
        if (now.isNotEmpty()) trySend(now.toMap())
        val registrations = uids.map { other ->
            firestore().collection("users").document(other).addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { doc, error ->
                if (uid() != me) return@addSnapshotListener
                if (error?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED || doc?.exists() == false && !doc.metadata.isFromCache) {
                    now.remove(other)
                    people.remove(me to other)
                } else if (doc?.exists() == true && !doc.metadata.isFromCache) {
                    now[other] = rememberProfile(me, other, doc, people.get(me to other)?.name)
                }
                trySend(now.toMap())
            }
        }
        awaitClose { registrations.forEach { it.remove() } }
    }

    override suspend fun myProfile(): FriendsResult<FriendProfile?> = result {
        val me = me()
        val doc = firestore().collection("users").document(me).get(Source.SERVER).await()
        if (!doc.exists()) null else FriendProfile(me, doc.getString("displayName"), doc.getBlob("avatar")?.toBytes(),
            doc.getTimestamp("avatarAt")?.toDate()?.time ?: 0L, doc.getBoolean("plusBadge") == true, doc.getString("birthday"))
    }

    override suspend fun setAvatar(jpeg: ByteArray?): FriendsResult<Unit> = result {
        if (jpeg != null && jpeg.size > AVATAR_MAX_BYTES) throw CloudStoreException(CloudFailure.Other)
        val me = me()
        ensureProfile(me)
        firestore().collection("users").document(me).update(if (jpeg == null) mapOf(
            "avatar" to FieldValue.delete(), "avatarAt" to FieldValue.delete(), "updatedAt" to FieldValue.serverTimestamp())
        else mapOf("avatar" to com.google.firebase.firestore.Blob.fromBytes(jpeg), "avatarAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    override suspend fun setSharedBirthday(monthDay: String?): FriendsResult<Unit> = result {
        val me = me()
        ensureProfile(me)
        firestore().collection("users").document(me).update(mapOf("birthday" to (monthDay ?: FieldValue.delete()),
            "updatedAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    override fun pairShares(pairId: String): Flow<List<SharedMemory>> = callbackFlow {
        val me = uid()
        if (me == null) { trySend(emptyList()); awaitClose { }; return@callbackFlow }
        var sent = emptyList<SharedMemory>()
        var received = emptyList<SharedMemory>()
        fun emit() = trySend((sent + received).sortedBy { it.sentAtMillis ?: Long.MAX_VALUE })
        val shares = firestore().collection("shares")
        val mine = shares.whereEqualTo("fromUid", me).whereEqualTo("pairId", pairId).addSnapshotListener { snapshot, error ->
            if (error != null) return@addSnapshotListener
            sent = snapshot?.documents.orEmpty().mapNotNull { share(it, incoming = false, emptyMap()) }; emit()
        }
        val theirs = shares.whereEqualTo("toUid", me).whereEqualTo("pairId", pairId).addSnapshotListener { snapshot, error ->
            if (error != null) return@addSnapshotListener
            received = snapshot?.documents.orEmpty().mapNotNull { share(it, incoming = true, emptyMap()) }; emit()
        }
        awaitClose { mine.remove(); theirs.remove() }
    }

    override suspend fun accept(pairId: String): FriendsResult<Unit> = result {
        firestore().collection("friendships").document(pairId)
            .update(mapOf("status" to "accepted", "updatedAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    override suspend fun remove(pairId: String): FriendsResult<Unit> = result {
        firestore().collection("friendships").document(pairId).delete().await()
        Unit
    }

    override suspend fun share(friend: Friend, draft: ShareDraft): FriendsResult<Unit> = when (val r = shareWithId(friend, draft)) {
        is FriendsResult.Ok -> FriendsResult.Ok(Unit)
        is FriendsResult.Failed -> r
    }

    override suspend fun shareWithId(friend: Friend, draft: ShareDraft): FriendsResult<String> = result {
        val me = me()
        onCloudUse(me)
        val fields = buildMap<String, Any?> {
            put("fromUid", me)
            put("toUid", friend.uid)
            put("pairId", pairOf(me, friend.uid))
            put("fromName", myName())
            put("title", draft.title?.take(200))
            put("note", draft.note?.take(2000))
            put("capturedAt", draft.capturedAt)
            put("memoryId", draft.memoryId) // UI17 C: found again (and revoked) when the memory is deleted
            put("placeName", draft.placeName?.take(200))
            if (draft.sendsLocation) put("location", mapOf("lat" to draft.latitude, "lon" to draft.longitude))
            if (draft.placeLock && draft.sendsLocation) put("placeLock", true)
            draft.thumbnail?.let { put("thumbnail", Blob.fromBytes(it)) }
            put("hidden", false)
            put("createdAt", FieldValue.serverTimestamp())
        }
        val id = UUID.randomUUID().toString().replace("-", "")
        firestore().collection("shares").document(id).set(fields).await()
        id
    }

    override suspend fun revoke(shareId: String): FriendsResult<Unit> = result {
        val share = firestore().collection("shares").document(shareId)
        // Its reactions go first (the rules let the sender remove them only while the share exists).
        val reactions = share.collection("reactions").get(Source.SERVER).await().documents
        if (reactions.isNotEmpty()) firestore().batch().apply { reactions.forEach { delete(it.reference) } }.commit().await()
        share.delete().await()
        Unit
    }

    override fun reactions(shareId: String): Flow<List<ShareReaction>> = callbackFlow {
        val me = uid()
        if (me == null) { trySend(emptyList()); close(); return@callbackFlow }
        val registration = firestore().collection("shares").document(shareId).collection("reactions")
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                trySend(snapshot?.documents.orEmpty().mapNotNull { doc ->
                    val emoji = doc.getString("emoji") ?: return@mapNotNull null
                    ShareReaction(doc.id, emoji, doc.id == me)
                })
            }
        awaitClose { registration.remove() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun memoryReactions(memoryId: String): Flow<MemoryReactions> = callbackFlow<List<Pair<String, String>>?> {
        val me = uid()
        if (me == null) { trySend(emptyList()); awaitClose { }; return@callbackFlow }
        // My own shares of this memory only (the rules let the sender read them); a failure is said, never "not shared".
        val registration = firestore().collection("shares").whereEqualTo("fromUid", me).whereEqualTo("memoryId", memoryId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { trySend(null); return@addSnapshotListener }
                trySend(snapshot?.documents.orEmpty().map { it.id to (it.getString("toUid") ?: "") })
            }
        awaitClose { registration.remove() }
    }.distinctUntilChanged().flatMapLatest { shares ->
        when {
            shares == null -> flowOf(MemoryReactions(loaded = true, failed = true))
            shares.isEmpty() -> flowOf(MemoryReactions(loaded = true))
            else -> {
                val people = shares.map { it.second }.filter { it.isNotEmpty() }.toSet()
                combine(combine(shares.map { (id, _) -> reactions(id).onStart { emit(emptyList()) } }) { it.toList() },
                    profiles(people).onStart { emit(emptyMap()) }) { perShare, profiles ->
                    MemoryReactions(loaded = true, shareIds = shares.map { it.first }, sharedWith = people.size,
                        friends = memoryReactionList(perShare, profiles.mapValues { it.value.name }))
                }
            }
        }
    }

    override suspend fun react(shareId: String, emoji: String?): FriendsResult<Unit> = result {
        val me = me()
        val mine = firestore().collection("shares").document(shareId).collection("reactions").document(me)
        if (emoji == null) mine.delete().await()
        else {
            require(emoji.isNotEmpty() && emoji.length <= REACTION_MAX_CHARS)
            mine.set(mapOf("fromUid" to me, "emoji" to emoji, "createdAt" to FieldValue.serverTimestamp())).await()
        }
        Unit
    }

    override suspend fun revokeSharesOf(memoryId: String): FriendsResult<Int> = result {
        val me = me()
        val album = firestore().collection("mapAlbums").document(me)
        firestore().batch().apply {
            com.mori.memorymap.feature.map.mapCircles.forEach { delete(album.collection(it).document(memoryId)) }
        }.commit().await()
        val viewed = firestore().collection(MEMORY_VIEWS).whereEqualTo("ownerUid", me).whereEqualTo("memoryId", memoryId)
            .memoryViewDocuments()
        for (chunk in viewed.chunked(400)) {
            firestore().batch().apply { chunk.forEach { delete(it.reference) } }.commit().await()
        }
        val found = firestore().collection("shares").whereEqualTo("fromUid", me).whereEqualTo("memoryId", memoryId)
            .get(Source.SERVER).await().documents
        if (found.isNotEmpty()) {
            val batch = firestore().batch()
            found.forEach { batch.delete(it.reference) }
            batch.commit().await()
        }
        found.size
    }

    override suspend fun setHidden(shareId: String, hidden: Boolean): FriendsResult<Unit> = result {
        firestore().collection("shares").document(shareId).update("hidden", hidden).await()
        Unit
    }

    private companion object {
        const val FALLBACK_NAME = "Bạn Mori"
    }
}

/**
 * The embedded thumbnail of [cover] (UI16 E4): decoded from pixels and re-encoded as JPEG (no EXIF, no GPS), as large
 * as fits 90 KB ([fitThumbnail]); null without a readable cover or when nothing fits.
 */
fun thumbnailOf(cover: File?): ByteArray? {
    val file = cover?.takeIf { it.isFile } ?: return null
    val source = decodeSampled(file, THUMBNAIL_STEPS.first().first) ?: return null
    return try {
        fitThumbnail { side, quality ->
            val scale = side.toFloat() / max(source.width, source.height)
            val bitmap = if (scale < 1f) Bitmap.createScaledBitmap(source, (source.width * scale).roundToInt().coerceAtLeast(1),
                (source.height * scale).roundToInt().coerceAtLeast(1), true) else source
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                if (bitmap !== source) bitmap.recycle()
                out.toByteArray()
            }
        }
    } finally {
        source.recycle()
    }
}
