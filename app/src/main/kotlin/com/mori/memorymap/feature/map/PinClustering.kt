package com.mori.memorymap.feature.map

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/**
 * Pins the map draws as one marker (UI12 E): Marker/Photo 10:229 for one memory, Marker/Cluster 10:237 (the newest
 * memory's photo + Cluster count) for several. [lead] is the newest pin; the marker sits at its position. [pins] is
 * never empty and every input pin is in exactly one cluster.
 */
@Immutable
data class PinCluster(val pins: List<MemoryPin>) {
    init {
        require(pins.isNotEmpty())
    }

    val lead: MemoryPin get() = pins.first()
    val isSingle: Boolean get() = pins.size == 1

    /** Stable map feature id: the lead memory plus the size (a new member changes the marker image). */
    val key: String get() = if (isSingle) lead.memoryId else "${lead.memoryId}+${pins.size}"
}

// The largest bitmap includes an author label and a count. Both styles share a bottom-centre anchor.
private const val markerWidthDp = 86.0
private const val markerHeightDp = 102.0

/**
 * The newest photo becomes the lead. Older photos whose marker would touch an existing lead join its cluster.
 * Only leads enter the spatial grid. The same screen-space bounds apply at every zoom, including identical locations.
 */
fun clusterPins(pins: List<MemoryPin>, zoom: Double): List<PinCluster> {
    val ordered = pins.sortedWith(compareByDescending<MemoryPin> { it.createdAtMillis }.thenBy { it.memoryId })
    val world = 512.0 * 2.0.pow(zoom)
    val columns = floor(world / markerWidthDp).toInt().coerceAtLeast(1)
    val cellWidth = world / columns
    val cells = hashMapOf<Pair<Int, Int>, MutableList<Int>>()
    val leads = mutableListOf<Pair<Double, Double>>()
    val groups = mutableListOf<MutableList<MemoryPin>>()
    for (pin in ordered) {
        val (x, y) = projectDp(pin, world)
        val column = (x / cellWidth).toInt().coerceAtMost(columns - 1)
        val row = (y / markerHeightDp).toInt()
        var first = Int.MAX_VALUE
        for (dy in -1..1) for (dx in -1..1) {
            val nearby = Math.floorMod(column + dx, columns) to (row + dy)
            for (index in cells[nearby].orEmpty()) {
                val (leadX, leadY) = leads[index]
                if (index < first && wrappedDx(x, leadX, world) <= markerWidthDp && abs(y - leadY) <= markerHeightDp) {
                    first = index
                }
            }
        }
        if (first != Int.MAX_VALUE) groups[first].add(pin)
        else {
            cells.getOrPut(column to row) { mutableListOf() }.add(leads.size)
            leads.add(x to y)
            groups.add(mutableListOf(pin))
        }
    }
    return groups.map(::PinCluster)
}

internal const val FRIEND_CLUSTER_PREFIX = "friend:"

internal fun FriendMemoryPin.asClusterPin() = MemoryPin(
    FRIEND_CLUSTER_PREFIX + shareId, latitude, longitude, capturedAt,
)

/** Text of Cluster count: the number of memories, capped so the 32 dp badge stays readable. */
fun clusterCountLabel(count: Int): String = if (count > 99) "99+" else count.toString()

private fun projectDp(pin: MemoryPin, world: Double): Pair<Double, Double> {
    val lat = pin.latitude.coerceIn(-85.05112878, 85.05112878) * PI / 180
    val x = (pin.longitude + 180.0) / 360.0 * world
    val y = (1 - ln(tan(lat) + 1 / cos(lat)) / PI) / 2 * world
    return x to y
}

/** Horizontal distance on a world that wraps at the antimeridian. */
private fun wrappedDx(a: Double, b: Double, world: Double): Double {
    val d = abs(a - b)
    return minOf(d, world - d)
}
