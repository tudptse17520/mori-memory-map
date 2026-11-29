package com.mori.memorymap.feature.plus.trips

import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.awake
import com.mori.memorymap.feature.passport.ABROAD
import com.mori.memorymap.feature.passport.provinceOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * "Chuyến đi tự động" (Mori+, owner request 2026-11-13): trips found on the device from one's own memories. Home is the
 * place with the most memories (a 0.1° cell, about 11 km); a trip is a run of placed memories away from home (over
 * [AWAY_KM]) with no gap longer than [GAP_HOURS], or a run that moves between places far apart. Pure.
 */

const val AWAY_KM = 30.0
const val GAP_HOURS = 36L
const val MIN_TRIP_MEMORIES = 2

@Immutable
data class Trip(
    val memories: List<Memory>,
    /** Places of the trip by first visit ("Đà Lạt", "Nha Trang"), abroad as [ABROAD]. */
    val places: List<String>,
    val startMillis: Long,
    val endMillis: Long,
    /** Kilometres between the memories in order (as the crow flies). */
    val km: Double,
    val days: Int,
) {
    val id: String get() = memories.first().id
    val cover: Memory get() = memories.firstOrNull { it.favorite } ?: memories.first()
}

fun kmBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = (lat2 - lat1) * PI / 180.0
    val dLon = (lon2 - lon1) * PI / 180.0
    val a = sin(dLat / 2) * sin(dLat / 2) + cos(lat1 * PI / 180.0) * cos(lat2 * PI / 180.0) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
}

/** The home cell's centre: the mean of the memories in the busiest 0.1° cell, or null with no placed memory. Pure. */
fun home(memories: List<Memory>): Pair<Double, Double>? {
    val placed = memories.mapNotNull { it.location }
    if (placed.isEmpty()) return null
    val busiest = placed.groupBy { floor(it.latitude * 10).toInt() to floor(it.longitude * 10).toInt() }.maxBy { it.value.size }.value
    return busiest.map { it.latitude }.average() to busiest.map { it.longitude }.average()
}

/** The trips in [memories], newest first. Pure. */
fun trips(memories: List<Memory>, zone: ZoneId): List<Trip> {
    val placed = memories.awake().filter { it.location != null }.sortedBy { it.createdAtMillis }
    val base = home(placed) ?: return emptyList()
    fun away(m: Memory) = kmBetween(base.first, base.second, m.location!!.latitude, m.location.longitude) > AWAY_KM
    val runs = ArrayList<MutableList<Memory>>()
    var current: MutableList<Memory>? = null
    for (m in placed) {
        val last = current?.lastOrNull()
        val closeInTime = last != null && m.createdAtMillis - last.createdAtMillis <= GAP_HOURS * 3_600_000L
        if (away(m)) {
            if (current != null && closeInTime) current += m else { current = mutableListOf(m); runs += current }
        } else {
            current = null
        }
    }
    return runs.filter { it.size >= MIN_TRIP_MEMORIES }.map { run ->
        val km = run.zipWithNext { a, b -> kmBetween(a.location!!.latitude, a.location.longitude, b.location!!.latitude, b.location.longitude) }.sum()
        val first = Instant.ofEpochMilli(run.first().createdAtMillis).atZone(zone).toLocalDate()
        val last = Instant.ofEpochMilli(run.last().createdAtMillis).atZone(zone).toLocalDate()
        Trip(run.toList(), run.mapNotNull { provinceOf(it) }.distinct(), run.first().createdAtMillis, run.last().createdAtMillis, km,
            (last.toEpochDay() - first.toEpochDay()).toInt() + 1)
    }.sortedByDescending { it.startMillis }
}

/** The trip's memories by day, in order. Pure. */
fun tripDays(trip: Trip, zone: ZoneId): List<Pair<LocalDate, List<Memory>>> =
    trip.memories.groupBy { Instant.ofEpochMilli(it.createdAtMillis).atZone(zone).toLocalDate() }.toList().sortedBy { it.first }
