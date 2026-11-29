package com.mori.memorymap.feature.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoriBrandMotionTest {
    @Test
    fun archesSeparateBeforeTheLogoSettles() {
        val split = launchLogoPose(370f)
        assertTrue(split.left.dx < -.5f && split.right.dx > .5f)
        val settled = launchLogoPose(1_140f)
        assertEquals(0f, settled.left.dx, 0.001f)
        assertEquals(0f, settled.right.dx, 0.001f)
        assertEquals(1f, settled.art, .001f)
    }

    @Test
    fun animatedCharactersClearBeforeTheFirstIllustrationSettles() {
        val chase = filmCharacterPose(900f)
        assertTrue(chase.left.dx < 0f && chase.right.dx > 0f && chase.heart.dy < 0f)
        assertEquals(0f, filmCharacterPose(1_780f).left.alpha, 0.001f)
    }
}
