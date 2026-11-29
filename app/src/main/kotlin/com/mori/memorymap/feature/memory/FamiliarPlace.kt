package com.mori.memorymap.feature.memory

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** "You Are Here Again" (Figma 37 / Familiar Place 15–19): how close counts as the same place. */
const val FAMILIAR_PLACE_METERS = 150.0

/** Distance in metres between two points on the Earth (haversine; plenty for 150 m). Pure. */
fun distanceMeters(a: MemoryLocation, b: MemoryLocation): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(b.latitude - a.latitude)
    val dLon = Math.toRadians(b.longitude - a.longitude)
    val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

/** A memory saved near here before, and how far it is. */
data class FamiliarPlace(val memory: Memory, val meters: Int, val visits: Int)

/**
 * The newest memory within [FAMILIAR_PLACE_METERS] of [here], with how many memories are that close: on this device
 * only, nothing is looked up. Null when none is near or [here] is unknown. Pure.
 */
fun familiarPlace(memories: List<Memory>?, here: MemoryLocation?): FamiliarPlace? {
    if (here == null) return null
    val near = memories.orEmpty().mapNotNull { memory ->
        memory.location?.let { distanceMeters(here, it) }?.takeIf { it <= FAMILIAR_PLACE_METERS }?.let { memory to it }
    }
    val newest = near.maxByOrNull { it.first.createdAtMillis } ?: return null
    return FamiliarPlace(newest.first, newest.second.toInt(), near.size)
}
