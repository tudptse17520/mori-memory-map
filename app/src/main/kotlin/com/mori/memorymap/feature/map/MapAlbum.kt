package com.mori.memorymap.feature.map

import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.cloud.CloudStoreException
import com.mori.memorymap.feature.cloud.MoriFirestore
import com.mori.memorymap.feature.friends.FriendProfile
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.friends.ShareDraft
import com.mori.memorymap.feature.friends.ChatRepository
import com.mori.memorymap.feature.friends.MapReplyPrefix
import com.mori.memorymap.feature.friends.chatSendable
import com.mori.memorymap.feature.friends.mapReplyMemoryId
import com.mori.memorymap.feature.friends.pairOf
import com.mori.memorymap.feature.memory.Audience
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await

internal val mapCircles = listOf("friendsPins", "closePins")

internal const val MAP_REACTIONS = "mapMemoryReactions"

internal data class MapMemoryReaction(
    val ownerUid: String,
    val memoryId: String,
    val actorUid: String,
    val emoji: String,
    val at: Long,
    val actorName: String? = null,
) {
    val pinId get() = "$ownerUid/$memoryId"
}

internal data class MapReactionFeed(
    val received: Map<String, List<MapMemoryReaction>> = emptyMap(),
    val sent: Map<String, MapMemoryReaction> = emptyMap(),
)

internal interface MapAlbum {
    suspend fun viewers(id: String): FriendsResult<Set<String>>
    suspend fun publish(draft: ShareDraft, group: Audience, viewers: Set<String>): FriendsResult<Unit>
}

