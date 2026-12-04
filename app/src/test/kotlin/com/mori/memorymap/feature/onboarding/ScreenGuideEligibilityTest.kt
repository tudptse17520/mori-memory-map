package com.mori.memorymap.feature.onboarding

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenGuideEligibilityTest {
    @Test
    fun signingInAgainDoesNotStartUnseenGuidesButManualReplayStillWorks() {
        assertFalse(shouldOfferScreenGuide(automatic = false, replay = false, finished = false, replayOnly = false))
        assertTrue(shouldOfferScreenGuide(automatic = false, replay = true, finished = false, replayOnly = false))
    }

    @Test
    fun newAccountsGetUnseenGuidesAndCompletedStepsStayFinished() {
        assertTrue(shouldOfferScreenGuide(automatic = true, replay = false, finished = false, replayOnly = false))
        assertFalse(shouldOfferScreenGuide(automatic = true, replay = false, finished = true, replayOnly = false))
        assertFalse(shouldOfferScreenGuide(automatic = true, replay = false, finished = false, replayOnly = true))
        assertTrue(shouldOfferScreenGuide(automatic = false, replay = true, finished = false, replayOnly = true))
    }
}
