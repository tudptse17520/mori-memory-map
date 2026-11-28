package com.mori.memorymap.feature.plus.world

import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.awake
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * "Thế giới ký ức 3D", third version (owner 2026-11-17: "a completely different version, your own design").
 *
 * The world is a space-time cube (Hägerstrand's time geography, 1970): the ground is a map of one's own places, and
 * time rises upwards. Every memory is a small polaroid floating above the place it was taken, at the height of its
 * moment, and one glowing thread runs through them all in time order: the path of a life through space and time.
 * Year rings mark the floors of time. A time slider (or "Phát lại") moves a "now" through the thread: what came after
 * it fades, so the thread grows like it was lived.
 *
 * Known weaknesses of space-time cubes (crowding, occlusion, no base map, poor scale) are answered here by: at most
 * [THREAD_MAX] memories, cards fanned round each place by the golden angle, labelled place pads as the base map, year
 * rings as the scale, and the "now" fade.
 *
 * Everything in this file is pure and tested without a screen. Units are world units (a card is 1 × 1); y is up.
 */

/** The most memories in one world (the newest awake ones). Matches the photo tiles of the atlas. */
const val THREAD_MAX = 48

/** Memories closer than this to a place's first memory belong to that place (metres). */
const val PLACE_MERGE_METRES = 300.0

/** The size of a card (world units); everything else is measured against it. */
const val CARD = 1.6f

/** The most labels drawn (place names and years each). */
const val THREAD_LABELS = 16

/** One place on the ground: a pad that memories rise above. [located] is false for the pad of memories without a place. */
@Immutable
data class ThreadPlace(val x: Float, val z: Float, val radius: Float, val count: Int, val name: String?, val located: Boolean)

/** One memory in the world: its card's centre, its place, and its rank in time [t] (0 oldest … 1 newest). */
@Immutable
data class ThreadCard(val memory: Memory, val place: Int, val x: Float, val y: Float, val z: Float, val t: Float)

/** The floor of a year: the height where it begins and its rank in time. */
@Immutable
data class YearMark(val year: Int, val y: Float, val t: Float)

/** A whole world, laid out. [thread] is (x, y, z, t) per point, smooth through every card in time order. */
@Immutable
class ThreadWorld(
    val cards: List<ThreadCard>,
    val places: List<ThreadPlace>,
    val years: List<YearMark>,
    val thread: List<FloatArray>,
    val radius: Float,
    val height: Float,
) {
    /** The card [now] has reached (the last one at or before it). */
    fun cardAt(now: Float): Int = if (cards.isEmpty()) -1 else ((now.coerceIn(0f, 1f) * (cards.size - 1)) + 1e-3f).toInt()

    /** The point of the thread at [now] (x, y, z). */
    fun threadAt(now: Float): FloatArray {
        if (thread.isEmpty()) return floatArrayOf(0f, 0f, 0f)
        val n = now.coerceIn(0f, 1f)
        for (i in 1 until thread.size) {
            val a = thread[i - 1]
            val b = thread[i]
            if (b[3] >= n) {
                val f = if (b[3] - a[3] < 1e-6f) 1f else ((n - a[3]) / (b[3] - a[3])).coerceIn(0f, 1f)
                return floatArrayOf(a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f)
            }
        }
        return thread.last().copyOf(3)
    }

    companion object {
        val Empty = ThreadWorld(emptyList(), emptyList(), emptyList(), emptyList(), 4f, 4f)
    }
}

/** Metres east and north of ([lat0], [lon0]): flat-earth, good within a country. Pure. */
fun eastNorth(lat0: Double, lon0: Double, lat: Double, lon: Double): Pair<Double, Double> =
    (lon - lon0) * 111_320.0 * cos(lat0 * PI / 180.0) to (lat - lat0) * 110_540.0

/** A real distance on the ground map: 150 m ≈ 1.1, 1 km ≈ 3.2, 10 km ≈ 6.3, 100 km ≈ 9.8, 1000 km ≈ 13. Pure. */
fun groundDistance(metres: Double): Float = (1.5 * ln(1.0 + metres / 150.0)).toFloat()

/** Rough metres between two points (equirectangular). Pure. */
fun metresBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val (e, n) = eastNorth(lat1, lon1, lat2, lon2)
    return hypot(e, n)
}

