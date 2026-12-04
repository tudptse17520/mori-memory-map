package com.mori.memorymap.feature.journey

import androidx.compose.runtime.Immutable
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToLong

/*
 * The journey recorder (owner request 2026-12-03): "the line should follow the road I really took, updating my position
 * as I move, highlighted on the map; where I stopped to take a memory it shows there". Owner decisions the same day:
 * record all the time, snap on the device and through a map-matching service, keep it on the device, in the cloud and
 * for friends who may see it, design in the map's own style.
 *
 * Everything in this file is pure (no Android), so the cleaning is unit tested.
 */

/** One position as the recorder took it: [at] epoch millis, degrees, [accuracy] metres, [speed] m/s (-1: unknown). */
@Immutable
data class TrackPoint(val at: Long, val latitude: Double, val longitude: Double, val accuracy: Float, val speed: Float = -1f)

/** A cleaned stretch of road: positions in order, no gap longer than [TRACK_GAP_MILLIS] inside. */
@Immutable
data class TrackLine(val points: List<TrackPoint>) {
    val startedAt: Long get() = points.firstOrNull()?.at ?: 0L
    val endedAt: Long get() = points.lastOrNull()?.at ?: 0L
    val metres: Double get() = trackMetres(points)
}

/** A place the traveller stayed at least [STOP_MILLIS] within [STOP_RADIUS_METRES]. */
@Immutable
data class TrackStop(val latitude: Double, val longitude: Double, val from: Long, val to: Long)

/** Fixes less sure than this are not drawn (a phone indoors reports hundreds of metres). */
const val MAX_ACCURACY_METRES = 40f

/** No one in Mori moves faster than this between two fixes on the ground (a jump is a bad fix). */
private const val MAX_SPEED_MPS = 70.0

/** Longer than this without a position: the line breaks (phone off, a tunnel, a flight). */
const val TRACK_GAP_MILLIS = 10L * 60 * 1000

const val STOP_RADIUS_METRES = 45.0
const val STOP_MILLIS = 3L * 60 * 1000

/** How far apart kept points are at least while moving: closer ones are GPS jitter. */
private const val MIN_STEP_METRES = 6.0

/** Douglas-Peucker tolerance for the stored and drawn line: invisible on the map, a fraction of the points. */
const val SIMPLIFY_METRES = 4.0

private const val METRES_PER_DEGREE = 111_320.0

fun metresBetween(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
    val x = (bLon - aLon) * cos(Math.toRadians((aLat + bLat) / 2))
    return hypot(x, bLat - aLat) * METRES_PER_DEGREE
}

fun metresBetween(a: TrackPoint, b: TrackPoint): Double = metresBetween(a.latitude, a.longitude, b.latitude, b.longitude)

fun trackMetres(points: List<TrackPoint>): Double {
    var total = 0.0
    for (i in 1 until points.size) total += metresBetween(points[i - 1], points[i])
    return total
}

/**
 * The road taken, from raw fixes: unsure fixes and jumps dropped, jitter while standing collapsed, the line broken at
 * long gaps, each piece smoothed (an accuracy-weighted moving average keeps corners) and simplified. Lines of one point
 * are left out. Pure.
 */
