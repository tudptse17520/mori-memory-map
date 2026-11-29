package com.mori.memorymap.feature.plus.jar

import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.awake
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * "Lọ đom đóm" (Mori+, owner 2026-11-17, in place of "Phim ký ức"): every memory a firefly in a glass jar. The newest
 * [JAR_MAX_FIREFLIES] are in it.
 */
const val JAR_MAX_FIREFLIES = 60

/** Half the jar's inner width at its neck, and where its shoulders reach full width (the jar's own space, 0…1). */
const val JAR_NECK_HALF = 0.25f
const val JAR_SHOULDER = 0.17f
private const val JAR_MARGIN = 0.05f

/**
 * One firefly: its memory, a seed for its own way of flying, its colour ([hue], by the season it was made in), how
 * bright it is ([glow], newer is brighter) and its blinking (every [blinkMillis], starting at [phase]).
 */
@Immutable
data class Firefly(val memoryId: String, val seed: Int, val hue: Float, val glow: Float, val blinkMillis: Int, val phase: Float)

/**
 * The jar's fireflies: the newest awake memories whose photo is on this device ([hasPhoto]: one without would bloom into
 * an empty card), at most [JAR_MAX_FIREFLIES]. Pure.
 */
fun jarFireflies(memories: List<Memory>, nowMillis: Long, zone: ZoneId, hasPhoto: (Memory) -> Boolean = { true }): List<Firefly> =
    memories.awake().filter(hasPhoto).sortedByDescending { it.createdAtMillis }.take(JAR_MAX_FIREFLIES).map { m ->
        val seed = m.id.hashCode()
        val month = Instant.ofEpochMilli(m.createdAtMillis).atZone(zone).monthValue
        val days = ((nowMillis - m.createdAtMillis) / 86_400_000L).coerceAtLeast(0)
        Firefly(
            memoryId = m.id,
            seed = seed,
            hue = seasonHue(month),
            glow = 1f - 0.6f * (days / 365f).coerceAtMost(1f),
            blinkMillis = 2_200 + Math.floorMod(seed, 2_600),
            phase = Math.floorMod(seed ushr 8, 1_000) / 1_000f,
        )
    }

/** A firefly's colour by season: cool jade in winter, lime in spring, warm gold in summer, amber in autumn. Pure. */
fun seasonHue(month: Int): Float = when (month) {
    12, 1, 2 -> 160f
    in 3..5 -> 95f
    in 6..8 -> 55f
    else -> 36f
}

/**
 * How brightly a firefly shines at [millis] (0…1): a short flash in each blink, a soft glow between, dimmer when the jar
 * [rest]s (1 = asleep: a steady low glow). Pure.
 */
fun fireflyLight(fly: Firefly, millis: Long, rest: Float): Float {
    val t = ((millis.toDouble() / fly.blinkMillis + fly.phase) % 1.0).toFloat()
    val flash = if (t < 0.24f) sin(PI.toFloat() * t / 0.24f) else 0f
    val awake = (0.3f + 0.7f * flash * flash) * fly.glow
    val asleep = 0.3f * fly.glow
    return awake + (asleep - awake) * rest.coerceIn(0f, 1f)
}

/** Half the jar's inner width at height [y] (0 = the neck, 1 = the bottom): narrow at the neck, full below the shoulders. Pure. */
fun jarHalfWidth(y: Float): Float {
    if (y >= JAR_SHOULDER) return 0.5f
    val t = (y / JAR_SHOULDER).coerceIn(0f, 1f)
    val s = t * t * (3 - 2 * t)
    return JAR_NECK_HALF + (0.5f - JAR_NECK_HALF) * s
}

/**
 * The fireflies flying in the jar, in the jar's own space (x and y 0…1, y down). Each wanders on its own smooth path;
 * the phone's tilt ([step]'s gx, gy) draws them to the low side; a shake ([shake]) sends them swirling; a touch ([lure])
 * calls them for a moment; resting lets them sink and settle at the bottom. Never leaves the glass.
 */
