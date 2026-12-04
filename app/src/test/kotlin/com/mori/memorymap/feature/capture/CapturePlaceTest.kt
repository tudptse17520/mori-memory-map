package com.mori.memorymap.feature.capture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner 2026-12-03: a 100 m network fix is replaced by a GPS one; tiny changes do not start a new address lookup. */
class CapturePlaceTest {
    @Test
    fun theFirstFixAlwaysCounts() = assertTrue(improves(null, 100f, hadBest = false))

    @Test
    fun aClearlyMoreExactFixReplacesTheOldOne() {
        assertTrue(improves(100f, 40f, hadBest = true))
        assertTrue(improves(24f, 19f, hadBest = true)) // reaches the house level
        assertFalse(improves(100f, 90f, hadBest = true))
        assertFalse(improves(15f, 14f, hadBest = true))
    }

    @Test
    fun aFixWithoutAccuracyNeverReplacesOneWithIt() {
        assertFalse(improves(30f, null, hadBest = true))
        assertTrue(improves(null, 30f, hadBest = true))
    }
}
