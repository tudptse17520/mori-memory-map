package com.mori.memorymap.designsystem

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mori+ "your look" (owner 2026-11-16): every palette stays readable in light and dark. */
class MoriLookTest {
    @Test
    fun everyPaletteKeepsTextReadableInBothPalettes() {
        for (p in MoriAccentPalettes) for (dark in listOf(false, true)) {
            val t = accentTones(p, dark)
            assertTrue("${p.id} dark=$dark accent ${contrast(t.warm, t.background)}", contrast(t.warm, t.background) >= 4.5f)
            assertTrue("${p.id} dark=$dark white on fill ${contrast(Color.White, t.fill)}", contrast(Color.White, t.fill) >= 4.5f)
            assertTrue("${p.id} dark=$dark deep", contrast(t.deep, t.background) >= 4.5f)
            assertTrue("${p.id} ramp has four stops", p.ramp.size == 4)
        }
    }

    @Test
    fun idsAreUniqueAndTheDefaultsMeanTheApprovedLook() {
        assertEquals(MoriAccentPalettes.size, MoriAccentPalettes.map { it.id }.toSet().size)
        assertEquals(MoriBackdrops.size, MoriBackdrops.map { it.id }.toSet().size)
        assertTrue(MoriAccentPalettes.size >= 30)
        assertNull(accentPalette("sapphire")) // Mori's own: no override
        assertNull(backdropStyle("calm"))
        assertNull(accentPalette("unknown"))
    }

    @Test
    fun contrastIsPushedWhenTooLow() {
        val pale = Color(0xFFFFE08A)
        val fixed = ensureContrast(pale, Color.White)
        assertTrue(contrast(fixed, Color.White) >= 4.5f)
        assertEquals(21f, contrast(Color.Black, Color.White), 0.01f)
    }
}
