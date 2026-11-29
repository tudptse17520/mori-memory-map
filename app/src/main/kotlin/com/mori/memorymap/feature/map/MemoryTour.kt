package com.mori.memorymap.feature.map

import com.mori.memorymap.feature.memory.Memory
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Owner request 2026-11-12: the Memory Map gets moments no other app has. The pure rules behind them: the stops of a
 * flight through one's memories, and the memories of this day in earlier years.
 */

/** A camera move a map provider performs: where, how close, how tilted and turned, and how long it takes. */
data class FlyRequest(
    val serial: Int,
    val latitude: Double,
    val longitude: Double,
    val zoom: Double,
    val tilt: Double = 0.0,
    val bearing: Double = 0.0,
    val millis: Int = 1_800,
    /** After arriving, the camera keeps circling by this many degrees over [orbitMillis] (a drone's slow orbit). */
    val orbit: Double = 0.0,
    val orbitMillis: Int = 0,
)

/** Stops further apart than this are separate (metres); closer ones are one place. */
internal const val TOUR_MERGE_METRES = 150.0

/** At most this many stops, spread evenly over the whole story when there are more. */
internal const val TOUR_MAX_STOPS = 12

/** Distance between two points on the Earth in metres (haversine). Pure. */
internal fun metresBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6_371_000.0
    val dLat = (lat2 - lat1) * PI / 180.0
    val dLon = (lon2 - lon1) * PI / 180.0
    val a = sin(dLat / 2) * sin(dLat / 2) + cos(lat1 * PI / 180.0) * cos(lat2 * PI / 180.0) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
}

/**
 * The flight's stops: memories with a place, oldest first; a memory at the same place as the stop before it (within
 * [TOUR_MERGE_METRES]) joins that stop; at most [TOUR_MAX_STOPS], kept evenly from first to last. Pure.
 */
internal fun tourStops(memories: List<Memory>): List<Memory> {
    val placed = memories.filter { it.location != null }.sortedBy { it.createdAtMillis }
    val merged = mutableListOf<Memory>()
    for (memory in placed) {
        val last = merged.lastOrNull()?.location
        val here = memory.location!!
        if (last == null || metresBetween(last.latitude, last.longitude, here.latitude, here.longitude) > TOUR_MERGE_METRES) {
            merged += memory
        }
    }
    if (merged.size <= TOUR_MAX_STOPS) return merged
    return List(TOUR_MAX_STOPS) { i -> merged[(i * (merged.size - 1).toDouble() / (TOUR_MAX_STOPS - 1)).toInt()] }
}

/**
 * The camera at stop [index] ("Bay 3D", owner request 2026-11-13): flown in like a drone, tilted as far as the map
 * allows, turned a little one way then the other, then circling slowly round the place while its photo shows. Pure.
 */
internal fun tourShot(index: Int, memory: Memory, serial: Int): FlyRequest {
    val place = memory.location!!
    val bearing = if (index % 2 == 0) -24.0 + index * 7 else 22.0 - index * 5
    return FlyRequest(serial, place.latitude, place.longitude, zoom = TOUR_ZOOM, tilt = TOUR_TILT, bearing = bearing,
        millis = TOUR_FLIGHT_MILLIS, orbit = if (index % 2 == 0) TOUR_ORBIT else -TOUR_ORBIT, orbitMillis = TOUR_HOLD_MILLIS.toInt())
}

/** The map's steepest tilt (MapLibre allows 60°), close enough to see streets, and the orbit while a stop shows. */
internal const val TOUR_TILT = 60.0
internal const val TOUR_ZOOM = 16.3
internal const val TOUR_ORBIT = 34.0

internal const val TOUR_FLIGHT_MILLIS = 3_000
internal const val TOUR_HOLD_MILLIS = 3_000L

/**
 * Memories made on this day of the month in earlier years, nearest year first, with how many years ago. Pure.
 */
internal fun onThisDay(memories: List<Memory>, today: LocalDate, zone: ZoneId): List<Pair<Memory, Int>> =
    memories.mapNotNull { memory ->
        val day = Instant.ofEpochMilli(memory.createdAtMillis).atZone(zone).toLocalDate()
        val years = today.year - day.year
        if (years >= 1 && day.monthValue == today.monthValue && day.dayOfMonth == today.dayOfMonth) memory to years else null
    }.sortedWith(compareBy<Pair<Memory, Int>> { it.second }.thenByDescending { it.first.createdAtMillis })
