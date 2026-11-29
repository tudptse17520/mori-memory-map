package com.mori.memorymap.feature.plus.duo

import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.friends.SharedMemory
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.awake
import com.mori.memorymap.feature.plus.crossings
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sinh
import kotlin.math.tan

/** At most this many places per person on the duo map (spread evenly over time when there are more). */
const val DUO_MAX_STOPS = 240

/** A place one of the two stood, and when. */
@Immutable
data class DuoStop(val latitude: Double, val longitude: Double, val at: Long)

/** A place both stood (a crossing): it blooms once both trails have reached it, at [at]. */
@Immutable
data class DuoBloom(val latitude: Double, val longitude: Double, val at: Long)

/**
 * The two journeys of "Bản đồ đôi" (owner 2026-11-17: a premium redesign): the user's places and the friend's (only
 * those the friend chose to share with their place), in time order, and the places both stood. [start]…[end] spans both.
 */
@Immutable
data class DuoJourney(val mine: List<DuoStop>, val theirs: List<DuoStop>, val blooms: List<DuoBloom>, val start: Long, val end: Long) {
    /** Where [at] falls between [start] and [end], 0…1. */
    fun fraction(at: Long): Float = if (end <= start) 1f else ((at - start).toDouble() / (end - start)).toFloat().coerceIn(0f, 1f)

    /** The time at [fraction] of the way. */
    fun timeAt(fraction: Float): Long = start + ((end - start) * fraction.coerceIn(0f, 1f).toDouble()).toLong()
}

/** The journeys of the user and the friend of [pairId]; null when neither has a place. Pure. */
fun duoJourney(mine: List<Memory>, received: List<SharedMemory>, pairId: String, zone: ZoneId): DuoJourney? {
    val theirShares = received.filter { it.pairId == pairId && !it.hidden }
    val my = mine.awake().mapNotNull { m -> m.location?.let { DuoStop(it.latitude, it.longitude, m.createdAtMillis) } }
        .sortedBy { it.at }.spread()
    val their = theirShares.mapNotNull { s ->
        if (s.latitude != null && s.longitude != null) DuoStop(s.latitude, s.longitude, s.capturedAt) else null
    }.sortedBy { it.at }.spread()
    if (my.isEmpty() && their.isEmpty()) return null
    val blooms = crossings(mine, theirShares, zone).mapNotNull { c ->
        c.mine.location?.let { DuoBloom(it.latitude, it.longitude, max(c.mine.createdAtMillis, c.theirs.capturedAt)) }
    }.sortedBy { it.at }
    val times = (my + their).map { it.at }
    return DuoJourney(my, their, blooms, times.min(), times.max())
}

private fun List<DuoStop>.spread(): List<DuoStop> = if (size <= DUO_MAX_STOPS) this else
    List(DUO_MAX_STOPS) { i -> this[(i * (size - 1).toDouble() / (DUO_MAX_STOPS - 1)).toInt()] }

/** Web Mercator, 0…1 across the world (x east, y south). */
fun mercatorX(longitude: Double): Double = (longitude + 180.0) / 360.0
fun mercatorY(latitude: Double): Double {
    val phi = Math.toRadians(latitude.coerceIn(-85.0, 85.0))
    return (1 - ln(tan(phi) + 1 / kotlin.math.cos(phi)) / PI) / 2
}
fun latitudeOf(mercatorY: Double): Double = Math.toDegrees(atan(sinh(PI * (1 - 2 * mercatorY))))
fun longitudeOf(mercatorX: Double): Double = mercatorX * 360.0 - 180.0

/**
 * The part of the world the duo map shows, in Mercator units: every place inside with a margin ([pad] of the span on each
 * side), at least [minSpan] wide (about 25 km, for one place or places close together), shaped to [aspect] (width ÷ height)
 * so the picture is never stretched.
 */
@Immutable
data class DuoFrame(val x0: Double, val y0: Double, val x1: Double, val y1: Double) {
    val north get() = latitudeOf(y0)
    val south get() = latitudeOf(y1)
    val west get() = longitudeOf(x0)
    val east get() = longitudeOf(x1)

    /** Where ([latitude], [longitude]) falls in a [w]×[h] picture of this frame. */
    fun x(longitude: Double, w: Float): Float = ((mercatorX(longitude) - x0) / (x1 - x0) * w).toFloat()
    fun y(latitude: Double, h: Float): Float = ((mercatorY(latitude) - y0) / (y1 - y0) * h).toFloat()
}

/** The frame around [points] (latitude to longitude) for a picture of [aspect]; null with no points. Pure. */
fun duoFrame(points: List<Pair<Double, Double>>, aspect: Float, pad: Double = 0.16, minSpan: Double = 0.0006): DuoFrame? {
    if (points.isEmpty() || aspect <= 0f) return null
    val xs = points.map { mercatorX(it.second) }
    val ys = points.map { mercatorY(it.first) }
    var w = max(xs.max() - xs.min(), minSpan)
    var h = max(ys.max() - ys.min(), minSpan)
    val cx = (xs.max() + xs.min()) / 2
    val cy = (ys.max() + ys.min()) / 2
    w *= 1 + 2 * pad
    h *= 1 + 2 * pad
    if (w / h > aspect) h = w / aspect else w = h * aspect
    return DuoFrame(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
}
