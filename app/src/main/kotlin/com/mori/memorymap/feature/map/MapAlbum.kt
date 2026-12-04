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
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.MemoryViewer
import com.mori.memorymap.feature.memory.PublishedMemory
import com.mori.memorymap.feature.memory.PublishedMemoryRef
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await

internal val mapCircles = listOf("friendsPins", "closePins")
private val publicationId = Regex("[A-Za-z0-9_-]{1,64}")

internal const val MAP_REACTIONS = "mapMemoryReactions"
internal const val MEMORY_VIEWS = "publishedMemoryViews"

internal suspend fun Query.memoryViewDocuments(): List<DocumentSnapshot> = try {
    get(Source.SERVER).await().documents
} catch (failure: com.google.firebase.firestore.FirebaseFirestoreException) {
    // During rollout the existing rules do not expose the receipt collection.
    if (failure.code != com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) throw failure
    emptyList()
}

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

internal data class MapPublication(val viewers: Set<String>, val hasLocation: Boolean)

internal interface MapAlbum {
    suspend fun publication(id: String): FriendsResult<MapPublication>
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

    override suspend fun publication(id: String) = result {
        val album = album(owner())
        val documents = mapCircles.map { circle -> album.collection(circle).document(id).get(Source.SERVER).await() }
        MapPublication(documents.flatMap { (it.get("viewers") as? List<*>)?.filterIsInstance<String>().orEmpty() }.toSet(),
            documents.any { it.contains("location") })
    }

    override suspend fun publish(draft: ShareDraft, group: Audience, viewers: Set<String>) = result {
        val me = owner()
        val album = album(me)
        val visible = when (group) {
            Audience.Private -> null
            Audience.CloseFriends -> "closePins"
            Audience.Friends -> "friendsPins"
        }
        val fields = if (visible == null) null else {
            val location = if (draft.latitude != null && draft.longitude != null)
                mapOf("lat" to draft.latitude, "lon" to draft.longitude) else null
            if (viewers.isEmpty() || (location == null && draft.thumbnail == null))
                throw CloudStoreException(CloudFailure.Other)
            mutableMapOf<String, Any?>("viewers" to viewers.sorted(), "name" to
                (name()?.trim()?.take(60)?.takeIf { it.isNotEmpty() } ?: "Mori"), "capturedAt" to draft.capturedAt,
                "title" to draft.title?.take(200), "place" to draft.placeName?.take(200)?.takeIf { location != null }).apply {
                location?.let { put("location", it) }
                draft.thumbnail?.let { put("photo", Blob.fromBytes(it)) }
            }
        }
        markUsed(me)
        val documents = mapCircles.associateWith { album.collection(it).document(draft.memoryId) }
        // An offline publication must fail instead of being queued after the user closes the sheet.
        firestore().runTransaction { transaction ->
            documents.values.forEach { transaction.get(it) }
            for ((circle, document) in documents) {
                if (circle == visible && fields != null) transaction.set(document, fields)
                else transaction.delete(document)
            }
            Unit
        }.await()
        Unit
    }

    suspend fun react(viewer: String, memory: PublishedMemoryRef, emoji: String?) = result {
        val me = owner()
        if (me != viewer || memory.circle !in mapCircles || memory.authorUid == me ||
            !publicationId.matches(memory.id) || memory.authorUid.isBlank() || '/' in memory.authorUid) {
            throw CloudStoreException(CloudFailure.PermissionDenied)
        }
        val ref = firestore().collection(MAP_REACTIONS).document("${memory.authorUid}:${memory.id}:$me")
        if (emoji == null) ref.delete().await() else ref.set(mapOf(
            "ownerUid" to memory.authorUid, "memoryId" to memory.id, "fromUid" to me,
            "circle" to memory.circle, "emoji" to emoji, "createdAt" to FieldValue.serverTimestamp(),
        )).await()
        Unit
    }

