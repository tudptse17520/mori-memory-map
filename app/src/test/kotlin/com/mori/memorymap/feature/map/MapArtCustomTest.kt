package com.mori.memorymap.feature.map

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapArtCustomTest {
    @Test
    fun `a custom style survives being kept as text`() {
        val spec = CustomArtSpec(MapArtPaint(0.1f, 0.9f, 42f, -0.3f, 0.2f, Color(0xFF123456), 0.75f), ArtTexture.Watercolor)
        assertEquals(spec, decodeSpec(encodeSpec(spec)))
        assertNull(decodeSpec("garbled"))
        assertNull(decodeSpec("1,2,3,4,5,6,7,NotATexture"))
    }

    @Test
    fun `there are many different presets, each with a name`() {
        assertTrue(ArtPresets.size >= 20)
        assertEquals(ArtPresets.size, ArtPresets.map { it.spec }.toSet().size)
        assertEquals(ArtPresets.size, ArtPresets.map { it.name }.toSet().size)
    }
}