/** The short name of a place for its label: the widest part of an administrative name ("…, Thành phố Huế" → "Thành phố Huế"). */
fun shortPlaceName(name: String?): String? {
    val last = name?.split(',')?.map { it.trim() }?.lastOrNull { it.isNotEmpty() } ?: return null
    return if (last.length <= 24) last else last.take(23).trimEnd() + "…"
}

/** The pad radius of a place with [count] memories: 0 for one (the card stands on the pole), wider as they gather. Pure. */
fun padRadius(count: Int): Float = if (count <= 1) 0f else min(3.0f, 1.2f + 0.16f * count)

/** The gap in raw height between two memories [gapMillis] apart: same moment 0.35, a day ≈ 0.45, three months and more 1.0. Pure. */
fun timeStep(gapMillis: Long): Float {
    val days = max(0.0, gapMillis / 86_400_000.0)
    return 0.35f + 0.65f * min(1.0, ln(1.0 + days) / ln(91.0)).toFloat()
}

/**
 * The world of [memories]: the newest [THREAD_MAX] awake ones in time order. [yearOf] tells a moment's year (local
 * time by default; a parameter so tests are fixed). Pure.
 */
fun threadWorld(memories: List<Memory>, yearOf: (Long) -> Int = ::localYear): ThreadWorld {
    val chosen = memories.awake().sortedByDescending { it.createdAtMillis }.take(THREAD_MAX).sortedBy { it.createdAtMillis }
    if (chosen.isEmpty()) return ThreadWorld.Empty

    // 1. Places: each located memory joins the first place within PLACE_MERGE_METRES of where that place began.
    val seeds = ArrayList<DoubleArray>()
    val names = ArrayList<String?>()
    val placeOf = IntArray(chosen.size)
    var nowhere = -1
    chosen.forEachIndexed { i, m ->
        val loc = m.location
        if (loc == null) {
            if (nowhere < 0) { nowhere = seeds.size; seeds += doubleArrayOf(Double.NaN, Double.NaN); names += null }
            placeOf[i] = nowhere
        } else {
            val found = seeds.indexOfFirst { !it[0].isNaN() && metresBetween(it[0], it[1], loc.latitude, loc.longitude) <= PLACE_MERGE_METRES }
            placeOf[i] = if (found >= 0) found else { seeds += doubleArrayOf(loc.latitude, loc.longitude); names += null; seeds.size - 1 }
            if (names[placeOf[i]] == null) names[placeOf[i]] = shortPlaceName(m.placeName)
        }
    }
    val counts = IntArray(seeds.size).also { c -> placeOf.forEach { c[it]++ } }

    // 2. The ground map: direction kept, distance squeezed, around the middle of all places; pads pushed apart.
    val located = seeds.filter { !it[0].isNaN() }
    val lat0 = located.map { it[0] }.average().takeIf { !it.isNaN() } ?: 0.0
    val lon0 = located.map { it[1] }.average().takeIf { !it.isNaN() } ?: 0.0
    val points = seeds.mapIndexed { p, s ->
        if (s[0].isNaN()) floatArrayOf(0f, 0f, padRadius(counts[p]))
        else {
            val (e, n) = eastNorth(lat0, lon0, s[0], s[1])
            val d = hypot(e, n)
            val r = groundDistance(d)
            // East is +x; north is −z.
            if (d < 0.5) floatArrayOf(0f, 0f, padRadius(counts[p]))
            else floatArrayOf((e / d * r).toFloat(), (-n / d * r).toFloat(), padRadius(counts[p]))
        }
    }
    spread(points)
    val places = seeds.indices.map { p ->
        ThreadPlace(points[p][0], points[p][1], points[p][2], counts[p], names[p], !seeds[p][0].isNaN())
    }

    val radius = max(4f, places.maxOf { hypot(it.x, it.z) + it.radius } + CARD)

    // 3. Heights: time rises; the gap between two memories grows with the time between them, then fits the world.
    // The cube stands about as tall as it is wide, so time reads as clearly as place.
    val raw = FloatArray(chosen.size)
    for (i in 1 until chosen.size) raw[i] = raw[i - 1] + timeStep(chosen[i].createdAtMillis - chosen[i - 1].createdAtMillis)
    val height = max((chosen.size * 1.1f).coerceIn(6f, 44f), radius * 1.3f)
    val span = raw.last()
    fun yOf(i: Int) = 0.9f + if (span <= 0f) 0f else raw[i] / span * (height - 0.9f)

    // 4. Cards: fanned round their pad by the golden angle, in the order they were taken there.
    val seen = IntArray(seeds.size)
    val cards = chosen.mapIndexed { i, m ->
        val p = places[placeOf[i]]
        val k = seen[placeOf[i]]++
        val a = k * GOLDEN_ANGLE
        ThreadCard(m, placeOf[i], p.x + cos(a) * p.radius, yOf(i), p.z + sin(a) * p.radius,
            if (chosen.size == 1) 1f else i / (chosen.size - 1).toFloat())
    }

    // 5. Year floors: where each year's first memory rises, a little below it.
    val years = ArrayList<YearMark>()
    var last = Int.MIN_VALUE
    cards.forEachIndexed { i, c ->
        val y = yearOf(c.memory.createdAtMillis)
        if (y != last) {
            years += YearMark(y, if (i == 0) 0.35f else (cards[i - 1].y + c.y) / 2f, c.t)
            last = y
        }
    }

    return ThreadWorld(cards, places, years.takeLast(THREAD_LABELS), threadCurve(cards), radius, height)
}

