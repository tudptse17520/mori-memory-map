package com.mori.memorymap.feature.settings

import android.app.UiModeManager
import com.mori.memorymap.designsystem.CoreColors
import com.mori.memorymap.designsystem.CoreDarkColors
import com.mori.memorymap.designsystem.CoreLightColors
import com.mori.memorymap.designsystem.CorePlusLightColors
import com.mori.memorymap.designsystem.CorePaints
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriPalette
import com.mori.memorymap.feature.map.mapRasterPaint
import java.io.File
import java.nio.file.Files
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import com.mori.memorymap.designsystem.MoriPreviewColors
import org.junit.Test

/** UI20 4a: the appearance choice, its storage and Screen, and the palette it switches. */
class AppearanceTest {
    @After
    fun reset() {
        MoriPalette.dark = false
    }

    @Test
    fun eachAppearanceResolvesAgainstTheSystemSetting() {
        assertFalse(Appearance.System.isDark(systemDark = false))
        assertTrue(Appearance.System.isDark(systemDark = true))
        assertFalse(Appearance.Light.isDark(systemDark = true))
        assertTrue(Appearance.Dark.isDark(systemDark = false))
        assertEquals(UiModeManager.MODE_NIGHT_AUTO, Appearance.System.nightMode())
        assertEquals(UiModeManager.MODE_NIGHT_NO, Appearance.Light.nightMode())
        assertEquals(UiModeManager.MODE_NIGHT_YES, Appearance.Dark.nightMode())
    }

    @Test
    fun unknownOrMissingSavedValuesAreTheDefault() {
        assertEquals(Appearance.System, appearanceOf(null))
        assertEquals(Appearance.System, appearanceOf(""))
        assertEquals(Appearance.System, appearanceOf("Sepia"))
        assertEquals(Appearance.Dark, appearanceOf("Dark\n"))
    }

    @Test
    fun theChoiceSurvivesARestart() = runBlocking {
        val file = File(Files.createTempDirectory("appearance").toFile(), AppearanceStore.FILE_NAME)
        assertEquals(Appearance.System, AppearanceStore(file).appearance.value)
        AppearanceStore(file).set(Appearance.Dark)
        assertEquals(Appearance.Dark, AppearanceStore(file).appearance.value)
    }