internal class FirestoreMapAlbum(
    private val uid: () -> String?,
    private val name: () -> String?,
    private val markUsed: (String) -> Unit,
    private val profiles: (Set<String>) -> Flow<Map<String, FriendProfile>>,
    private val firestore: () -> FirebaseFirestore = MoriFirestore::get,
) : MapAlbum {
    private fun owner() = uid() ?: throw CloudStoreException(CloudFailure.PermissionDenied)
    private fun album(owner: String) = firestore().collection("mapAlbums").document(owner)

    private suspend fun <T> result(block: suspend () -> T): FriendsResult<T> = try {
        FriendsResult.Ok(MoriFirestore.call { block() })
    } catch (e: CloudStoreException) { FriendsResult.Failed(e.failure) }

    override suspend fun viewers(id: String) = result {
        val album = album(owner())
        mapCircles.flatMap { circle ->
            val doc = album.collection(circle).document(id).get(Source.SERVER).await()
            (doc.get("viewers") as? List<*>)?.filterIsInstance<String>().orEmpty()
        }.toSet()
    }

    override suspend fun publish(draft: ShareDraft, group: Audience, viewers: Set<String>) = result {
        val me = owner()
        val album = album(me)
        val batch = firestore().batch()
        val visible = when (group) {
            Audience.Private -> null
            Audience.CloseFriends -> "closePins"
            Audience.Friends -> "friendsPins"
        }
        for (circle in mapCircles) {
            val doc = album.collection(circle).document(draft.memoryId)
            if (circle != visible) batch.delete(doc) else {
                if (viewers.isEmpty() || draft.latitude == null || draft.longitude == null)
                    throw CloudStoreException(CloudFailure.Other)
                val fields = mutableMapOf<String, Any?>("viewers" to viewers.sorted(), "name" to
                    (name()?.trim()?.take(60)?.takeIf { it.isNotEmpty() } ?: "Mori"), "capturedAt" to draft.capturedAt,
                    "title" to draft.title?.take(200), "place" to draft.placeName?.take(200),
                    "location" to mapOf("lat" to draft.latitude, "lon" to draft.longitude))
                draft.thumbnail?.let { fields["photo"] = Blob.fromBytes(it) }
                batch.set(doc, fields)
            }
        }
        markUsed(me)
        batch.commit().await()
        Unit
    }

    suspend fun react(viewer: String, pin: FriendMemoryPin, emoji: String?) = result {
        val me = owner()
        val memoryId = pin.shareId.substringAfter('/')
        if (me != viewer || !pin.shareId.startsWith("${pin.authorUid}/") ||
            pin.circle !in mapCircles || '/' in memoryId || pin.authorUid == me) {
            throw CloudStoreException(CloudFailure.PermissionDenied)
        }
        val ref = firestore().collection(MAP_REACTIONS).document("${pin.authorUid}:$memoryId:$me")
        if (emoji == null) ref.delete().await() else ref.set(mapOf(
            "ownerUid" to pin.authorUid, "memoryId" to memoryId, "fromUid" to me,
            "circle" to pin.circle, "emoji" to emoji, "createdAt" to FieldValue.serverTimestamp(),
        )).await()
        Unit
    }

    suspend fun reply(viewer: String, pin: FriendMemoryPin, id: String, text: String, chat: ChatRepository): FriendsResult<Unit> {
        val author = pin.authorUid
        val source = MapReplyPrefix + pin.shareId.substringAfter('/')
        val memory = mapReplyMemoryId(source) ?: return FriendsResult.Failed(CloudFailure.Other)
        val body = chatSendable(text) ?: return FriendsResult.Failed(CloudFailure.Other)
        if (uid() != viewer || author.isBlank() || author == viewer || pin.shareId != "$author/$memory" || pin.circle !in mapCircles)
            return FriendsResult.Failed(CloudFailure.PermissionDenied)
        return when (val verified = result {
            val doc = album(author).collection(pin.circle).document(memory).get(Source.SERVER).await()
            if (!doc.exists()) throw CloudStoreException(CloudFailure.PermissionDenied)
            doc.getString("title")
        }) {
            is FriendsResult.Ok -> if (uid() == viewer) chat.sendMemoryReply(pairOf(viewer, author), id, source, verified.value, body)
                else FriendsResult.Failed(CloudFailure.PermissionDenied)
            is FriendsResult.Failed -> verified
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun reactions(viewer: String): Flow<MapReactionFeed> {
        if (uid() != viewer) return flowOf(MapReactionFeed())
        val source = firestore().collection(MAP_REACTIONS)
        val received = source.whereEqualTo("ownerUid", viewer).verified().map(::readReactions)
        val sent = source.whereEqualTo("fromUid", viewer).verified().map(::readReactions)
        val people = received.map { rows -> rows.mapTo(hashSetOf()) { it.actorUid } }.distinctUntilChanged()
            .flatMapLatest { ids -> if (ids.isEmpty()) flowOf(emptyMap()) else profiles(ids).onStart { emit(emptyMap()) } }
        return combine(received, sent, people) { incoming, outgoing, names ->
            MapReactionFeed(
                incoming.sortedByDescending { it.at }.groupBy { it.memoryId }.mapValues { (_, rows) ->
                    rows.map { it.copy(actorName = names[it.actorUid]?.name) }
                },
                outgoing.associateBy { it.pinId },
            )
        }
    }

    private fun readReactions(rows: List<DocumentSnapshot>) = rows.mapNotNull { doc ->
        MapMemoryReaction(
            ownerUid = doc.getString("ownerUid") ?: return@mapNotNull null,
            memoryId = doc.getString("memoryId") ?: return@mapNotNull null,
            actorUid = doc.getString("fromUid") ?: return@mapNotNull null,
            emoji = doc.getString("emoji") ?: return@mapNotNull null,
            at = doc.getTimestamp("createdAt")?.toDate()?.time ?: return@mapNotNull null,
        )
    }

    // Never display a cached location before the server has checked the current friendship.
    private fun Query.verified() = callbackFlow<List<DocumentSnapshot>> {
        val reg = addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            if (error != null) close(error)
            else trySend(snap?.takeUnless { it.metadata.isFromCache }?.documents.orEmpty())
        }
        awaitClose { reg.remove() }
    }.retryWhen { _, attempt ->
        emit(emptyList())
        delay(if (attempt == 0L) 5_000L else 60_000L)
        true
    }.onStart { emit(emptyList()) }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun visiblePins(): Flow<List<FriendMemoryPin>> {
        val viewer = uid() ?: return flowOf(emptyList())
        return firestore().collection("friendships").whereArrayContains("uids", viewer).verified()
            .map { rows -> rows.filter { it.getString("status") == "accepted" }.mapNotNull {
                (it.get("uids") as? List<*>)?.filterIsInstance<String>()?.firstOrNull { other -> other != viewer }
            }.toSet() }.distinctUntilChanged().flatMapLatest { authors ->
                if (authors.isEmpty()) return@flatMapLatest flowOf(emptyList())
                val feeds = authors.flatMap { author -> mapCircles.map { circle ->
                    album(author).collection(circle).whereArrayContains("viewers", viewer).verified()
                        .map { docs -> docs.mapNotNull { doc -> pin(author, circle, doc) } }
                } }
                combine(combine(feeds) { lists -> lists.flatMap { it } }, profiles(authors).onStart { emit(emptyMap()) }) { pins, people ->
                    pins.distinctBy { it.shareId }.map { p ->
                        val profile = people[p.authorUid]
                        p.copy(friendName = profile?.name ?: p.friendName, avatar = profile?.avatar)
                    }
                }.onStart { emit(emptyList()) }
            }
    }

    private fun pin(author: String, circle: String, doc: DocumentSnapshot): FriendMemoryPin? {
        val lat = doc.getDouble("location.lat") ?: return null
        val lon = doc.getDouble("location.lon") ?: return null
        return FriendMemoryPin(author + "/" + doc.id, doc.getString("name").orEmpty(), lat, lon,
            doc.getLong("capturedAt") ?: return null, doc.getString("place"), doc.getBlob("photo")?.toBytes(),
            authorUid = author, title = doc.getString("title"), circle = circle)
    }
}
