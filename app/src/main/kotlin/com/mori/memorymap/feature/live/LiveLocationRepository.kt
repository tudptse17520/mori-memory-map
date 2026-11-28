package com.mori.memorymap.feature.live

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.mori.memorymap.feature.cloud.MoriFirestore
import java.util.Date
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await

/**
 * Live location on the cloud (rules: firebase/firestore.rules, `liveShares`). `liveShares/{pairId}` holds each side's
 * consent ("until" a time); `liveShares/{pairId}/positions/{uid}` holds only that person's latest position, readable by
 * the other only while both consents run. Calls run against the server; failures stay inside (live data is best effort).
 */
interface LiveLocationRepository {
    /** Every live share I am in, as it changes. */
    fun consents(): Flow<List<LiveConsent>> = flowOf(emptyList())

    /** Sets my consent for [pairId] with [friendUid] until [untilMillis], or withdraws it (null) and my position. */
    suspend fun setConsent(pairId: String, friendUid: String, untilMillis: Long?): Boolean = false

    /** The friends' latest positions in [pairIds] (only shares running both ways can be read). */
    fun positions(pairIds: Set<String>): Flow<Map<String, LivePosition>> = flowOf(emptyMap())

    /** Writes my latest position into each of [pairIds]. */
    suspend fun publish(pairIds: Set<String>, position: LivePosition): Boolean = false
}

class FirestoreLiveLocationRepository(
    private val uid: () -> String?,
    private val firestore: () -> FirebaseFirestore = MoriFirestore::get,
    /**
     * The pairs of my accepted friends. Consents are read one share at a time: the rules let a member read its own share
     * by id but cannot prove a query over all shares (QA 2026-11-17: the query was denied, so a consent just given never
     * showed and the service never started).
     */
    private val pairs: suspend () -> Set<String>? = { emptySet() },
) : LiveLocationRepository {
    private fun shares() = firestore().collection(COLLECTION)

    // The friends are read again while they cannot be (offline: no empty list that would stop the sending) and every
    // few minutes, so a friend added meanwhile is followed too (audit B6, 2026-11-18).
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun consents(): Flow<List<LiveConsent>> = pairSets(pairs).flatMapLatest { all ->
        val me = uid()
        val ids = if (me == null) emptyList() else all.filter { it.split('_').contains(me) }
        if (me == null || ids.isEmpty()) flowOf(emptyList()) else combine(ids.map { consentOf(it, me) }) { list -> list.filterNotNull() }
    }

    /** One share's consents as they change (null while it does not exist or cannot be read). */
    private fun consentOf(pairId: String, me: String): Flow<LiveConsent?> = callbackFlow {
        val registration = shares().document(pairId).addSnapshotListener { doc, error ->
            if (error != null) { android.util.Log.w("MoriLive", "consent read failed: " + error.code); trySend(null); return@addSnapshotListener }
            val friend = pairId.split('_').firstOrNull { it != me }
            if (doc == null || !doc.exists() || friend == null) { trySend(null); return@addSnapshotListener }
            val until = doc.get("until") as? Map<*, *>
            trySend(LiveConsent(doc.id, friend, (until?.get(me) as? Timestamp)?.toDate()?.time, (until?.get(friend) as? Timestamp)?.toDate()?.time))
        }
        awaitClose { registration.remove() }
    }

    override suspend fun setConsent(pairId: String, friendUid: String, untilMillis: Long?): Boolean = try {
        val me = uid() ?: throw IllegalStateException()
        val doc = shares().document(pairId)
        val uids = listOf(me, friendUid).sorted()
        if (untilMillis == null) {
            doc.collection(POSITIONS).document(me).delete().await()
            doc.set(mapOf("uids" to uids, "until" to mapOf(me to FieldValue.delete())), SetOptions.merge()).await()
        } else {
            doc.set(mapOf("uids" to uids, "until" to mapOf(me to Timestamp(Date(untilMillis)))), SetOptions.merge()).await()
        }
        true
    } catch (e: Exception) {
        android.util.Log.w("MoriLive", "setConsent failed: " + e.javaClass.simpleName)
        false
    }

    override fun positions(pairIds: Set<String>): Flow<Map<String, LivePosition>> = callbackFlow {
        val me = uid()
        if (me == null || pairIds.isEmpty()) { trySend(emptyMap()); awaitClose { }; return@callbackFlow }
        val latest = HashMap<String, LivePosition>()
        val registrations: List<ListenerRegistration> = pairIds.map { pairId ->
            val friend = pairId.split('_').firstOrNull { it != me } ?: ""
            shares().document(pairId).collection(POSITIONS).document(friend).addSnapshotListener { snap, error ->
                if (error != null) return@addSnapshotListener
                val lat = snap?.getDouble("lat")
                val lon = snap?.getDouble("lon")
                if (snap == null || lat == null || lon == null) latest.remove(friend)
                else latest[friend] = LivePosition(friend, lat, lon, (snap.getDouble("accuracy") ?: 0.0).toFloat(),
                    snap.getDouble("speed")?.toFloat(), snap.getDouble("heading")?.toFloat(),
                    snap.getTimestamp("at")?.toDate()?.time ?: 0L)
                trySend(HashMap(latest))
            }
        }
        awaitClose { registrations.forEach { it.remove() } }
    }

    override suspend fun publish(pairIds: Set<String>, position: LivePosition): Boolean = try {
        val me = uid() ?: throw IllegalStateException()
        val data = buildMap {
            put("lat", position.latitude); put("lon", position.longitude); put("accuracy", position.accuracy.toDouble())
            position.speed?.let { put("speed", it.toDouble()) }; position.heading?.let { put("heading", it.toDouble()) }
            put("at", FieldValue.serverTimestamp())
        }
        pairIds.forEach { shares().document(it).collection(POSITIONS).document(me).set(data).await() }
        true
    } catch (_: Exception) {
        false
    }

    private companion object {
        const val COLLECTION = "liveShares"
        const val POSITIONS = "positions"
    }
}

/**
 * The pairs to follow, as they change ([read] null: they could not be read). Read again after [firstRetryMillis],
 * doubling up to [maxRetryMillis], while they cannot be; then every [refreshMillis]. Emits only changes.
 */
internal fun pairSets(read: suspend () -> Set<String>?, refreshMillis: Long = 5 * 60_000L, firstRetryMillis: Long = 2_000L,
    maxRetryMillis: Long = 60_000L): Flow<Set<String>> = flow {
    var last: Set<String>? = null
    var wait = firstRetryMillis
    while (true) {
        val now = read()
        if (now == null) {
            delay(wait)
            wait = (wait * 2).coerceAtMost(maxRetryMillis)
            continue
        }
        wait = firstRetryMillis
        if (now != last) { emit(now); last = now }
        delay(refreshMillis)
    }
}