    @Test
    fun pickingAppliesAndPersistsImmediately() {
        val store = AppearanceStore(File(Files.createTempDirectory("appearance").toFile(), AppearanceStore.FILE_NAME), Dispatchers.Unconfined)
        val vm = AppearanceViewModel(store, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        vm.pick(Appearance.Dark)
        assertEquals(Appearance.Dark, store.appearance.value)
        assertEquals(Appearance.Dark, vm.state.value.saved)
    }

    @Test
    fun aFailedWriteKeepsTheOldFileAndChoiceAndDoesNotFinishTheScreen() {
        val file = File(Files.createTempDirectory("appearance-failure").toFile(), AppearanceStore.FILE_NAME)
        file.writeText("Light")
        var fail = true
        val store = AppearanceStore(file, Dispatchers.Unconfined, replace = { part, target ->
            if (fail) throw IOException("test write failure")
            Files.move(part.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        })
        val vm = AppearanceViewModel(store, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        vm.pick(Appearance.Dark)
        assertEquals(Appearance.Light, store.appearance.value)
        assertEquals("Light", file.readText())
        assertTrue(vm.state.value.saveFailed)
        assertEquals(Appearance.Light, vm.state.value.saved)
        assertFalse(File(file.parentFile, file.name + ".part").exists())
        fail = false
        vm.pick(Appearance.Dark)
        assertFalse(vm.state.value.saveFailed)
        assertEquals(Appearance.Dark, AppearanceStore(file).appearance.value)
    }

    @Test
    fun repeatedSaveAndSelectionWhileSavingCannotRaceTheSingleDiskWrite() {
        val queued = ArrayDeque<Runnable>()
        val disk = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) { queued.addLast(block) }
        }
        val file = File(Files.createTempDirectory("appearance-queued").toFile(), AppearanceStore.FILE_NAME)
        val store = AppearanceStore(file, disk)
        val vm = AppearanceViewModel(store, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        vm.pick(Appearance.Dark); vm.pick(Appearance.Dark); vm.pick(Appearance.Light)
        assertEquals(1, queued.size)
        assertTrue(vm.state.value.saving)
        assertEquals(Appearance.System, store.appearance.value)
        assertFalse(file.exists())
        queued.removeFirst().run()
        assertFalse(vm.state.value.saving)
        assertEquals(Appearance.Dark, AppearanceStore(file).appearance.value)
    }

    @Test
    fun inkOnTheBrandGradientKeepsAaOnEveryStopInEveryPalette() {
        // Sapphire (2026-11-13): white ink; Mori+ gold: dark ink.
        for (plus in listOf(false, true)) for (dark in listOf(false, true)) {
            MoriPalette.dark = dark
            MoriPalette.plus = plus
            for (colour in listOf(MoriColorPrimitives.gold, MoriColorPrimitives.orange, MoriColorPrimitives.coral, MoriColorPrimitives.pink)) {
                assertTrue("plus=$plus dark=$dark", contrast(MoriPreviewColors.saveContent, colour) >= 4.5)
            }
        }
        MoriPalette.plus = false
        MoriPalette.dark = false
    }

    @Test
    fun tokensFollowThePaletteAndGlassObjectsStayTheSame() {
        MoriPalette.dark = false
        val lightText = MoriColorPrimitives.globalText
        val lightPaint = CorePaints.soft
        assertSame(CoreLightColors, CoreColors)
        MoriPalette.dark = true
        assertTrue(MoriColorPrimitives.globalText != lightText)
        assertSame(CoreDarkColors, CoreColors)
        assertNotSame(lightPaint, CorePaints.soft)
        // Built once per palette: the same object each read, so remembered brushes keyed on it are not rebuilt.
        assertSame(CorePaints.soft, CorePaints.soft)
        // The brand gradient is the same in light and dark; Mori+ has its own (gold).
        assertEquals(CoreLightColors.gradientStart, CoreDarkColors.gradientStart)
        assertTrue(CorePlusLightColors.gradientStart != CoreLightColors.gradientStart)
        MoriPalette.dark = false
        assertEquals(androidx.compose.ui.graphics.Color.White, MoriColorPrimitives.white)
    }

    @Test
    fun textKeepsAaContrastInBothPalettes() {
        val failures = mutableListOf<String>()
        // Mori+ (2026-11-13) has its own accents and base: those pairs ≥ 4.5:1; the Figma tokens it keeps keep their floor.
        for (plus in listOf(false, true)) for (dark in listOf(false, true)) {
            MoriPalette.dark = dark
            MoriPalette.plus = plus
            val p = MoriColorPrimitives
            val pairs = mapOf(
                "text/background" to (p.globalText to p.background),
                "secondary/background" to (p.globalSecondaryText to p.background),
                "text/surface" to (p.globalText to p.surface),
                "secondary/surface" to (p.globalSecondaryText to p.surface),
                "camera text/cream" to (p.cameraText to p.cream),
                "camera secondary/cream" to (p.cameraSecondaryText to p.cream),
                "white/warm fill" to (p.white to p.warmFill),
                "text/glass" to (p.globalText to CoreColors.softSurface),
                "warm/background" to (p.warm to p.background),
                "white/error fill" to (p.white to p.errorFill),
            )
            for ((name, colours) in pairs) {
                val ratio = contrast(colours.first, colours.second)
                // Figma's own light tokens below AA are reported to the owner, not changed here (design freeze).
                val needed = when {
                    dark -> 4.5
                    plus && name in PLUS_OWN -> 4.5
                    else -> LIGHT_FIGMA_EXCEPTIONS[name] ?: 4.5
                }
                if (ratio < needed) failures += "${if (plus) "plus " else ""}${if (dark) "dark" else "light"} $name: ${"%.2f".format(ratio)}"
            }
        }
        MoriPalette.plus = false
        MoriPalette.dark = false
        assertTrue(failures.joinToString(), failures.isEmpty())
    }

    private companion object {
        /** Measured Figma pairs (ratio floor): every dark pair, and every other light pair, is ≥ 4.5:1. */
        // Sapphire (2026-11-13) lifted the warm pairs to AA; the camera grey and the error fill are unchanged Figma values.
        val LIGHT_FIGMA_EXCEPTIONS = mapOf("camera secondary/cream" to 4.1, "white/error fill" to 3.3)

        /** Pairs whose colours Mori+ sets itself (accent, its fill, the base): no Figma exception applies. */
        val PLUS_OWN = setOf("white/warm fill", "warm/background", "text/background", "secondary/background")
    }

    @Test
    fun theMapIsDarkenedOnlyInTheDarkPalette() {
        val light = mapRasterPaint(dark = false)
        assertEquals(0f, light.brightnessMin)
        assertEquals(1f, light.brightnessMax)
        assertEquals(0f, light.hueRotate)
        val dark = mapRasterPaint(dark = true)
        assertTrue("inverted", dark.brightnessMin > dark.brightnessMax)
        assertEquals(180f, dark.hueRotate)
    }

    private fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
        fun lum(c: androidx.compose.ui.graphics.Color): Double {
            fun ch(v: Float) = if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
            return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
        }
        val (hi, lo) = listOf(lum(a), lum(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }
}