class JarSwarm(val flies: List<Firefly>, random: Random = Random(7)) {
    val x = FloatArray(flies.size) { 0.2f + random.nextFloat() * 0.6f }
    val y = FloatArray(flies.size) { 0.3f + random.nextFloat() * 0.6f }
    private val vx = FloatArray(flies.size)
    private val vy = FloatArray(flies.size)
    private var swirl = 0f
    private var lureX = 0f
    private var lureY = 0f
    private var lure = 0f

    /** A shake: everyone swirls round the jar, faster for a moment. */
    fun shake(strength: Float = 1f) {
        swirl = (swirl + strength).coerceAtMost(1.6f)
        for (i in flies.indices) {
            val r = Random(flies[i].seed + (swirl * 1000).toInt())
            vx[i] += (r.nextFloat() - 0.5f) * 0.9f
            vy[i] += (r.nextFloat() - 0.5f) * 0.9f
        }
    }

    /** A touch at ([px], [py]) in the jar's space: the fireflies come towards it for a moment. */
    fun lure(px: Float, py: Float) {
        lureX = px; lureY = py; lure = 1f
    }

    /** Puts firefly [i] back at ([px], [py]) (one that was taken out and released). */
    fun place(i: Int, px: Float, py: Float) {
        x[i] = px; y[i] = py; vx[i] = 0f; vy[i] = 0f
    }

    /** Moves everyone on by [dt] seconds at time [t] seconds; [gx], [gy] the tilt (-1…1), [rest] 0 awake … 1 asleep. */
    fun step(dt: Float, t: Float, gx: Float, gy: Float, rest: Float) {
        val awake = 1f - rest.coerceIn(0f, 1f)
        val damping = exp(-dt * (1.4f + 3f * rest))
        for (i in flies.indices) {
            val f = flies[i]
            val s = f.seed
            // A wandering heading that turns smoothly, each in its own way.
            val heading = (s and 0xFF) / 40f + sin(t * (0.35f + (s ushr 8 and 0x0F) / 40f) + (s ushr 12 and 0xFF) / 30f) * 2.2f +
                sin(t * (0.9f + (s ushr 20 and 0x0F) / 30f)) * 0.9f
            var ax = cos(heading) * 0.42f * awake
            var ay = sin(heading) * 0.42f * awake
            // The tilt pulls a little; resting lets them sink.
            ax += gx * 0.22f
            ay += gy * 0.12f + rest * 0.55f
            // The swirl of a shake: round the middle of the jar.
            if (swirl > 0.01f) {
                val dx = x[i] - 0.5f
                val dy = y[i] - 0.58f
                ax += -dy * 4.2f * swirl
                ay += dx * 4.2f * swirl
            }
            if (lure > 0.01f) {
                val dx = lureX - x[i]
                val dy = lureY - y[i]
                val d = hypot(dx, dy).coerceAtLeast(0.05f)
                ax += dx / d * 0.9f * lure
                ay += dy / d * 0.9f * lure
            }
            vx[i] = (vx[i] + ax * dt) * damping
            vy[i] = (vy[i] + ay * dt) * damping
            val speed = hypot(vx[i], vy[i])
            val cap = 0.55f + 0.6f * swirl
            if (speed > cap) { vx[i] *= cap / speed; vy[i] *= cap / speed }
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            keepInside(i)
        }
        swirl *= exp(-dt * 1.1f)
        lure *= exp(-dt * 1.6f)
    }

    private fun keepInside(i: Int) {
        val top = JAR_MARGIN
        val bottom = 1f - JAR_MARGIN
        if (y[i] < top) { y[i] = top; vy[i] = -vy[i] * 0.5f }
        if (y[i] > bottom) { y[i] = bottom; vy[i] = -vy[i] * 0.4f }
        val half = jarHalfWidth(y[i]) - JAR_MARGIN
        if (x[i] < 0.5f - half) { x[i] = 0.5f - half; vx[i] = -vx[i] * 0.5f }
        if (x[i] > 0.5f + half) { x[i] = 0.5f + half; vx[i] = -vx[i] * 0.5f }
    }
}
