package com.mori.memorymap.feature.plus

import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.friends.SharedMemory
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.awake
import com.mori.memorymap.feature.memory.capsuleMetres
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** How close two memories must be to count as the same place (metres). */
const val CROSSING_METRES = 150.0

/**
 * "Dấu chân giao nhau" (Mori+): a place where the user and a friend both made a memory on different days, found only
 * from what the friend chose to share with the user (nothing else of theirs is known).
 */
@Immutable
data class Crossing(val mine: Memory, val theirs: SharedMemory, val metres: Double, val daysApart: Long)

/** One crossing per memory of the friend: the nearest of mine within [CROSSING_METRES] on another day, longest gap first. Pure. */
fun crossings(mine: List<Memory>, received: List<SharedMemory>, zone: ZoneId): List<Crossing> {
    val placed = mine.awake().filter { it.location != null }
    return received.filter { it.latitude != null && it.longitude != null && !it.hidden }.mapNotNull { theirs ->
        val theirDay = day(theirs.capturedAt, zone)
        placed.mapNotNull { m ->
            val loc = m.location!!
            val metres = capsuleMetres(loc.latitude, loc.longitude, theirs.latitude!!, theirs.longitude!!)
            val apart = kotlin.math.abs(day(m.createdAtMillis, zone).toEpochDay() - theirDay.toEpochDay())
            if (metres <= CROSSING_METRES && apart >= 1) Crossing(m, theirs, metres, apart) else null
        }.minByOrNull { it.metres }
    }.sortedByDescending { it.daysApart }
}

private fun day(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

/** "2 năm 3 tháng", "5 tháng", "12 ngày": a gap in the largest units that matter. Pure. */
fun gapParts(days: Long): Triple<Long, Long, Long> = Triple(days / 365, (days % 365) / 30, days % 365 % 30)

/** What "Bản đồ đôi" shows for one friend. */
@Immutable
data class Duo(
    val crossings: List<Crossing>,
    /** Days on which both made a memory (mine, and theirs shared with me). */
    val sameDays: Int,
    /** Memories exchanged both ways. */
    val exchanged: Int,
    /** The first memory either sent the other (its day), if any. */
    val firstShare: Long?,
    /** Points for the map: mine with a place, theirs with a place. */
    val myPoints: List<Pair<Double, Double>>,
    val theirPoints: List<Pair<Double, Double>>,
)

/** The duo of the user and the friend of [pairId]. Pure. */
fun duo(mine: List<Memory>, received: List<SharedMemory>, sent: List<SharedMemory>, pairId: String, zone: ZoneId): Duo {
    val theirs = received.filter { it.pairId == pairId && !it.hidden }
    val mineAwake = mine.awake()
    val myDays = mineAwake.map { day(it.createdAtMillis, zone) }.toSet()
    val exchangedList = theirs + sent.filter { it.pairId == pairId }
    return Duo(
        crossings = crossings(mineAwake, theirs, zone),
        sameDays = theirs.map { day(it.capturedAt, zone) }.toSet().count { it in myDays },
        exchanged = exchangedList.size,
        firstShare = exchangedList.minOfOrNull { it.capturedAt },
        myPoints = mineAwake.mapNotNull { m -> m.location?.let { it.latitude to it.longitude } },
        theirPoints = theirs.mapNotNull { s -> if (s.latitude != null && s.longitude != null) s.latitude to s.longitude else null },
    )
}
