package com.mori.memorymap.designsystem

import androidx.compose.ui.geometry.Size
import com.mori.memorymap.feature.settings.HolidayTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI20 4b: the holiday shower falls once, stays on screen while it falls, and ends without a cut. */
class HolidayShowerTest {
    private val screen = Size(1080f, 2400f)

    @Test
    fun everyHolidayHasAKindAndNoHolidayHasNone() {
        assertNull(holidayParticleKind(HolidayTheme.None))
        assertEquals(HolidayParticleKind.Snow, holidayParticleKind(HolidayTheme.Christmas))
        assertEquals(HolidayParticleKind.Petal, holidayParticleKind(HolidayTheme.Tet))
        assertEquals(HolidayParticleKind.Firework, holidayParticleKind(HolidayTheme.NationalDay))
        assertEquals(HolidayParticleKind.Heart, holidayParticleKind(HolidayTheme.Valentine))
        assertEquals(HolidayParticleKind.Lantern, holidayParticleKind(HolidayTheme.MidAutumn))
        assertTrue(HolidayParticleKind.Heart.rises() && !HolidayParticleKind.Snow.rises())
        assertTrue(HolidayTheme.entries.filter { it != HolidayTheme.None }.all { holidayParticleKind(it) != null })
    }

    @Test
    fun particlesAreTheSameForASeedAndLandBeforeTheEnd() {
        assertEquals(holidayParticles(18, 7), holidayParticles(18, 7))
        for (p in holidayParticles(200, 3)) {
            assertTrue(p.start in 0f..0.35f)
            assertTrue("lands by the end: ${p.start + p.fall}", p.start + p.fall <= 1.0001f)
            assertTrue(p.sizeDp in 8f..16f)
            if (p.start > 0.01f) assertNull(holidayParticlePosition(p, p.start - 0.01f, screen))
            // While it falls it stays within a sway of its lane and inside the screen's height band.
            val mid = holidayParticlePosition(p, p.start + p.fall / 2, screen)
            assertNotNull(mid)
            assertTrue(mid!!.y in -0.05f * screen.height..1.05f * screen.height)
            assertTrue(kotlin.math.abs(mid.x / screen.width - p.x) <= p.sway + 1e-4f)
        }
    }

    @Test
    fun risingParticlesGoUpAndTheLogoRingStaysRound() {
        val p = holidayParticles(1, 1).single()
        val early = holidayParticlePosition(p, p.start + p.fall * 0.2f, screen, rising = true)!!
        val late = holidayParticlePosition(p, p.start + p.fall * 0.8f, screen, rising = true)!!
        assertTrue(late.y < early.y)
        for (i in 0 until 7) for (phase in listOf(0f, 0.3f, 0.77f)) {
            val at = logoOrbit(i, 7, phase)
            val r = kotlin.math.hypot(at.x, at.y)
            assertTrue("ring radius $r", r in 0.75f..1.1f)
        }
    }

    @Test
    fun theShowerFadesInAndOutWithoutACut() {
        assertEquals(0f, holidayShowerAlpha(0f))
        assertEquals(1f, holidayShowerAlpha(0.5f))
        assertEquals(0f, holidayShowerAlpha(1f))
        assertTrue(holidayShowerAlpha(0.9f) in 0.4f..0.6f)
    }
}