private const val GOLDEN_ANGLE = 2.3999632f

private fun localYear(millis: Long): Int = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.YEAR)

/** Pushes pads (x, z, radius) apart until none overlaps another with room for the cards between. Pure, in place. */
fun spread(points: List<FloatArray>, room: Float = CARD * 1.3f) {
    repeat(120) {
        var moved = false
        for (i in points.indices) for (j in i + 1 until points.size) {
            val a = points[i]
            val b = points[j]
            val gap = a[2] + b[2] + room
            var dx = b[0] - a[0]
            var dz = b[1] - a[1]
            var d = sqrt(dx * dx + dz * dz)
            if (d >= gap) continue
            if (d < 1e-4f) { val k = (i * 7 + j * 3) * 0.9f; dx = cos(k); dz = sin(k); d = 1f }
            val push = (gap - d) / 2f + 0.005f
            a[0] -= dx / d * push; a[1] -= dz / d * push
            b[0] += dx / d * push; b[1] += dz / d * push
            moved = true
        }
        if (!moved) return
    }
}

/**
 * The thread: from the ground under the first card up through every card in time order, smoothed with
 * Catmull-Rom ([steps] points per gap). Each point is (x, y, z, t). Pure.
 */
fun threadCurve(cards: List<ThreadCard>, steps: Int = 10): List<FloatArray> {
    if (cards.isEmpty()) return emptyList()
    val keys = ArrayList<FloatArray>(cards.size + 1)
    keys += floatArrayOf(cards[0].x, 0.05f, cards[0].z, 0f)
    cards.forEach { keys += floatArrayOf(it.x, it.y - CARD / 2f, it.z, it.t) }
    if (keys.size == 2) return keys
    val out = ArrayList<FloatArray>()
    for (k in 0 until keys.size - 1) {
        val p0 = keys[max(0, k - 1)]
        val p1 = keys[k]
        val p2 = keys[k + 1]
        val p3 = keys[min(keys.size - 1, k + 2)]
        for (s in 0 until steps) {
            val u = s / steps.toFloat()
            out += FloatArray(4) { c -> if (c == 3) p1[3] + (p2[3] - p1[3]) * u else catmull(p0[c], p1[c], p2[c], p3[c], u) }
        }
    }
    out += keys.last()
    return out
}

private fun catmull(p0: Float, p1: Float, p2: Float, p3: Float, u: Float): Float {
    val u2 = u * u
    val u3 = u2 * u
    return 0.5f * (2f * p1 + (-p0 + p2) * u + (2f * p0 - 5f * p1 + 4f * p2 - p3) * u2 + (-p0 + 3f * p1 - 3f * p2 + p3) * u3)
}

// ---------------------------------------------------------------------------------------------------------------------
// The camera: it orbits a target. Matrices are column-major, as OpenGL reads them.

/** Where the camera looks from: round [x], [y], [z] at [yaw] (0 looks north from the south), [pitch] up, [distance] away. */
@Immutable
data class Orbit(val x: Float, val y: Float, val z: Float, val yaw: Float, val pitch: Float, val distance: Float) {
    /** The eye position. */
    fun eye(): FloatArray {
        val c = cos(pitch)
        return floatArrayOf(x + distance * c * sin(yaw), y + distance * sin(pitch), z + distance * c * cos(yaw))
    }

