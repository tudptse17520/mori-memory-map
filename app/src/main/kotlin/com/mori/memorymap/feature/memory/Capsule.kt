package com.mori.memorymap.feature.memory

import androidx.compose.runtime.Immutable
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * "Viên nang thời gian" (Mori+, owner request 2026-11-12): a memory sealed by its owner until a day ([opensAtMillis])
 * or until they stand at its place again ([atPlace]). Device only, like a favourite: never sent to the cloud, and it
 * hides the memory only in this app's own views (the photo file itself is untouched).
 */
@Immutable
data class Capsule(
    val sealedAtMillis: Long,
    val opensAtMillis: Long? = null,
    val atPlace: Boolean = false,
    /** When it was opened (null: still sealed). */
    val openedAtMillis: Long? = null,
)

/** Sealed and not opened yet: the memory sleeps. */
val Memory.sealed: Boolean get() = capsule != null && capsule.openedAtMillis == null

/** The memories that are not asleep in a capsule (what lists, the map and pickers show). Pure. */
fun List<Memory>.awake(): List<Memory> = filterNot { it.sealed }

/** How close to a capsule's place one must stand to open it (metres). */
const val CAPSULE_PLACE_METRES = 250.0

/**
 * Whether a sealed [memory] may open now: its day has come, or it opens at its place and [here] is within
 * [CAPSULE_PLACE_METRES] of it. Pure.
 */
fun capsuleReady(memory: Memory, nowMillis: Long, here: MemoryLocation?): Boolean {
    val capsule = memory.capsule ?: return false
    if (capsule.openedAtMillis != null) return false
    val byDay = capsule.opensAtMillis?.let { nowMillis >= it } == true
    val place = memory.location
    val byPlace = capsule.atPlace && here != null && place != null &&
        capsuleMetres(here.latitude, here.longitude, place.latitude, place.longitude) <= CAPSULE_PLACE_METRES
    return byDay || byPlace
}

/** What is left before a day: whole days, hours and minutes (never negative). Pure. */
@Immutable
data class Countdown(val days: Long, val hours: Long, val minutes: Long)

fun countdown(nowMillis: Long, untilMillis: Long): Countdown {
    val left = ((untilMillis - nowMillis) / 60_000L).coerceAtLeast(0)
    return Countdown(left / (24 * 60), left / 60 % 24, left % 60)
}

/** Great-circle distance in metres (kept here so the memory layer needs no map code). Pure. */
fun capsuleMetres(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
}
