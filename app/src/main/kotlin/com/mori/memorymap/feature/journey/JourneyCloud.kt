package com.mori.memorymap.feature.journey

import android.content.Context
import androidx.compose.runtime.Immutable
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.mori.memorymap.feature.cloud.CloudServices
import com.mori.memorymap.feature.cloud.MoriFirestore
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.memory.Audience
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

/** Days a road stays visible to friends; older shared days are taken back (owner decision 2026-12-03: friends see it). */
const val SHARED_DAYS = 3L

/** journeyShares/{owner}/{circle}: all friends, or close friends only (the circle is in the path for the rules). */
val SHARE_CIRCLES = listOf("friends", "close")

/** The cloud text of a day is kept under this (Firestore allows 1 MiB a document); longer days are simplified harder. */
const val MAX_PATH_CHARS = 300_000

/** A friend's shared road of one day. */
@Immutable
data class FriendJourney(val uid: String, val name: String, val day: String, val lines: List<List<TrackPoint>>, val endedAt: Long)

/**
 * The day's road as cloud text: simplified harder until it fits [MAX_PATH_CHARS]; if even that does not fit, the
 * newest whole lines that do. Pure.
 */
fun cloudPathOf(lines: List<TrackLine>): String {
    var tolerance = SIMPLIFY_METRES
    var simplified = lines.map { it.points }
    while (tolerance <= 1_000) {
        simplified = lines.map { simplifyTrack(it.points, tolerance) }
        val text = encodeTrackLines(simplified)
        if (text.length <= MAX_PATH_CHARS) return text
        tolerance *= 2
    }
    val kept = ArrayDeque<List<TrackPoint>>()
    var size = 0
    for (line in simplified.asReversed()) {
        val length = encodeTrackText(line).length + 1
        if (size + length > MAX_PATH_CHARS) break
        kept.addFirst(line); size += length
    }
    return encodeTrackLines(kept)
}

/**
 * Copies the recorded days to the cloud (owner decision 2026-12-03): users/{uid}/journeys/{day} for the user alone, and
 * journeyShares/{uid}/days/{day} for the friends the user chose (the last [SHARED_DAYS] days only). A map-matching
 * function on the server may answer users/{uid}/journeyMatches/{day} with the road snapped to the streets; the map
 * prefers it while it matches the day's version ([matched]). Uploads at most every [UPLOAD_GAP_MILLIS] unless forced.
 */
