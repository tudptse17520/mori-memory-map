package com.mori.memorymap.navigation

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner request 2026-11-04: Back on the last screen, and the app locked to the sign-in screens after sign-out. */
class RootBackTest {
    @Test
    fun theMapHintsFirstThenAsksWithinTwoSeconds() {
        assertEquals(RootBackAction.Hint, rootBackAction(AppRoute.MemoryMap, 1, null, 10_000))
        assertEquals(RootBackAction.AskExit, rootBackAction(AppRoute.MemoryMap, 1, 10_000, 11_500))
        assertEquals(RootBackAction.Hint, rootBackAction(AppRoute.MemoryMap, 1, 10_000, 13_000)) // too late: hint again
    }

    @Test
    fun loginAsksAtOnceAndDeeperScreensJustGoBack() {
        assertEquals(RootBackAction.AskExit, rootBackAction(AppRoute.Login, 1, null, 0))
        assertEquals(RootBackAction.None, rootBackAction(AppRoute.MemoryMap, 2, null, 0))
        assertEquals(RootBackAction.None, rootBackAction(AppRoute.Onboarding, 1, null, 0))
    }

    @Test
    fun theSignOutLockSurvivesARestartAndOnlyTheSignInScreensStayOpen() {
        val file = Files.createTempDirectory("lock").resolve("signed-out-lock").toFile()
        val lock = SignOutLock(file)
        assertFalse(lock.locked)
        lock.lock()
        assertTrue(SignOutLock(file).locked) // a new process reads the same flag
        lock.unlock()
        assertFalse(SignOutLock(file).locked)
        assertTrue(AppRoute.Login in SIGNED_OUT_ROUTES && AppRoute.Register in SIGNED_OUT_ROUTES)
        assertFalse(AppRoute.MemoryMap in SIGNED_OUT_ROUTES || AppRoute.Capture in SIGNED_OUT_ROUTES)
    }
}