    suspend fun reply(viewer: String, publication: PublishedMemoryRef, id: String, text: String, chat: ChatRepository): FriendsResult<Unit> {
        val author = publication.authorUid
        val source = MapReplyPrefix + publication.id
        if (mapReplyMemoryId(source) == null) return FriendsResult.Failed(CloudFailure.Other)
        val body = chatSendable(text) ?: return FriendsResult.Failed(CloudFailure.Other)
        if (uid() != viewer || author.isBlank() || '/' in author || author == viewer || publication.circle !in mapCircles)
            return FriendsResult.Failed(CloudFailure.PermissionDenied)
        return when (val verified = result {
            val doc = album(author).collection(publication.circle).document(publication.id).get(Source.SERVER).await()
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
    fun visibleMemories(): Flow<List<PublishedMemory>> {
        val viewer = uid() ?: return flowOf(emptyList())
        return firestore().collection("friendships").whereArrayContains("uids", viewer).verified()
            .map { rows -> rows.filter { it.getString("status") == "accepted" }.mapNotNull {
                (it.get("uids") as? List<*>)?.filterIsInstance<String>()?.firstOrNull { other -> other != viewer }
            }.toSet() }.distinctUntilChanged().flatMapLatest { authors ->
                if (authors.isEmpty()) return@flatMapLatest flowOf(emptyList())
                val feeds = authors.flatMap { author -> mapCircles.map { circle ->
                    album(author).collection(circle).whereArrayContains("viewers", viewer).verified()
                        .map { docs -> docs.mapNotNull { doc -> published(author, circle, doc) } }
                } }
                combine(combine(feeds) { lists -> lists.flatMap { it } }, profiles(authors).onStart { emit(emptyMap()) }) { pins, people ->
                    pins.distinctBy { it.key }.map { p ->
                        val profile = people[p.authorUid]
                        p.copy(authorName = profile?.name ?: p.authorName, avatar = profile?.avatar,
                            avatarAt = profile?.avatarAt ?: 0)
                    }.sortedWith(compareByDescending<PublishedMemory> { it.capturedAt }.thenBy { it.key })
                }.onStart { emit(emptyList()) }
            }
    }

    private fun published(author: String, circle: String, doc: DocumentSnapshot): PublishedMemory? {
        val lat = doc.getDouble("location.lat")
        val lon = doc.getDouble("location.lon")
        return PublishedMemory(doc.id, circle, author, doc.getString("name").orEmpty(),
            doc.getLong("capturedAt") ?: return null, doc.getString("title"), doc.getBlob("photo")?.toBytes(),
            location = if (lat != null && lon != null) MemoryLocation(lat, lon, null) else null, place = doc.getString("place"))
    }

    suspend fun markViewed(viewer: String, memory: PublishedMemory) = result {
        val me = owner()
        if (me != viewer || memory.authorUid == me || memory.circle !in mapCircles)
            throw CloudStoreException(CloudFailure.PermissionDenied)
        firestore().collection(MEMORY_VIEWS).document("${memory.authorUid}:${memory.id}:$me").set(mapOf(
            "ownerUid" to memory.authorUid, "memoryId" to memory.id, "fromUid" to me,
            "circle" to memory.circle, "viewedAt" to FieldValue.serverTimestamp(),
        )).await()
        Unit
    }

    fun viewedKeys(viewer: String): Flow<Set<String>> {
        if (uid() != viewer) return flowOf(emptySet())
        return firestore().collection(MEMORY_VIEWS).whereEqualTo("fromUid", viewer).verified().map { rows ->
            rows.mapNotNullTo(hashSetOf()) { doc ->
                val author = doc.getString("ownerUid") ?: return@mapNotNullTo null
                val memory = doc.getString("memoryId") ?: return@mapNotNullTo null
                "$author/$memory"
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun peopleWhoViewed(ownerUid: String, id: String): Flow<FriendsResult<List<MemoryViewer>>> {
        if (uid() != ownerUid) return flowOf(FriendsResult.Failed(CloudFailure.PermissionDenied))
        val query = firestore().collection(MEMORY_VIEWS).whereEqualTo("ownerUid", ownerUid).whereEqualTo("memoryId", id)
        val receipts = callbackFlow<List<MemoryViewer>> {
            val registration = query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) close(error)
                else if (snapshot != null && !snapshot.metadata.isFromCache && uid() == ownerUid) {
                    trySend(snapshot.documents.mapNotNull { row ->
                        val viewer = row.getString("fromUid") ?: return@mapNotNull null
                        val seenAt = row.getTimestamp("viewedAt")?.toDate()?.time ?: return@mapNotNull null
                        MemoryViewer(viewer, seenAt)
                    }.sortedByDescending { it.time })
                }
            }
            awaitClose { registration.remove() }
        }
        return receipts.flatMapLatest<List<MemoryViewer>, FriendsResult<List<MemoryViewer>>> { rows ->
            if (rows.isEmpty()) flowOf(FriendsResult.Ok(emptyList()))
            else profiles(rows.mapTo(hashSetOf()) { it.uid }).map { people ->
                FriendsResult.Ok(rows.map { row ->
                    val profile = people[row.uid]
                    row.copy(name = profile?.name, avatar = profile?.avatar, avatarAt = profile?.avatarAt ?: 0)
                })
            }
        }.catch { failure ->
            emit(FriendsResult.Failed((failure as? com.google.firebase.firestore.FirebaseFirestoreException)
                ?.let { MoriFirestore.failureOf(it.code) } ?: CloudFailure.Other))
        }
    }
}