class JourneyUploader internal constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val prefs = context.getSharedPreferences("journey-cloud", Context.MODE_PRIVATE)
    private fun db(): FirebaseFirestore = MoriFirestore.get()
    private fun uid(): String? = CloudServices.of(context).uid()

    /** Upload when enough time passed (or [force]); silently waits when offline or signed out. */
    fun poke(force: Boolean = false) {
        scope.launch {
            lock.withLock {
                val now = System.currentTimeMillis()
                if (!force && now - prefs.getLong("at", 0L) < UPLOAD_GAP_MILLIS) return@withLock
                runCatching { upload() }.onSuccess { prefs.edit().putLong("at", now).apply() }
            }
        }
    }

    private suspend fun upload() {
        val me = uid() ?: return
        val store = JourneyStore.of(context)
        val choice = JourneySettings.of(context).value
        val today = store.dayOf(System.currentTimeMillis())
        val recent = store.days().filter { !it.isBefore(today.minusDays(SHARED_DAYS - 1)) }
        CloudServices.of(context).local.markUsed(me)
        val viewers = if (choice.audience == Audience.Private) emptyList() else viewersFor(choice.audience)
        for (day in recent) {
            val raw = store.raw(day)
            val sent = prefs.getInt("sent-$day", -1)
            val lines = cleanTrack(raw)
            if (lines.isEmpty()) continue
            val path = cloudPathOf(lines)
            if (sent != raw.size) {
                MoriFirestore.call {
                    db().collection("users").document(me).collection("journeys").document(day.toString()).set(mapOf(
                        "path" to path, "points" to raw.size, "metres" to lines.sumOf { it.metres }.toLong(),
                        "startedAt" to lines.first().startedAt, "endedAt" to lines.last().endedAt,
                        "version" to 1, "updatedAt" to FieldValue.serverTimestamp())).await()
                }
                prefs.edit().putInt("sent-$day", raw.size).apply()
            }
            val target = when (choice.audience) { Audience.Private -> null; Audience.CloseFriends -> "close"; Audience.Friends -> "friends" }
            for (circle in SHARE_CIRCLES) {
                val share = db().collection("journeyShares").document(me).collection(circle).document(day.toString())
                val key = "shared-$circle-$day"
                if (circle != target || viewers.isEmpty()) {
                    if (prefs.getInt(key, -1) >= 0) {
                        MoriFirestore.call { share.delete().await() }
                        prefs.edit().remove(key).apply()
                    }
                    continue
                }
                // Written again when the day grew or the friends changed.
                val version = raw.size * 31 + viewers.sorted().hashCode()
                if (prefs.getInt(key, -1) == version) continue
                val shown = matched(me, day.toString(), lines.last().endedAt) ?: path
                MoriFirestore.call {
                    share.set(mapOf("viewers" to viewers.sorted(),
                        "name" to (FirebaseAuth.getInstance().currentUser?.displayName?.trim()?.take(60)?.takeIf { it.isNotEmpty() } ?: "Mori"),
                        "path" to shown, "metres" to lines.sumOf { it.metres }.toLong(),
                        "startedAt" to lines.first().startedAt, "endedAt" to lines.last().endedAt,
                        "updatedAt" to FieldValue.serverTimestamp())).await()
                }
                prefs.edit().putInt(key, version).apply()
            }
        }
        // Older shared days are taken back: friends see the last few days only.
        for (circle in SHARE_CIRCLES) {
            val old = MoriFirestore.call {
                db().collection("journeyShares").document(me).collection(circle).get(Source.SERVER).await().documents
            }.filter { doc -> runCatching { LocalDate.parse(doc.id) }.getOrNull()?.isBefore(today.minusDays(SHARED_DAYS - 1)) ?: true }
            for (doc in old) MoriFirestore.call { doc.reference.delete().await() }
        }
    }

    private suspend fun viewersFor(audience: Audience): List<String> {
        val overview = CloudServices.of(context).friends.overview() as? FriendsResult.Ok ?: return emptyList()
        return overview.value.friends.filter { audience == Audience.Friends || it.closeFriend }.map { it.uid }
    }

    /** The server's snapped road of [day] while it was made from the day's current version ([endedAt]). */
    suspend fun matched(me: String, day: String, endedAt: Long): String? = runCatching {
        MoriFirestore.call {
            val doc = db().collection("users").document(me).collection("journeyMatches").document(day).get().await()
            doc.getString("path")?.takeIf { doc.getLong("from") == endedAt && it.isNotEmpty() }
        }
    }.getOrNull()

    /** "Xóa lịch sử hành trình": the cloud copies and the shares go too. */
    suspend fun deleteCloud(): Boolean {
        val me = uid() ?: return true
        return runCatching {
            MoriFirestore.call {
                val docs = db().collection("users").document(me).collection("journeys").get(Source.SERVER).await().documents +
                    db().collection("users").document(me).collection("journeyMatches").get(Source.SERVER).await().documents +
                    SHARE_CIRCLES.flatMap { db().collection("journeyShares").document(me).collection(it).get(Source.SERVER).await().documents }
                for (chunk in docs.chunked(400)) {
                    val batch = db().batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            prefs.edit().clear().apply()
        }.isSuccess
    }

    /** Who to show now changed: share (or take back) at once. */
    fun audienceChanged() = poke(force = true)

    /** Friends' roads shared with the user in the last [SHARED_DAYS] days, live. Empty when signed out. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun friendJourneys(): Flow<List<FriendJourney>> {
        val me = uid() ?: return flowOf(emptyList())
        return snapshots { db().collection("friendships").whereArrayContains("uids", me) }
            .flatMapLatest { rows ->
                val friends = rows.filter { it.getString("status") == "accepted" }
                    .mapNotNull { (it.get("uids") as? List<*>)?.filterIsInstance<String>()?.firstOrNull { other -> other != me } }
                if (friends.isEmpty()) return@flatMapLatest flowOf(emptyList())
                combine(friends.flatMap { friend -> SHARE_CIRCLES.map { circle -> friend to circle } }.map { (friend, circle) ->
                    snapshots { db().collection("journeyShares").document(friend).collection(circle).whereArrayContains("viewers", me) }
                        .onStart { emit(emptyList()) }
                        .let { feed -> flow { feed.collect { docs -> emit(docs.mapNotNull { friendJourney(friend, it) }) } } }
                }) { lists -> lists.flatMap { it } }
            }.onStart { emit(emptyList()) }
    }

    private fun friendJourney(uid: String, doc: DocumentSnapshot): FriendJourney? {
        val endedAt = doc.getLong("endedAt") ?: return null
        if (System.currentTimeMillis() - endedAt > SHARED_DAYS * 24 * 60 * 60 * 1000) return null
        val lines = decodeTrackLines(doc.getString("path") ?: return null)
        if (lines.isEmpty()) return null
        return FriendJourney(uid, doc.getString("name").orEmpty(), doc.id, lines, endedAt)
    }

    // Like the map album: never a cached copy the server has not checked (a removed friend's road must not show).
    private fun snapshots(query: () -> com.google.firebase.firestore.Query): Flow<List<DocumentSnapshot>> = callbackFlow {
        val registration = query().addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            if (error != null) trySend(emptyList())
            else if (snap != null && !snap.metadata.isFromCache) trySend(snap.documents)
        }
        awaitClose { registration.remove() }
    }

    companion object {
        const val UPLOAD_GAP_MILLIS = 10L * 60 * 1000
        @Volatile private var instance: JourneyUploader? = null

        fun of(context: Context): JourneyUploader = instance ?: synchronized(this) {
            instance ?: JourneyUploader(context.applicationContext).also { instance = it }
        }
    }
}
