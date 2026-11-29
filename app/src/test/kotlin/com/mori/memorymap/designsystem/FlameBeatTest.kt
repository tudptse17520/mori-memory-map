package com.mori.memorymap.designsystem

import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI21: a flame keeps the shared 30 fps beat only while its screen is started and something actually flickers. */
class FlameBeatTest {
    @Test
    fun beatsOnAStartedOrResumedScreen() {
        assertTrue(flameBeats(FlameMode.Lit, moving = true, flicker = true, lifecycle = Lifecycle.State.STARTED))
        assertTrue(flameBeats(FlameMode.Blazing, moving = true, flicker = true, lifecycle = Lifecycle.State.RESUMED))
        assertTrue(flameBeats(FlameMode.Low, moving = true, flicker = true, lifecycle = Lifecycle.State.RESUMED))
    }

    @Test
    fun hiddenKeptTabOrBackgroundAppDoesNotBeat() {
        // A kept tab behind another and an app in the background are CREATED: before UI21 the hidden Map tab's badge
        // flame redrew the whole window 30 times a second on every other tab.
        assertFalse(flameBeats(FlameMode.Lit, moving = true, flicker = true, lifecycle = Lifecycle.State.CREATED))
        assertFalse(flameBeats(FlameMode.Lit, moving = true, flicker = true, lifecycle = Lifecycle.State.INITIALIZED))
        assertFalse(flameBeats(FlameMode.Lit, moving = true, flicker = true, lifecycle = Lifecycle.State.DESTROYED))
    }

    @Test
    fun stillFlamesNeverBeat() {
        assertFalse(flameBeats(FlameMode.Out, moving = true, flicker = true, lifecycle = Lifecycle.State.RESUMED))
        assertFalse(flameBeats(FlameMode.Lit, moving = false, flicker = true, lifecycle = Lifecycle.State.RESUMED))
        assertFalse(flameBeats(FlameMode.Lit, moving = true, flicker = false, lifecycle = Lifecycle.State.RESUMED))
    }
}
