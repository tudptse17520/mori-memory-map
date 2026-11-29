package com.mori.memorymap.feature.live

import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.memory.capsuleMetres
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Live location with friends (Mori+, owner request 2026-11-12; owner decision: sent while the app is open and for a few
 * minutes after, with a notice). Both people must agree, each for a time of their own choosing; either stops at any
 * moment. Only the latest position is kept, never a history.
 */
@Immutable
data class LiveConsent(val pairId: String, val friendUid: String, val myUntil: Long?, val theirUntil: Long?) {
    fun mine(now: Long) = myUntil != null && now < myUntil
    fun theirs(now: Long) = theirUntil != null && now < theirUntil

    /** Both have it on: positions flow both ways. */
    fun mutual(now: Long) = mine(now) && theirs(now)
}

/** A friend's latest position. [speed] metres per second, [heading] degrees (null: unknown). */
@Immutable
data class LivePosition(val uid: String, val latitude: Double, val longitude: Double, val accuracy: Float, val speed: Float?,
    val heading: Float?, val atMillis: Long)

/** How long one agrees to share. */
enum class LiveSpan { Hour, Today, Always }

/** Until when a choice made at [now] lasts. "Luôn bật" is ten years (the rules need a time). Pure. */
fun liveUntil(span: LiveSpan, now: Long, zone: ZoneId): Long = when (span) {
    LiveSpan.Hour -> now + 3_600_000L
    LiveSpan.Today -> Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    LiveSpan.Always -> now + 10L * 365 * 86_400_000L
}

/** Moving: faster than a slow walk (1.2 m/s), measured or worked out from the last two positions. Pure. */
fun isMoving(latest: LivePosition, previous: LivePosition?): Boolean {
    latest.speed?.let { return it >= MOVING_METRES_PER_SECOND }
    previous ?: return false
    val seconds = (latest.atMillis - previous.atMillis) / 1000.0
    if (seconds <= 0) return false
    return capsuleMetres(previous.latitude, previous.longitude, latest.latitude, latest.longitude) / seconds >= MOVING_METRES_PER_SECOND
}

const val MOVING_METRES_PER_SECOND = 1.2f

/**
 * Whether a new fix is worth sending: the first one; after 10 s if it moved 15 m or more; and at least once a minute
 * so friends know it is fresh. Keeps writes (and battery) low. Pure.
 */
fun worthSending(last: LivePosition?, next: LivePosition): Boolean {
    last ?: return true
    val seconds = (next.atMillis - last.atMillis) / 1000.0
    if (seconds >= 60) return true
    if (seconds < 10) return false
    return capsuleMetres(last.latitude, last.longitude, next.latitude, next.longitude) >= 15
}

/** A point between two positions for a glide ([t] 0…1, eased). Pure. */
fun glide(from: LivePosition, to: LivePosition, t: Float): Pair<Double, Double> {
    val e = 1 - (1 - t.coerceIn(0f, 1f)).let { it * it * it }
    return (from.latitude + (to.latitude - from.latitude) * e) to (from.longitude + (to.longitude - from.longitude) * e)
}

/** Kilometres per hour from metres per second, rounded. Pure. */
fun kmh(speed: Float?): Int? = speed?.let { (it * 3.6f).toInt() }

/** A friend on the map: who, where, moving or not, and how fresh. */
@Immutable
data class LiveFriendPin(val uid: String, val name: String, val latitude: Double, val longitude: Double, val moving: Boolean,
    val speed: Float?, val atMillis: Long, val hue: Float)

/** A stable colour per friend (from their id), so a friend keeps their colour. Pure. */
fun friendHue(uid: String): Float = ((uid.hashCode() and 0x7FFFFFFF) % 360).toFloat()
