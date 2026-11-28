package com.mori.memorymap.designsystem

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI21: a Core button or chip that is shown takes the tap, also while its glass is still waiting for the first frame. */
class CoreActivationTest {
    @Test
    fun waitingGlassStillTakesTheTap() {
        // Before the fix these two returned false: a page's buttons ignored taps until the glass had drawn once.
        assertTrue(coreCanActivate(true, CoreAvailability.AwaitingLayout))
        assertTrue(coreCanActivate(true, CoreAvailability.AwaitingSource))
    }

    @Test
    fun failedGlassLeavesTheTapToTheUnavailableAction() {
        assertFalse(coreCanActivate(true, CoreAvailability.UnsupportedPlatform))
        assertFalse(coreCanActivate(true, CoreAvailability.MissingSource))
        assertFalse(coreCanActivate(true, CoreAvailability.StaleSource))
        assertFalse(coreCanActivate(true, CoreAvailability.InvalidGeometry("test")))
    }

    @Test
    fun disabledNeverActs() {
        assertFalse(coreCanActivate(false, CoreAvailability.AwaitingLayout))
        assertFalse(coreCanActivate(false, CoreAvailability.MissingSource))
    }
}
