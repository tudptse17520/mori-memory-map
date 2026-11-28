package com.mori.memorymap.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class CoreLabelRuleTest {
    @Test
    fun clearanceKeepsTheTextBlockCornerOnTheOutline() {
        val radius = 52f
        val inset = 12f
        val clearance = coreCornerClearance(radius, inset)
        // The block corner (clearance, inset) lies exactly on the corner arc centred at (radius, radius).
        assertEquals(radius, hypot(radius - clearance, radius - inset), 1e-3f)
    }

    @Test
    fun noClearanceWhenTheInsetAlreadyClearsTheCorner() {
        assertEquals(0f, coreCornerClearance(12f, 12f), 0f)
        assertEquals(0f, coreCornerClearance(8f, 14f), 0f)
    }

    @Test
    fun masterSizedControlsNeedLessThanTheirVerticalInset() {
        // At master size the hug rule must not change geometry: the corner clearance stays below the inset.
        assertTrue(coreCornerClearance(44f / 2f, 12f) < 12f) // chip 104×44, capsule
        assertTrue(coreCornerClearance(16f, 14f) < 14f) // button 353×52, radius 16
    }
}
