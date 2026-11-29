package com.mori.memorymap.feature.map

import org.junit.Assert.*
import org.junit.Test

class BottomNavGeometryTest {
    @Test fun divisionCoversEveryPixelAndLimitsRoundingAcrossDensities() {
        for (width in 240..2400) {
            val edges = navSlotEdges(width)
            val widths = edges.zipWithNext { a, b -> b - a }
            assertEquals(width, widths.sum())
            assertTrue(widths.max() - widths.min() <= 1)
            val cameraCenter = (edges[2] + edges[3]) / 2.0
            assertTrue(kotlin.math.abs(cameraCenter - width / 2.0) <= .5)
            val centers = edges.zipWithNext { a, b -> (a + b) / 2.0 }
            assertTrue(centers.zipWithNext { a, b -> b - a }.all { kotlin.math.abs(it - width / 5.0) <= 1 })
        }
    }

    @Test fun mirroredEdgesHaveNoMissingOrOverlappingPixels() {
        for (width in listOf(840, 960, 1059, 1113, 1320, 997)) {
            val logical = navSlotEdges(width)
            val physical = logical.map { width - it }.reversed()
            assertEquals(logical, physical)
        }
    }
}
