package com.mori.memorymap.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptureNavigationTest {
    private fun routes(state: AppNavState) = state.stack.map { it.route }
    private val map = AppNavigator.navigate(AppNavigator.start(), AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
    private val camera = AppNavigator.navigate(map, AppRoute.MemoryMap, AppRoute.Capture)

    @Test
    fun theCameraTabOpensCaptureAndBackReturnsToTheMap() {
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Capture), routes(camera))
        assertNull(camera.unavailable)
        assertEquals(true, AppRoute.Capture.requiresSession)
        assertEquals(listOf(AppRoute.MemoryMap), routes(AppNavigator.back(camera, AppRoute.Capture)))
    }

    @Test
    fun aPreviewNeedsItsCaptureAndSavingReturnsToTheExistingMap() {
        assertEquals(camera, AppNavigator.navigate(camera, AppRoute.Capture, AppRoute.CapturePreview))
        val preview = AppNavigator.navigate(camera, AppRoute.Capture, AppRoute.CapturePreview, argument = "capture-1.jpg")
        assertEquals("capture-1.jpg", preview.top.argument)
        val create = AppNavigator.navigate(preview, AppRoute.CapturePreview, AppRoute.CreateMemory, argument = "capture-1.jpg")
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Capture, AppRoute.CapturePreview, AppRoute.CreateMemory),
            routes(create))
        // Saved: back to the Memory Map entry that was already there (its state, no duplicate).
        val saved = AppNavigator.navigate(create, AppRoute.CreateMemory, AppRoute.MemoryMap)
        assertEquals(listOf(AppRoute.MemoryMap), routes(saved))
        assertEquals(map.top, saved.top)
        // A double tap on "Lưu": the second request comes from a screen that is gone.
        assertEquals(saved, AppNavigator.navigate(saved, AppRoute.CapturePreview, AppRoute.MemoryMap))
    }

    @Test
    fun theCaptureFileSurvivesProcessDeathWithASession() {
        val preview = AppNavigator.navigate(camera, AppRoute.Capture, AppRoute.CapturePreview, argument = "capture-1.jpg")
        val restored = AppNavigator.decode(AppNavigator.encode(preview), sessionActive = true)
        assertEquals(preview.stack.map { it.route to it.argument }, restored.stack.map { it.route to it.argument })
        // Without its capture argument a preview entry is invalid: start over rather than show an empty preview.
        assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.decode(listOf("MemoryMap", "Capture", "CapturePreview"), sessionActive = true)))
    }

    @Test
    fun returningFromARestoredDraftKeepsItsCaptureAndRetakingUsesOnlyTheNewFile() {
        val preview = AppNavigator.navigate(camera, AppRoute.Capture, AppRoute.CapturePreview, argument = "first.jpg")
        val draft = AppNavigator.navigate(preview, AppRoute.CapturePreview, AppRoute.CreateMemory, argument = "first.jpg")
        val restored = AppNavigator.decode(AppNavigator.encode(draft), sessionActive = true)
        assertEquals("first.jpg", restored.top.argument)

        val backToPreview = AppNavigator.back(restored, AppRoute.CreateMemory)
        assertEquals(AppRoute.CapturePreview, backToPreview.top.route)
        assertEquals("first.jpg", backToPreview.top.argument)

        val backToCamera = AppNavigator.back(backToPreview, AppRoute.CapturePreview)
        val retake = AppNavigator.navigate(backToCamera, AppRoute.Capture, AppRoute.CapturePreview, argument = "second.jpg")
        val newDraft = AppNavigator.navigate(retake, AppRoute.CapturePreview, AppRoute.CreateMemory, argument = "second.jpg")
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Capture, AppRoute.CapturePreview, AppRoute.CreateMemory), routes(newDraft))
        assertEquals(listOf("second.jpg", "second.jpg"), newDraft.stack.mapNotNull { it.argument })
        assertEquals(restored.stack.first(), AppNavigator.navigate(newDraft, AppRoute.CreateMemory, AppRoute.MemoryMap).top)
    }

    @Test
    fun cameraAndPreviewDestinationsWithoutScreensAreReported() {
        val preview = AppNavigator.navigate(camera, AppRoute.Capture, AppRoute.CapturePreview, argument = "capture-1.jpg")
        // UI20 5: Audience is the one camera-side destination still without a screen (BLOCKED: shared photo storage).
        for ((from, to) in listOf(AppRoute.Capture to AppRoute.Audience)) {
            val next = AppNavigator.navigate(camera, from, to)
            assertEquals(routes(camera), routes(next))
            assertEquals(to, next.unavailable?.route)
        }
        // Owner request 2026-11-04: "Thêm vào ký ức" opens the memory picker with the same capture.
        val add = AppNavigator.navigate(preview, AppRoute.CapturePreview, AppRoute.AddToMemory, argument = "c.jpg")
        assertEquals(routes(preview) + AppRoute.AddToMemory, routes(add))
        assertEquals("c.jpg", add.top.argument)
    }
}
