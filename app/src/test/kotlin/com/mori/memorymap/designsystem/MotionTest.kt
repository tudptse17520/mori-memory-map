package com.mori.memorymap.designsystem

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI17 I: shared motion tokens, press feedback, route direction. */
class MotionTest {
    @Test
    fun pressingShrinksOnlyAnEnabledControl() {
        assertEquals(0.97f, pressScale(pressed = true, enabled = true), 0f)
        assertEquals(1f, pressScale(pressed = true, enabled = false), 0f)
        assertEquals(1f, pressScale(pressed = false, enabled = true), 0f)
    }

    @Test
    fun aDeeperScreenPushesBackPopsAndTabsFade() {
        assertEquals(RouteMotion.Push, routeMotion(3, 4, fromTab = true, toTab = false))
        assertEquals(RouteMotion.Pop, routeMotion(4, 3, fromTab = false, toTab = true))
        assertEquals(RouteMotion.Fade, routeMotion(3, 7, fromTab = true, toTab = true))
        assertEquals(RouteMotion.Fade, routeMotion(5, 5, fromTab = false, toTab = false))
    }

    @Test
    fun listStaggerIsBounded() {
        assertEquals(listOf(0, 30, 60, 180, 180), listOf(0, 1, 2, 6, 40).map(MoriMotion::staggerMillis))
        assertEquals(0, MoriMotion.staggerMillis(-3))
        assertTrue(MoriMotion.PAGE_MILLIS in 200..400)
    }

    @Test
    fun theSharedButtonsUseThePressFeedback() {
        val src = File(System.getProperty("user.dir")!!, "src/main/kotlin/com/mori/memorymap/designsystem")
        assertEquals(2, Regex("""\.moriPress\(""").findAll(File(src, "MoriCoreControls.kt").readText()).count())
        assertTrue(File(src, "MoriPrimaryAction.kt").readText().contains("interaction.collectIsPressedAsState()"))
        assertTrue(File(src, "MoriDestructiveButton.kt").readText().contains(".moriPress(interactionSource)"))
    }
}
