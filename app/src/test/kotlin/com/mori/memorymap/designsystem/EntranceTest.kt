package com.mori.memorymap.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner request 2026-11-11: every screen's elements arrive in order and end exactly at rest. */
class EntranceTest {
    @Test
    fun elementsStartInOrderButNeverTooLate() {
        assertTrue(entranceDelayMillis(0) < entranceDelayMillis(1))
        assertEquals("a long screen is not slow", entranceDelayMillis(MoriEntrance.MAX_STEPS), entranceDelayMillis(40))
        assertTrue(MoriEntrance.END_MILLIS <= 1_200)
    }

    @Test
    fun everyStyleStartsHiddenAndEndsAtRest() {
        for (style in EntranceStyle.entries) {
            val first = entrancePose(style, 0f, 0)
            assertEquals(0f, first.alpha, 0f)
            assertEquals(EntrancePose.Rest, entrancePose(style, MoriEntrance.END_MILLIS.toFloat(), MoriEntrance.MAX_STEPS))
        }
    }

    @Test
    fun aPopSpringsPastFullSize() {
        val peak = (0..MoriEntrance.MILLIS step 10).maxOf { entrancePose(EntranceStyle.Pop, (entranceDelayMillis(0) + it).toFloat(), 0).scale }
        assertTrue(peak > 1f && peak < 1.2f)
    }

    @Test
    fun aDropFallsFromAbove() {
        val mid = entrancePose(EntranceStyle.Drop, entranceDelayMillis(0) + 100f, 0)
        assertTrue(mid.dyDp < 0f && mid.rotation != 0f)
    }

    @Test
    fun theGlintSweepsThenRests() {
        assertEquals(-10f, glintCentre(0f, 100f, 10f)!!, 1e-4f)
        assertEquals(110f, glintCentre(0.32f, 100f, 10f)!!, 1e-3f)
        assertNull(glintCentre(0.6f, 100f, 10f))
    }
}
