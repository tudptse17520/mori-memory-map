package com.mori.memorymap.designsystem

import com.mori.memorymap.feature.onboarding.OnboardingController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogoAssemblyTest {
    @Test
    fun `before the start nothing shows, at the end every piece is home and the artwork shows`() {
        val start = logoPose(0f)
        assertEquals(0f, start.left.alpha, 0f)
        assertEquals(0f, start.right.alpha, 0f)
        assertEquals(0f, start.heart.alpha, 0f)
        assertEquals(0f, start.art, 0f)
        val end = logoPose(LogoAssembly.endMillis.toFloat())
        for (p in listOf(end.tile, end.left, end.right, end.heart)) {
            assertEquals(0f, p.dx, 1e-4f)
            assertEquals(0f, p.dy, 1e-4f)
            assertEquals(0f, p.turn, 1e-3f)
            assertEquals(1f, p.scale, 1e-3f)
            assertEquals(1f, p.alpha, 1e-4f)
        }
        assertEquals(1f, end.art, 1e-4f)
    }

    @Test
    fun `the pieces come in order - tile, left arch, right arch, heart - and all within the splash`() {
        val early = logoPose(LogoAssembly.LEFT_AT + 100f)
        assertTrue(early.left.alpha > 0f)
        assertEquals(0f, early.right.alpha, 0f)
        assertEquals(0f, early.heart.alpha, 0f)
        val mid = logoPose(LogoAssembly.HEART_AT + 100f)
        assertTrue(mid.heart.alpha > 0f && mid.heart.dy < 0f)
        assertTrue(LogoAssembly.endMillis <= OnboardingController.SPLASH_MILLIS)
    }
}