    /** This orbit [f] of the way to [to] (yaw the short way round). */
    fun lerp(to: Orbit, f: Float): Orbit {
        var dy = (to.yaw - yaw) % TAU
        if (dy > PI) dy -= TAU
        if (dy < -PI) dy += TAU
        return Orbit(x + (to.x - x) * f, y + (to.y - y) * f, z + (to.z - z) * f, yaw + dy * f, pitch + (to.pitch - pitch) * f,
            distance + (to.distance - distance) * f)
    }

    /** Pitch and distance kept where the world still reads. */
    fun clamped(world: ThreadWorld): Orbit = copy(pitch = pitch.coerceIn(-0.15f, 1.35f),
        distance = distance.coerceIn(CARD * 1.6f, max(16f, (world.radius + world.height) * 4f)))

    companion object {
        /**
         * The whole world in view, from a little above and to the side: the nearest distance at which every card and
         * pad projects inside the screen's free band (between the top bar and the time bar), found by projecting them.
         */
        fun overview(world: ThreadWorld, aspect: Float): Orbit {
            val yaw = 0.65f
            val pitch = 0.36f
            val rx = cos(yaw); val rz = -sin(yaw)
            val pts = ArrayList<FloatArray>()
            for (c in world.cards) for (sx in floatArrayOf(-0.5f, 0.5f)) for (sy in floatArrayOf(-0.5f, 0.5f)) {
                pts += floatArrayOf(c.x + rx * sx * CARD, c.y + sy * CARD, c.z + rz * sx * CARD)
            }
            world.places.forEach { pts += floatArrayOf(it.x, 0f, it.z) }
            var ty = world.height * 0.45f
            if (pts.isEmpty()) return Orbit(0f, ty, 0f, yaw, pitch, 12f)
            val a = max(0.2f, aspect)
            fun ndc(o: Orbit): List<FloatArray>? {
                val vp = Mat4.multiply(Mat4.perspective(FOV_Y, a, 0.1f, o.distance * 4f + 80f),
                    Mat4.lookAt(o.eye(), floatArrayOf(o.x, o.y, o.z)))
                return pts.map { p -> Mat4.clip(vp, p[0], p[1], p[2]).let { c -> if (c[3] <= 0.05f) return null; floatArrayOf(c[0] / c[3], c[1] / c[3]) } }
            }
            fun fits(o: Orbit) = ndc(o)?.all { it[0] in -FIT_X..FIT_X && it[1] in FIT_LOW..FIT_HIGH } == true
            var d = 20f
            repeat(4) {
                var lo = 1f
                var hi = 4000f
                repeat(30) { val mid = (lo + hi) / 2f; if (fits(Orbit(0f, ty, 0f, yaw, pitch, mid))) hi = mid else lo = mid }
                d = hi
                // Centre the world in the free band, then fit again.
                val ys = ndc(Orbit(0f, ty, 0f, yaw, pitch, d))?.map { it[1] } ?: return@repeat
                val off = (ys.min() + ys.max()) / 2f - (FIT_LOW + FIT_HIGH) / 2f
                ty += off * d * kotlin.math.tan(FOV_Y / 2f)
            }
            return Orbit(0f, ty, 0f, yaw, pitch, d)
        }

        /** Close to [card], from the side the camera already looks from. */
        fun at(card: ThreadCard, from: Orbit): Orbit =
            Orbit(card.x, card.y - CARD * 0.35f, card.z, from.yaw, (from.pitch).coerceIn(0.05f, 0.45f), CARD * 6f)
    }
}

const val FOV_Y = 0.85f

/** The part of the screen (NDC) the overview fills: clear of the top bar and the time bar. */
private const val FIT_X = 0.9f
private const val FIT_LOW = -0.42f
private const val FIT_HIGH = 0.76f
private const val TAU = (2.0 * PI).toFloat()

