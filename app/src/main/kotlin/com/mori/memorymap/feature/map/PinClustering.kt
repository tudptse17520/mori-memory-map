package com.mori.memorymap.feature.map

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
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

/** Clustering stops here: from this zoom every pin is drawn on its own (pins on one exact spot stay stacked). */
const val CLUSTER_MAX_ZOOM = 16.0

/** Two markers closer than this (dp, centre to centre) merge: the 64 dp Marker/Photo frame, so they never overlap. */
const val CLUSTER_RADIUS_DP = 64.0

/**
 * Greedy, order-independent clustering in Web Mercator dp at [zoom] (MapLibre: 512 dp world at zoom 0). Pins are taken
 * newest first (ties by id); each unassigned pin starts a cluster and takes every unassigned pin within [radiusDp] of
 * it. Same pins and zoom → same clusters, whatever the input order. At or above [CLUSTER_MAX_ZOOM]: one per pin.
 */
fun clusterPins(pins: List<MemoryPin>, zoom: Double, radiusDp: Double = CLUSTER_RADIUS_DP): List<PinCluster> {
    val ordered = pins.sortedWith(compareByDescending<MemoryPin> { it.createdAtMillis }.thenBy { it.memoryId })
    if (zoom >= CLUSTER_MAX_ZOOM) return ordered.map { PinCluster(listOf(it)) }
    val world = 512.0 * 2.0.pow(zoom)
    val points = ordered.map { projectDp(it, world) }
    val taken = BooleanArray(ordered.size)
    val radius2 = radiusDp * radiusDp
    val clusters = mutableListOf<PinCluster>()
    for (i in ordered.indices) {
        if (taken[i]) continue
        taken[i] = true
        val members = mutableListOf(ordered[i])
        for (j in i + 1 until ordered.size) {
            if (taken[j]) continue
            val dx = wrappedDx(points[i].first, points[j].first, world)
            val dy = points[i].second - points[j].second
            if (dx * dx + dy * dy <= radius2) {
                taken[j] = true
                members += ordered[j]
            }
        }
        clusters += PinCluster(members)
    }
    return clusters
}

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