fun cleanTrack(raw: List<TrackPoint>): List<TrackLine> {
    val sorted = raw.asSequence().filter { it.accuracy in 0f..MAX_ACCURACY_METRES && it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 }
        .sortedBy { it.at }.toList()
    val pieces = mutableListOf<MutableList<TrackPoint>>()
    // A fix that left the last kept place waits here until the next one confirms the move (owner 2026-12-04: "tôi chưa
    // đi nó đã hiện 30m" — indoors, fixes wander tens of metres one at a time and come back).
    var pending: TrackPoint? = null
    // The place a still phone is at: the weighted mean of its fixes (surer fixes count more), so it does not drift
    // around the cloud of fixes the way following the latest surer fix did.
    var sumW = 0.0; var sumLat = 0.0; var sumLon = 0.0
    fun settle(p: TrackPoint) { val w = 1.0 / maxOf(p.accuracy.toDouble(), 3.0).let { it * it }; sumW = w; sumLat = p.latitude * w; sumLon = p.longitude * w }
    fun close() {
        val piece = pieces.lastOrNull()
        val waiting = pending
        // A move already under way keeps its last fix; a lone stray fix from a still place is dropped.
        if (piece != null && waiting != null && piece.size >= 2) piece += waiting
        pending = null
    }
    for (p in sorted) {
        val piece = pieces.lastOrNull()
        val last = piece?.last()
        when {
            last == null || p.at - last.at > TRACK_GAP_MILLIS -> { close(); pieces += mutableListOf(p); settle(p) }
            p.at == last.at -> if (p.accuracy < last.accuracy) piece[piece.lastIndex] = p
            else -> {
                val metres = metresBetween(last, p)
                val seconds = (p.at - last.at) / 1000.0
                if (metres / seconds > MAX_SPEED_MPS) continue
                // Still within the fixes' uncertainty of the last kept place: the same place; keep the surer of the two.
                val reach = reachBetween(last, p)
                if (metres < reach) {
                    val w = 1.0 / maxOf(p.accuracy.toDouble(), 3.0).let { it * it }
                    sumW += w; sumLat += p.latitude * w; sumLon += p.longitude * w
                    piece[piece.lastIndex] = last.copy(latitude = sumLat / sumW, longitude = sumLon / sumW,
                        accuracy = minOf(last.accuracy, p.accuracy))
                    pending = null
                    continue
                }
                val waiting = pending
                // Two fixes in a row away from the last place AND the second nearer the first than the old place (the
                // phone went on that way): a real move. Two strays to different sides confirm nothing.
                if (waiting == null || metresBetween(waiting, p) >= metres) { pending = p; continue }
                // The first becomes the new place; the second waits for its own confirmation against it.
                piece += waiting
                settle(waiting)
                pending = if (metresBetween(waiting, p) >= reachBetween(waiting, p)) p else null
            }
        }
    }
    close()
    return pieces.map { simplifyTrack(smoothTrack(it)) }.filter { it.size >= 2 }.map(::TrackLine)
}

/** How far a fix must be from the last kept place to count as moving: 1.5× the less sure of the two, at least [MIN_STEP_METRES]. */
private fun reachBetween(a: TrackPoint, b: TrackPoint): Double = maxOf(MIN_STEP_METRES, 1.5 * maxOf(a.accuracy, b.accuracy))

/** Each inner point pulled towards its neighbours, the surer fixes counting more; the ends stay. Pure. */
fun smoothTrack(points: List<TrackPoint>): List<TrackPoint> {
    if (points.size < 3) return points
    return points.mapIndexed { i, p ->
        if (i == 0 || i == points.lastIndex) return@mapIndexed p
        var lat = 0.0
        var lon = 0.0
        var weights = 0.0
        for (j in i - 1..i + 1) {
            val q = points[j]
            val w = (if (j == i) 2.0 else 1.0) / maxOf(q.accuracy.toDouble(), 3.0)
            lat += q.latitude * w; lon += q.longitude * w; weights += w
        }
        p.copy(latitude = lat / weights, longitude = lon / weights)
    }
}

/** Douglas-Peucker in metres: the fewest points that stay within [tolerance] of the line. Pure. */
fun simplifyTrack(points: List<TrackPoint>, tolerance: Double = SIMPLIFY_METRES): List<TrackPoint> {
    if (points.size < 3) return points
    val keep = BooleanArray(points.size)
    keep[0] = true; keep[points.lastIndex] = true
    val stack = ArrayDeque<Pair<Int, Int>>()
    stack.addLast(0 to points.lastIndex)
    while (stack.isNotEmpty()) {
        val (from, to) = stack.removeLast()
        var worst = -1
        var distance = tolerance
        for (i in from + 1 until to) {
            val d = offLine(points[i], points[from], points[to])
            if (d > distance) { distance = d; worst = i }
        }
        if (worst >= 0) {
            keep[worst] = true
            stack.addLast(from to worst); stack.addLast(worst to to)
        }
    }
    return points.filterIndexed { i, _ -> keep[i] }
}

