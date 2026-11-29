package com.mori.memorymap.feature.map

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MemoryMapCanvasTest {
    private fun memory(id: String, at: Long, lat: Double?, lon: Double? = 106.77) =
        Memory(id, at, "$id.jpg", location = lat?.let { MemoryLocation(it, lon!!, 5f) })

    @Test
    fun onlyAttachedFiniteInRangeCoordinatesBecomePinsNewestFirst() {
        val pins = memoryPinsOf(listOf(
            memory("old", 1, 10.85),
            memory("none", 2, null),
            memory("nan", 3, Double.NaN),
            memory("north", 4, 90.5),
            memory("east", 5, 10.0, 180.1),
            memory("inf", 6, 10.0, Double.POSITIVE_INFINITY),
            memory("edge", 7, -90.0, -180.0),
            memory("new", 8, 21.03, 105.85),
        ))
        assertEquals(listOf("new", "edge", "old"), pins.map { it.memoryId })
        assertEquals(MemoryPin("new", 21.03, 105.85, 8), pins.first())
    }

    @Test
    fun anUnavailableStoreHasNoPinsAndTheIllustrationShowsNoGeography() {
        assertEquals(emptyList<MemoryPin>(), memoryPinsOf(null))
        assertFalse(IllustrationMapCanvas.showsGeography)
    }
}
