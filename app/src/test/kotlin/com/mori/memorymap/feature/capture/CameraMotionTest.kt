package com.mori.memorymap.feature.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraMotionTest {
    @Test
    fun `the timer cycles off, three, ten`() {
        assertEquals(SelfTimer.Three, SelfTimer.Off.next())
        assertEquals(SelfTimer.Ten, SelfTimer.Three.next())
        assertEquals(SelfTimer.Off, SelfTimer.Ten.next())
        assertEquals(10, SelfTimer.Ten.seconds)
    }

    @Test
    fun `a pinch multiplies the ratio and stays in range`() {
        assertEquals(2f, pinchZoom(1f, 2f, 0.5f, 10f), 1e-4f)
        assertEquals(0.5f, pinchZoom(1f, 0.1f, 0.5f, 10f), 1e-4f)
        assertEquals(10f, pinchZoom(4f, 5f, 0.5f, 10f), 1e-4f)
        assertEquals(1f, pinchZoom(1f, Float.NaN, 0.5f, 10f), 1e-4f)
        assertEquals(1f, pinchZoom(1f, 0f, 0.5f, 10f), 1e-4f)
    }

    @Test
    fun `dragging up brightens, down darkens, within the range`() {
        val range = -12..12
        assertEquals(12, dragExposure(0, -220f, 220f, range))
        assertEquals(-6, dragExposure(0, 55f, 220f, range))
        assertEquals(12, dragExposure(6, -1000f, 220f, range))
        assertEquals(0, dragExposure(3, 0f, 220f, IntRange.EMPTY))
        assertEquals(3, dragExposure(3, -100f, 0f, range))
    }

    @Test
    fun `the sun sits by its share of each side`() {
        assertEquals(0f, exposureFraction(0, -12..12), 0f)
        assertEquals(1f, exposureFraction(12, -12..12), 1e-4f)
        assertEquals(-0.5f, exposureFraction(-6, -12..12), 1e-4f)
        assertEquals(0.5f, exposureFraction(3, -2..6), 1e-4f)
        assertEquals(0f, exposureFraction(3, IntRange.EMPTY), 0f)
    }

    @Test
    fun `a double tap is close in time and place`() {
        assertTrue(isDoubleTap(1_000, 100f, 100f, 1_250, 120f, 110f, 300, 56f))
        assertFalse(isDoubleTap(1_000, 100f, 100f, 1_400, 100f, 100f, 300, 56f))
        assertFalse(isDoubleTap(1_000, 100f, 100f, 1_100, 300f, 100f, 300, 56f))
        assertFalse(isDoubleTap(0, 100f, 100f, 100, 100f, 100f, 300, 56f))
    }

    @Test
    fun `the bubble shows one decimal`() {
        assertEquals("2.4×", zoomBubbleLabel(2.41f))
        assertEquals("1.0×", zoomBubbleLabel(1f))
    }

    @Test
    fun `the grid comes in, holds and leaves`() {
        assertEquals(0f, gridAlpha(0f), 0f)
        assertEquals(1f, gridAlpha(0.3f), 0f)
        assertTrue(gridAlpha(0.8f) in 0.1f..0.9f)
        assertEquals(0f, gridAlpha(1f), 0f)
    }

    @Test
    fun `the wheel doubles per span, left zooms in, within range`() {
        assertEquals(2f, wheelZoom(1f, -110f, 110f, 0.5f, 10f), 1e-4f)
        assertEquals(0.5f, wheelZoom(1f, 110f, 110f, 0.5f, 10f), 1e-4f)
        assertEquals(10f, wheelZoom(4f, -1000f, 110f, 0.5f, 10f), 1e-4f)
        assertEquals(1f, wheelZoom(1f, 50f, 0f, 0.5f, 10f), 1e-4f)
    }

    @Test
    fun `wheel ticks are tenths of a doubling and steps count them`() {
        val ticks = wheelTicks(0.5f, 2f)
        assertEquals(21, ticks.size)
        assertEquals(0.5f, ticks.first(), 1e-4f)
        assertEquals(2f, ticks.last(), 1e-4f)
        assertEquals(0, wheelStep(1f))
        assertEquals(10, wheelStep(2f))
        assertEquals(-10, wheelStep(0.5f))
        assertTrue(wheelTicks(2f, 1f).isEmpty())
    }

    @Test
    fun `marks add five and ten when reachable, and the magnet settles near them only`() {
        assertEquals(listOf(0.5f, 1f, 2f, 3f, 5f, 10f), wheelMarks(listOf(0.5f, 1f, 2f, 3f), 10f))
        assertEquals(listOf(1f, 2f), wheelMarks(listOf(1f, 2f), 4f))
        assertEquals(2f, magnetLevel(2.08f, listOf(1f, 2f, 3f)))
        assertEquals(null, magnetLevel(2.4f, listOf(1f, 2f, 3f)))
        assertEquals(null, magnetLevel(1f, emptyList()))
    }

}