/** Metres from [p] to the segment a–b, in a local flat plane. */
private fun offLine(p: TrackPoint, a: TrackPoint, b: TrackPoint): Double {
    val scale = cos(Math.toRadians(a.latitude)) * METRES_PER_DEGREE
    val ax = a.longitude * scale; val ay = a.latitude * METRES_PER_DEGREE
    val bx = b.longitude * scale - ax; val by = b.latitude * METRES_PER_DEGREE - ay
    val px = p.longitude * scale - ax; val py = p.latitude * METRES_PER_DEGREE - ay
    val length = bx * bx + by * by
    val t = if (length == 0.0) 0.0 else ((px * bx + py * by) / length).coerceIn(0.0, 1.0)
    return hypot(px - t * bx, py - t * by)
}

/** Places stayed at for [STOP_MILLIS] or more, from raw fixes (before cleaning collapses them). Pure. */
fun trackStops(raw: List<TrackPoint>): List<TrackStop> {
    val points = raw.filter { it.accuracy in 0f..MAX_ACCURACY_METRES }.sortedBy { it.at }
    val stops = mutableListOf<TrackStop>()
    var start = 0
    while (start < points.size) {
        var end = start
        while (end + 1 < points.size && metresBetween(points[start], points[end + 1]) <= STOP_RADIUS_METRES &&
            points[end + 1].at - points[end].at <= TRACK_GAP_MILLIS) end++
        if (points[end].at - points[start].at >= STOP_MILLIS) {
            val group = points.subList(start, end + 1)
            stops += TrackStop(group.sumOf { it.latitude } / group.size, group.sumOf { it.longitude } / group.size,
                points[start].at, points[end].at)
            start = end + 1
        } else start++
    }
    return stops
}

/** The part of [lines] recorded between [from] and [to] (inclusive), as one list; empty when nothing was. Pure. */
fun trackBetween(lines: List<TrackLine>, from: Long, to: Long): List<TrackPoint> =
    lines.flatMap { line -> line.points.filter { it.at in from..to } }

/** Whether the recorded part between two memories covers the way well enough to draw it instead of an arc. Pure. */
fun coversJourney(piece: List<TrackPoint>, aLat: Double, aLon: Double, bLat: Double, bLon: Double, reach: Double = 250.0): Boolean {
    if (piece.size < 2) return false
    return metresBetween(piece.first().latitude, piece.first().longitude, aLat, aLon) <= reach &&
        metresBetween(piece.last().latitude, piece.last().longitude, bLat, bLon) <= reach
}

// ---------- storage format ----------

/** Between a line's positions and its times; [LINES_MARK] between lines. Both are outside the varint alphabet. */
const val TIMES_MARK = ','
const val LINES_MARK = ';'

/** One recorded fix on disk: 8 (at) + 8 + 8 (degrees) + 4 (accuracy) + 4 (speed) bytes. */
const val TRACK_RECORD_BYTES = 32

fun encodeTrackPoint(p: TrackPoint): ByteArray = ByteArrayOutputStream(TRACK_RECORD_BYTES).also { bytes ->
    DataOutputStream(bytes).use { out ->
        out.writeLong(p.at); out.writeDouble(p.latitude); out.writeDouble(p.longitude); out.writeFloat(p.accuracy); out.writeFloat(p.speed)
    }
}.toByteArray()

/** Every whole record in [bytes]; a torn last record (the phone died mid-write) is ignored. Pure. */
fun decodeTrackPoints(bytes: ByteArray): List<TrackPoint> {
    val whole = bytes.size / TRACK_RECORD_BYTES
    val input = DataInputStream(bytes.inputStream(0, whole * TRACK_RECORD_BYTES))
    val points = ArrayList<TrackPoint>(whole)
    try {
        repeat(whole) {
            points += TrackPoint(input.readLong(), input.readDouble(), input.readDouble(), input.readFloat(), input.readFloat())
        }
    } catch (_: EOFException) { }
    return points
}

