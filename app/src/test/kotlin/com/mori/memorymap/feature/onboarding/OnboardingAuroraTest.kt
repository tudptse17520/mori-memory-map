package com.mori.memorymap.feature.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner 2026-12-03: the first background drifts, slows and comes to rest. */
class OnboardingAuroraTest {
    @Test
    fun theDriftSlowsToAStopAndThenRests() {
        assertEquals(0f, auroraTime(0f), 0f)
        val early = auroraTime(2f) - auroraTime(1f)
        val late = auroraTime(13f) - auroraTime(12f)
        assertTrue(early > late * 4) // slows down
        assertEquals(auroraTime(AURORA_SECONDS), auroraTime(AURORA_SECONDS + 30f), 0f) // rests
    }
}
