package com.mori.memorymap.feature.capture

import androidx.compose.ui.unit.dp
import com.mori.memorymap.designsystem.concentricRadius
import com.mori.memorymap.feature.memory.Memory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI17 G: the owner-requested camera's geometry and control rules (pure, no CameraX). */
class CameraControlsTest {
    @Test
    fun aClamshellCoverGetsTheCompactCaptureLayout() {
        assertTrue(isCompactFoldCover(true, 374f, 360f))
        assertFalse(isCompactFoldCover(false, 374f, 360f))
        assertFalse(isCompactFoldCover(true, 360f, 880f))
        assertFalse(isCompactFoldCover(true, 645f, 780f))
        val compact = previewStage(374.dp, 360.dp, 12.dp, 33.dp, cover = true)
        val normal = previewStage(374.dp, 360.dp, 12.dp, 110.dp)
        assertTrue(compact.height > normal.height)
        assertTrue(compact.bottom + CoverGap.value + CoverShutterSize.value + CoverGap.value + 33f <= 360f)
    }
    @Test
    fun photoboothMaintainsSeparateAccessoriesWhenAFaceLeavesOrTheDetectionOrderChanges() {
        val tracker = BoothFaceTracker()
        val left = BoothFace(.21f, .38f, .10f, 0f)
        val right = BoothFace(.78f, .43f, .09f, 0f)
        val original = tracker.track(listOf(left, right))
        val switched = tracker.track(listOf(right.copy(x = .75f), left.copy(x = .24f)))
        assertEquals(listOf(original[1].id, original[0].id), switched.map(TrackedBoothFace::id))
        assertEquals(original[1].id, tracker.track(listOf(right)).single().id)
        val group = List(10) { index -> BoothFace((index + .5f) / 10f, .55f, .05f, 0f) }
        assertEquals(10, tracker.track(group).map(TrackedBoothFace::id).distinct().size)
    }

    @Test
    fun thePreviewCardIsThreeByFourUnderTheTopBarAndNarrowsOnAShortScreen() {
        val tall = previewCard(412.dp, 1006.dp, 32.dp, 120.dp)
        assertEquals(12f, tall.left, 0.01f)
        assertEquals(400f, tall.right, 0.01f)
        assertEquals(32f + 8f + 48f + 12f, tall.top, 0.01f)
        assertEquals(4f / 3f, tall.height / tall.width, 0.001f)
        val short = previewCard(360.dp, 640.dp, 24.dp, 120.dp)
        val controls = 16f + 84f + 16f + 40f + 8f + 120f
        assertTrue("never under the controls", short.bottom <= 640f - controls + 0.01f)
        // UI20 5: a short screen keeps the photo's 3:4 and narrows the card (centred) instead of flattening it.
        assertEquals(4f / 3f, short.height / short.width, 0.001f)
        assertTrue(short.width < 360f - 24f)
        assertEquals(180f, (short.left + short.right) / 2, 0.01f)
    }

    @Test
    fun theFlashButtonIsConcentricWithThePreviewCorner() {
        assertEquals(PreviewRadius - PreviewInset, PreviewButton / 2)
        assertEquals(concentricRadius(PreviewRadius, PreviewInset) * 2, PreviewButton)
        assertEquals(44.dp, PreviewButton) // the camera's touch-size circle
    }

    @Test
    fun levelsFollowTheCamerasRealRange() {
        assertEquals(listOf(0.5f, 1f, 2f, 3f, 5f, 10f), zoomLevelsFor(0.5f, 10f))
        assertEquals(listOf(1f, 2f, 3f, 5f, 8f), zoomLevelsFor(1f, 8f)) // single lens: no 0.5×
        assertEquals(listOf(1f, 2f, 2.5f), zoomLevelsFor(1f, 2.5f))
        assertEquals(listOf(0.7f, 1f, 1.8f), zoomLevelsFor(0.7f, 1.8f))
        assertEquals(listOf(1f, 2f), zoomButtons(zoomLevelsFor(1f, 8f), 3))
        assertEquals(listOf(.5f, 1f, 2f), zoomButtons(zoomLevelsFor(.5f, 10f), 3))
        assertEquals(listOf(.6f, 1f, 2f), zoomButtons(zoomLevelsFor(.6f, 2f), 3))
        assertEquals(listOf(1f), zoomButtons(zoomLevelsFor(1f, 1.8f), 3))
        assertEquals(listOf(1f), zoomButtons(zoomLevelsFor(.6f, 8f), 1))
        assertEquals(emptyList<Float>(), zoomLevelsFor(1f, 1f)) // fixed front camera: no selector
    }

    @Test
    fun dragZoomIsLogarithmicAndClampedAndTicksAtLevels() {
        assertEquals(1f, dragZoom(1f, 0f, 300f, 0.5f, 8f), 0.0001f)
        assertEquals(8f, dragZoom(1f, 1_000f, 300f, 0.5f, 8f), 0.0001f) // past the end: the camera's max
        assertEquals(0.5f, dragZoom(1f, -1_000f, 300f, 0.5f, 8f), 0.0001f)
        val half = dragZoom(1f, 150f, 300f, 0.5f, 8f) // half the span = sqrt(16) = ×4
        assertEquals(4f, half, 0.001f)
        val levels = listOf(0.5f, 1f, 2f, 3f)
        assertEquals(2f, crossedLevel(1.8f, 2.1f, levels))
        assertNull(crossedLevel(1.1f, 1.4f, levels))
        assertNull(crossedLevel(2f, 2.3f, levels)) // leaving a level is not a new tick
        assertEquals(1f, selectedLevel(1.02f, levels))
        assertNull(selectedLevel(1.5f, levels))
    }

    @Test
    fun theThrottleSendsAtMostOncePerFrameAndAlwaysTheLastValue() {
        val throttle = ZoomThrottle(intervalMillis = 33, minStep = 0.01f)
        assertTrue(throttle.offer(0, 1.0f))
        assertEquals(false, throttle.offer(10, 1.2f)) // too soon
        assertEquals(false, throttle.offer(40, 1.005f)) // too small
        assertTrue(throttle.offer(80, 1.5f))
        assertEquals(false, throttle.offer(90, 1.7f))
        assertEquals(1.7f, throttle.flush()!!, 0.0001f)
        assertNull(throttle.flush()) // already sent
    }

    @Test
    fun flashCyclesAndTheHistoryBadgeCountsTheLastSevenDays() {
        assertEquals(CameraFlash.Auto, CameraFlash.Off.next())
        assertEquals(CameraFlash.On, CameraFlash.Auto.next())
        assertEquals(CameraFlash.Off, CameraFlash.On.next())
        val now = 1_800_000_000_000L
        val day = 86_400_000L
        val list = listOf(Memory("a", now - day, "a.jpg"), Memory("b", now - 6 * day, "b.jpg"),
            Memory("c", now - 9 * day, "c.jpg"))
        assertEquals(2, recentMemoryCount(list, now))
        assertEquals(0, recentMemoryCount(null, now))
        assertNull(historyBadge(0))
        assertEquals("7", historyBadge(7))
        assertEquals("99+", historyBadge(140))
    }
}
