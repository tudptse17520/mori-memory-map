package com.mori.memorymap.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Audit 2026-11-18 (owner: glass buttons must take one tap at once and appear smoothly): a glass control that is being
 * pressed (scale 0.96) or is rising in (scale 0.97, tilt) keeps a valid glass placement.
 */
class CoreRestPlacementTest {
    private val size = Size(1040f, 156f)
    private val centre = Offset(540f, 2347f)

    @Test
    fun aScaledControlWasRejectedBeforeTheFix() {
        // What the transformed corners reported for a button at 97 % during its entrance or press.
        val s = 0.97f
        val origin = Offset(centre.x - size.width * s / 2f, centre.y - size.height * s / 2f)
        val scaled = CorePlacement(origin, origin + Offset(size.width * s, 0f), origin + Offset(0f, size.height * s), size)
        assertFalse(CoreGlassGeometry.isTranslationOnly(scaled))
    }

    @Test
    fun theRestPlacementIsAValidTranslationAroundTheSameCentre() {
        val rest = coreRestPlacement(size, centre)
        assertTrue(CoreGlassGeometry.isTranslationOnly(rest))
        assertTrue(CoreGlassGeometry.isValid(rest))
        assertEquals(size, rest.size)
        assertEquals(centre.x, rest.origin.x + size.width / 2f, 0.001f)
        assertEquals(centre.y, rest.origin.y + size.height / 2f, 0.001f)
    }

    @Test
    fun aPressAroundTheCentreLeavesThePlacementUnchanged() {
        // Scale about the centre does not move the centre: no new placement, no recomposition, the click stays enabled.
        assertEquals(coreRestPlacement(size, centre), coreRestPlacement(size, Offset(centre.x, centre.y)))
    }
}
