package com.mori.memorymap.feature.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI17 H, remade 2026-11-11: the splash entrance fits inside the splash, runs in order and ends at rest. */
class SplashIntroTest {
    @Test
    fun everyMovementEndsBeforeTheSplashTimerAndWithinTheBudget() {
        assertTrue(SplashIntro.endMillis <= OnboardingController.SPLASH_MILLIS)
        assertTrue(SplashIntro.endMillis <= 1_800)
    }

    @Test
    fun memoriesThenLogoThenRipplesThenNameThenTagline() {
        assertTrue(SplashIntro.LOGO_AT < SplashIntro.RIPPLE_AT)
        assertTrue(SplashIntro.LOGO_AT < SplashIntro.NAME_AT)
        assertTrue(SplashIntro.NAME_AT < SplashIntro.TAGLINE_AT)
        assertTrue(SplashIntro.TAGLINE_AT < SplashIntro.SHIMMER_AT)
        assertTrue(SplashIntro.SWEEP_AT > SplashIntro.LOGO_AT)
    }

    @Test
    fun theFirstFrameIsEmptyAndTheLastIsAtRest() {
        val first = splashFrame(0f)
        assertEquals(0f, first.logoAlpha, 0f)
        assertTrue(first.logoScale < 1f && first.logoDrop > 0f && first.logoTilt > 0f && first.taglineRise > 0f)
        assertTrue(first.dots.all { it.alpha == 0f })
        val end = SplashFrame.Final
        assertEquals(1f, end.logoAlpha, 0f)
        assertEquals(1f, end.logoScale, 1e-4f)
        assertEquals(0f, end.logoDrop, 1e-4f)
        assertEquals(0f, end.logoTilt, 1e-4f)
        assertEquals(1f, end.taglineAlpha, 1e-4f)
        assertTrue("the memories have gathered into the logo", end.dots.all { it.alpha == 0f })
        assertTrue(end.ripples.all { it == 1f })
        for (i in 0 until SplashIntro.NAME_LETTERS) assertEquals(1f to 0f, letterPose(SplashIntro.endMillis.toFloat(), i).let { (a, r) -> a to (if (kotlin.math.abs(r) < 1e-4f) 0f else r) })
    }

    @Test
    fun theLogoLandsWithAGentleOvershoot() {
        val peak = (0..SplashIntro.LOGO_MILLIS step 10).maxOf { splashFrame((SplashIntro.LOGO_AT + it).toFloat()).logoScale }
        assertTrue("a spring past full size", peak > 1f && peak < 1.12f)
    }

    @Test
    fun memoriesAppearMidwayBeforeTheyGather() {
        val mid = splashFrame(500f)
        assertTrue(mid.dots.count { it.alpha > 0.5f } >= 5)
        // Since 2026-11-17 the ripples wait for the logo to put itself together: they spread as its heart lands.
        assertEquals(0f, mid.ripples.first(), 0f)
        assertTrue(splashFrame(1_100f).ripples.first() > 0f)
    }
}