// ---------- the cloud copy: Google's encoded polyline (precision 5) with times ----------

/**
 * A line as text for the cloud: the encoded polyline of the positions (1e-5 degrees, ~1 m) followed by the seconds
 * between them in the same varint text, after a "," (outside the varint alphabet 63–126). Pure.
 */
fun encodeTrackText(points: List<TrackPoint>): String {
    val text = StringBuilder()
    var lastLat = 0L; var lastLon = 0L
    for (p in points) {
        val lat = (p.latitude * 1e5).roundToLong(); val lon = (p.longitude * 1e5).roundToLong()
        writeVarint(text, lat - lastLat); writeVarint(text, lon - lastLon)
        lastLat = lat; lastLon = lon
    }
    text.append(TIMES_MARK)
    var lastSecond = 0L
    for (p in points) {
        val second = p.at / 1000
        writeVarint(text, second - lastSecond)
        lastSecond = second
    }
    return text.toString()
}

/** The positions and times of [encodeTrackText]; accuracy is unknown there (0). Null when the text is not one. Pure. */
fun decodeTrackText(text: String): List<TrackPoint>? {
    val bar = text.indexOf(TIMES_MARK)
    val coordinates = readVarints(if (bar < 0) text else text.substring(0, bar)) ?: return null
    if (coordinates.size % 2 != 0) return null
    val seconds = if (bar < 0) null else readVarints(text.substring(bar + 1)) ?: return null
    val count = coordinates.size / 2
    if (seconds != null && seconds.size != count) return null
    var lat = 0L; var lon = 0L; var second = 0L
    return List(count) { i ->
        lat += coordinates[2 * i]; lon += coordinates[2 * i + 1]
        second += seconds?.get(i) ?: 0L
        TrackPoint(second * 1000, lat / 1e5, lon / 1e5, 0f)
    }
}

private fun writeVarint(out: StringBuilder, value: Long) {
    var v = if (value < 0) (value shl 1).inv() else value shl 1
    while (v >= 0x20) {
        out.append(((0x20L or (v and 0x1f)) + 63).toInt().toChar())
        v = v shr 5
    }
    out.append((v + 63).toInt().toChar())
}

private fun readVarints(text: String): List<Long>? {
    val values = mutableListOf<Long>()
    var i = 0
    while (i < text.length) {
        var result = 0L
        var shift = 0
        while (true) {
            if (i >= text.length || shift > 60) return null
            val b = text[i++].code - 63
            if (b < 0 || b > 0x3f) return null
            result = result or ((b and 0x1f).toLong() shl shift)
            shift += 5
            if (b < 0x20) break
        }
        values += if (result and 1L != 0L) (result shr 1).inv() else result shr 1
    }
    return values
}

/** Several lines as one text ([LINES_MARK] between them). Pure. */
fun encodeTrackLines(lines: List<List<TrackPoint>>): String = lines.filter { it.size >= 2 }.joinToString(LINES_MARK.toString(), transform = ::encodeTrackText)

/** The lines of [encodeTrackLines]; a broken piece is left out. Pure. */
fun decodeTrackLines(text: String): List<List<TrackPoint>> =
    if (text.isEmpty()) emptyList() else text.split(LINES_MARK).mapNotNull { decodeTrackText(it)?.takeIf { line -> line.size >= 2 } }

/** "12,4 km" / "850 m" for the map and the notice. Pure. */
fun distanceLabel(metres: Double): String = when {
    metres < 1000 -> "${(metres / 10).roundToLong() * 10} m"
    metres < 100_000 -> String.format(java.util.Locale.ROOT, "%.1f", metres / 1000).replace('.', ',') + " km"
    else -> "${(metres / 1000).roundToLong()} km"
}

/** Whether two positions are effectively one (for the recorder's "still" decision). */
internal fun near(a: TrackPoint, b: TrackPoint, metres: Double): Boolean = abs(a.latitude - b.latitude) < 1 && metresBetween(a, b) <= metres
