package com.mori.memorymap.feature.plus

import android.content.Context
import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.awake
import java.time.Instant
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * One star of a year's constellation ("Chòm sao ký ức", Mori+, owner request 2026-11-12): a memory placed in the sky
 * at [x], [y] (0…1), as bright as its photos ([magnitude] 0…1), tinted by its season ([hue], degrees).
 */
@Immutable
data class StarPoint(val memoryId: String, val x: Float, val y: Float, val magnitude: Float, val hue: Float, val millis: Long)

/** The years that have a constellation (any awake memory), newest first. Pure. */
fun constellationYears(memories: List<Memory>, zone: ZoneId): List<Int> =
    memories.awake().map { Instant.ofEpochMilli(it.createdAtMillis).atZone(zone).year }.distinct().sortedDescending()

/**
 * The stars of [year], in the order they were made. A memory with a place sits where its place sits among that year's
 * places (stretched to fill the sky, with a slight dome); one without a place gets a fixed spot from its id near the
 * middle, so the sky never changes between visits. Pure.
 */
fun constellationStars(memories: List<Memory>, year: Int, zone: ZoneId): List<StarPoint> {
    val ofYear = memories.awake().filter { Instant.ofEpochMilli(it.createdAtMillis).atZone(zone).year == year }
        .sortedBy { it.createdAtMillis }
    if (ofYear.isEmpty()) return emptyList()
    val placed = ofYear.mapNotNull { m -> m.location?.let { m to it } }
    val minLat = placed.minOfOrNull { it.second.latitude } ?: 0.0
    val maxLat = placed.maxOfOrNull { it.second.latitude } ?: 0.0
    val minLon = placed.minOfOrNull { it.second.longitude } ?: 0.0
    val maxLon = placed.maxOfOrNull { it.second.longitude } ?: 0.0
    val spanLat = max(maxLat - minLat, 1e-6)
    val spanLon = max(maxLon - minLon, 1e-6)
    return ofYear.map { m ->
        val (x, y) = m.location?.let { loc ->
            val u = if (placed.size == 1) 0.5 else (loc.longitude - minLon) / spanLon
            val v = if (placed.size == 1) 0.5 else 1 - (loc.latitude - minLat) / spanLat
            // A slight dome: points bow towards the centre near the edges, like a sky seen from below.
            val du = u - 0.5
            val dv = v - 0.5
            val bow = 1 - 0.12 * (du * du + dv * dv)
            (0.5 + du * 0.8 * bow).toFloat() to (0.5 + dv * 0.8 * bow).toFloat()
        } ?: run {
            val h = m.id.hashCode()
            val a = (h and 0xFFFF) / 65535.0 * Math.PI * 2
            val r = 0.08 + ((h ushr 16) and 0xFF) / 255.0 * 0.22
            (0.5 + cos(a) * r).toFloat() to (0.5 + sin(a) * r).toFloat()
        }
        val month = Instant.ofEpochMilli(m.createdAtMillis).atZone(zone).monthValue
        StarPoint(m.id, x, y, (0.35f + 0.13f * m.photoFiles.size).coerceAtMost(1f), seasonHue(month), m.createdAtMillis)
    }
}

/** A season's colour for a month: spring green-gold, summer amber, autumn rose, winter ice blue. Pure. */
fun seasonHue(month: Int): Float = when (month) {
    in 2..4 -> 95f
    in 5..7 -> 40f
    in 8..10 -> 340f
    else -> 205f
}

/** The names the user gave their constellations, per year, on this device. */
class ConstellationNames private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("constellations", Context.MODE_PRIVATE)
    fun name(year: Int): String? = prefs.getString(year.toString(), null)?.takeIf { it.isNotBlank() }
    fun rename(year: Int, name: String) = prefs.edit().putString(year.toString(), name.trim().take(40)).apply()

    companion object {
        @Volatile private var instance: ConstellationNames? = null
        fun of(context: Context) = instance ?: synchronized(this) { instance ?: ConstellationNames(context.applicationContext).also { instance = it } }
    }
}
