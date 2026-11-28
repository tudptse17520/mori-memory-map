package com.mori.memorymap.feature.map

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class MapArtTest {
    @Test
    fun `a blend starts at one paint and ends at the other`() {
        val a = MapArt.Paper.paint(dark = false)
        val b = MapArt.Neon.paint(dark = false)
        assertEquals(a, lerpArtPaint(a, b, 0f))
        val end = lerpArtPaint(a, b, 1f)
        assertEquals(b.brightnessMin, end.brightnessMin, 1e-5f)
        assertEquals(b.contrast, end.contrast, 1e-5f)
        assertEquals(b.background, end.background)
    }

    @Test
    fun `the hue turns the short way round`() {
        val from = MapArt.Classic.paint(false).copy(hueRotate = 350f)
        val to = from.copy(hueRotate = 10f)
        assertEquals(360f, lerpArtPaint(from, to, 0.5f).hueRotate, 1e-4f)
    }

    @Test
    fun `classic follows the palette, the others do not`() {
        assertEquals(0f, MapArt.Classic.paint(false).hueRotate)
        assertEquals(180f, MapArt.Classic.paint(true).hueRotate)
        assertEquals(MapArt.Ink.paint(false), MapArt.Ink.paint(true))
    }

    @Test
    fun `a stored name maps back, anything else is the original`() {
        assertEquals(MapArt.Watercolor, MapArt.of("Watercolor"))
        assertEquals(MapArt.Classic, MapArt.of("Gold"))
        assertEquals(MapArt.Classic, MapArt.of(null))
    }

    @Test
    fun `the background reads as MapLibre's hex`() {
        assertEquals("#0B0820", MapArt.Neon.paint(false).backgroundHex())
        assertEquals("#F7F1E6", MapArt.Classic.paint(false).copy(background = Color(0xFFF7F1E6)).backgroundHex())
    }
}
