package com.mori.memorymap.designsystem

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MoriMaterialContractTest {
    @Test
    fun resizedEndpointsMapBackToTheCanonicalFigmaHandles() {
        for (size in listOf(Size(353f, 48f), Size(320f, 104f), Size(48f, 353f), Size(1f, 1f))) {
            for (spec in listOf(MoriGradientTokens.primary, MoriGradientTokens.highlight)) {
                val coordinates = MoriBrushes.coordinates(spec.transform, size)
                val t = spec.transform
                for ((point, expectedX) in listOf(coordinates.start to 0f, coordinates.end to 1f)) {
                    assertTrue(point.x.isFinite() && point.y.isFinite())
                    assertTrue(point.x in 0f..size.width && point.y in 0f..size.height)
                    val x = point.x / size.width
                    val y = point.y / size.height
                    assertEquals(expectedX, t.m00 * x + t.m01 * y + t.m02, 0.000001f)
                    assertEquals(0.5f, t.m10 * x + t.m11 * y + t.m12, 0.000001f)
                }
                assertTrue(coordinates.start != coordinates.end)
            }
            val primary = MoriBrushes.coordinates(MoriGradientTokens.primary.transform, size)
            val highlight = MoriBrushes.coordinates(MoriGradientTokens.highlight.transform, size)
            assertTrue(primary.start.x < primary.end.x)
            assertEquals(primary.start.y, primary.end.y, 0f)
            assertTrue(highlight.start.y < highlight.end.y)
            assertEquals(highlight.start.x, highlight.end.x, 0f)
        }
    }

    @Test
    fun emptyNonFiniteAndUnverifiedGeometryNeverGetsASilentFallback() {
        for (size in listOf(
            Size.Zero, Size(-1f, 48f), Size(48f, 0f),
            Size(Float.NaN, 48f), Size(48f, Float.POSITIVE_INFINITY),
        )) {
            assertThrows(IllegalArgumentException::class.java) {
                MoriBrushes.coordinates(MoriGradientTokens.primary.transform, size)
            }
        }
        assertThrows(IllegalStateException::class.java) {
            MoriBrushes.coordinates(MoriGradientTransform(0f, 0f, 0f, 0f, 0f, 0f), Size(48f, 48f))
        }
    }

    @Test
    fun faintHighlightRetainsSourceOpacityAcrossThePackedColorBoundary() {
        val base = MoriGradientTokens.primary
        val highlight = MoriGradientTokens.highlight
        for (stop in listOf(base.first, base.middle, base.last)) {
            assertEquals(stop.color, MoriBrushes.colorFor(stop))
            assertEquals(1f, MoriBrushes.colorFor(stop).alpha, 0f)
        }
        var previous = 1f
        for (stop in listOf(highlight.first, highlight.middle, highlight.last)) {
            val color = MoriBrushes.colorFor(stop)
            // Extended-sRGB Color stores alpha at 10-bit precision.
            assertEquals(stop.opacity, color.alpha, 0.5f / 1023f)
            assertTrue(color.alpha < previous)
            assertEquals(1f, color.red, 0f)
            assertEquals(1f, color.green, 0f)
            assertEquals(1f, color.blue, 0f)
            previous = color.alpha
        }
        assertEquals(0f, previous, 0f)
        assertTrue(highlight.first.position < highlight.middle.position)
        assertTrue(highlight.middle.position < highlight.last.position)
        assertEquals(0.025f, highlight.middle.opacity, 0f)
    }

    @Test
    fun immutableEffectStacksKeepBackdropAndShadowLayersDistinct() {
        val materials = listOf(
            MoriMaterialSpecs.darkCamera, MoriMaterialSpecs.warmCream,
            MoriMaterialSpecs.preview, MoriMaterialSpecs.gradientElevation,
        )
        for (material in materials) {
            assertSame(MoriGradientTokens.highlight, material.highlight)
            assertTrue(material.paintStyleId != material.effectStyleId)
            val effects = material.effects
            val shadows = effects.filterIsInstance<MoriMaterialEffect.Shadow>()
            assertEquals(
                listOf(MoriMaterialEffect.Shadow.Kind.Inner, MoriMaterialEffect.Shadow.Kind.Drop),
                shadows.map { it.kind },
            )
            assertEquals(2, shadows.size)
            assertTrue(shadows.first().opacity > shadows.last().opacity)
            assertTrue(shadows.first().showShadowBehindNode == null)
            assertTrue(shadows.last().showShadowBehindNode == false)
            for (shadow in shadows) {
                assertTrue(shadow.visible)
                assertEquals("NORMAL", shadow.blendMode)
                assertTrue(shadow.opacity > 0f && shadow.opacity <= 1f)
                assertTrue(shadow.radius > 0.dp)
                assertEquals(0.dp, shadow.spread)
                assertEquals(0.dp, shadow.offset.x)
            }
            assertThrows(UnsupportedOperationException::class.java) {
                (effects as MutableList<MoriMaterialEffect>).clear()
            }
        }
        for (material in materials.take(3)) {
            assertTrue(material.baseFill is MoriMaterialFill.Solid)
            assertTrue(material.effects.first() is MoriMaterialEffect.BackgroundBlur)
            val blur = material.effects.first() as MoriMaterialEffect.BackgroundBlur
            assertTrue(blur.visible && blur.radius > 0.dp)
            assertEquals("NORMAL", blur.blurType)
        }
        val gradient = MoriMaterialSpecs.gradientElevation
        assertSame(MoriGradientTokens.primary, (gradient.baseFill as MoriMaterialFill.Gradient).spec)
        assertTrue(gradient.effects.none { it is MoriMaterialEffect.BackgroundBlur })
        val previewDrop = MoriMaterialSpecs.preview.effects.last() as MoriMaterialEffect.Shadow
        assertTrue(previewDrop.offset.y < 0.dp)
        assertTrue(materials.filter { it !== MoriMaterialSpecs.preview }.all {
            (it.effects.last() as MoriMaterialEffect.Shadow).offset.y > 0.dp
        })
    }
}