/** The ease of a camera flight (smooth start and stop), 0…1. Pure. */
fun ease(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

object Mat4 {
    fun perspective(fovY: Float, aspect: Float, near: Float, far: Float): FloatArray {
        val f = 1f / kotlin.math.tan(fovY / 2f)
        return FloatArray(16).also {
            it[0] = f / aspect; it[5] = f; it[10] = (far + near) / (near - far); it[11] = -1f; it[14] = 2f * far * near / (near - far)
        }
    }

    fun lookAt(eye: FloatArray, target: FloatArray): FloatArray {
        var fx = target[0] - eye[0]; var fy = target[1] - eye[1]; var fz = target[2] - eye[2]
        val fl = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6f); fx /= fl; fy /= fl; fz /= fl
        // side = f × up(0,1,0)
        var sx = -fz; var sz = fx
        val sl = sqrt(sx * sx + sz * sz).coerceAtLeast(1e-6f); sx /= sl; sz /= sl
        // up = side × f
        val ux = -sz * fy; val uy = sz * fx - sx * fz; val uz = sx * fy
        return floatArrayOf(
            sx, ux, -fx, 0f,
            0f, uy, -fy, 0f,
            sz, uz, -fz, 0f,
            -(sx * eye[0] + sz * eye[2]), -(ux * eye[0] + uy * eye[1] + uz * eye[2]), fx * eye[0] + fy * eye[1] + fz * eye[2], 1f,
        )
    }

    fun multiply(a: FloatArray, b: FloatArray): FloatArray = FloatArray(16).also { out ->
        for (c in 0 until 4) for (r in 0 until 4) {
            var s = 0f
            for (k in 0 until 4) s += a[k * 4 + r] * b[c * 4 + k]
            out[c * 4 + r] = s
        }
    }

    /** Clip coordinates (x, y, z, w) of a world point. */
    fun clip(m: FloatArray, x: Float, y: Float, z: Float): FloatArray = FloatArray(4) { r -> m[r] * x + m[4 + r] * y + m[8 + r] * z + m[12 + r] }
}

/** The view-projection matrix of [orbit] on a [width] × [height] screen. Pure. */
fun viewProjection(orbit: Orbit, width: Int, height: Int): FloatArray {
    val far = orbit.distance * 4f + 80f
    return Mat4.multiply(Mat4.perspective(FOV_Y, width / max(1f, height.toFloat()), 0.1f, far),
        Mat4.lookAt(orbit.eye(), floatArrayOf(orbit.x, orbit.y, orbit.z)))
}

/** Screen pixels (x down-right) of a world point, or null behind the camera. Pure. */
fun project(vp: FloatArray, width: Int, height: Int, x: Float, y: Float, z: Float): FloatArray? {
    val c = Mat4.clip(vp, x, y, z)
    if (c[3] <= 0.05f) return null
    return floatArrayOf((c[0] / c[3] * 0.5f + 0.5f) * width, (0.5f - c[1] / c[3] * 0.5f) * height, c[3])
}

/**
 * The card under a tap at ([tx], [ty]) on a [width] × [height] screen, or −1: of the cards whose drawn square holds
 * the tap (with a little slack), the one nearest the camera. [now] skips nothing; faded cards can be tapped too. Pure.
 */
fun pickCard(world: ThreadWorld, vp: FloatArray, width: Int, height: Int, tx: Float, ty: Float, selected: Int = -1): Int {
    val focal = height / 2f / kotlin.math.tan(FOV_Y / 2f)
    var best = -1
    var bestDepth = Float.MAX_VALUE
    world.cards.forEachIndexed { i, c ->
        val p = project(vp, width, height, c.x, c.y, c.z) ?: return@forEachIndexed
        val half = (if (i == selected) SELECTED_SCALE else 1f) * CARD * 0.5f * focal / p[2] * 1.15f
        val slack = max(half, 22f)
        if (kotlin.math.abs(tx - p[0]) <= slack && kotlin.math.abs(ty - p[1]) <= slack && p[2] < bestDepth) {
            best = i; bestDepth = p[2]
        }
    }
    return best
}

/** How much bigger the chosen card is drawn. */
const val SELECTED_SCALE = 1.35f

/** How long the replay of [cards] memories takes (seconds): about 1.6 s each, 8–60 s in all. Pure. */
fun replaySeconds(cards: Int): Float = (cards * 1.6f).coerceIn(8f, 60f)

/** Yaw speed after a fling slows by this factor each second (and stops under [FLING_STOP]). Pure helpers. */
fun flingDecay(velocity: Float, seconds: Float): Float = velocity * kotlin.math.exp(-4.5f * seconds)

const val FLING_STOP = 0.04f
