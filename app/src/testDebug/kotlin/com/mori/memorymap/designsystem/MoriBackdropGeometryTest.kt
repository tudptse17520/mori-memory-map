package com.mori.memorymap.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Test

class MoriBackdropGeometryTest {
    @Test
    fun mappingIsTranslationInvariantAndDensityAware() {
        for (scale in listOf(1f, 1.5f, 2.625f, 3f)) {
            val density = Density(scale)
            with(density) {
                for (viewport in listOf(Size(360f, 720f), Size(393f, 852f), Size(600f, 900f))) {
                    val size = Size(viewport.width * scale, viewport.height * scale)
                    val sourceOrigin = Offset(-72.dp.toPx(), -72.dp.toPx())
                    val sourceSize = Size(size.width + 144.dp.toPx(), size.height + 144.dp.toPx())
                    for (movement in listOf(Offset.Zero, Offset(80f * scale, 0f))) {
                        val target = Offset(22.dp.toPx(), 72.dp.toPx()) + movement
                        val sample = B1Geometry.sample(sourceOrigin, sourceSize, target,
                            Size(44.dp.toPx(), 44.dp.toPx()), 48.dp.toPx())!!
                        val translated = B1Geometry.sample(sourceOrigin + Offset(17f, -105f),
                            sourceSize, target + Offset(17f, -105f),
                            Size(44.dp.toPx(), 44.dp.toPx()), 48.dp.toPx())!!
                        assertEquals(sample, translated)
                        assertEquals(target - sourceOrigin, sample.surface.topLeft)
                        assertTrue(sample.padded.left <= sample.surface.left - 48.dp.toPx())
                        assertTrue(sample.padded.bottom >= sample.surface.bottom + 48.dp.toPx())
                        // Cropping and drawing the buffer back must recover source coordinates.
                        assertEquals(sample.padded.topLeft,
                            sample.surface.topLeft + sample.bufferInSurface)
                    }
                }
            }
        }
    }

    @Test
    fun missingNeighborhoodIsUnavailableEvenWhenSurfaceItselfFits() {
        assertNull(B1Geometry.sample(Offset.Zero, Size(100f, 100f),
            Offset(2f, 2f), Size(44f, 44f), 12f))
        assertNull(B1Geometry.sample(Offset.Zero, Size(100f, 100f),
            Offset(50f, 50f), Size(44f, 44f), 12f))
        val complete = B1Geometry.sample(Offset.Zero, Size(100f, 100f),
            Offset(12f, 12f), Size(44f, 44f), 12f)!!
        assertEquals(Rect(0f, 0f, 68f, 68f), complete.padded)
        assertEquals(68, complete.bufferSize.width)
    }

    @Test
    fun fractionalBoundsRoundOutwardAndInvalidGeometryIsRejected() {
        val sample = B1Geometry.sample(Offset.Zero, Size(200f, 200f),
            Offset(50.25f, 51.75f), Size(44f, 44f), 4.5f)!!
        assertEquals(Rect(45f, 47f, 99f, 101f), sample.padded)
        for (size in listOf(Size.Zero, Size(-1f, 44f), Size(Float.NaN, 44f),
            Size(44f, Float.POSITIVE_INFINITY))) {
            assertThrows(IllegalArgumentException::class.java) {
                B1Geometry.sample(Offset.Zero, Size(200f, 200f), Offset(60f, 60f), size, 12f)
            }
        }
        for (padding in listOf(-1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) {
                B1Geometry.sample(Offset.Zero, Size(200f, 200f), Offset(60f, 60f),
                    Size(44f, 44f), padding)
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            B1Geometry.sample(Offset(Float.NaN, 0f), Size(200f, 200f),
                Offset.Zero, Size(44f, 44f), 12f)
        }
    }

    @Test
    fun circleAndInsideStrokeGeometryFitsWrapper() {
        with(Density(2.625f)) {
            val side = B1Target.surface.toPx()
            val wrapper = B1Target.wrapper.toPx()
            assertEquals((wrapper - side) / 2, B1Target.inset.toPx(), 0.0001f)
            val radius = B1Geometry.circleRadius(Size(side, side), MoriShapes.radius999.toPx())
            assertEquals(side / 2, radius, 0f)
            val stroke = B1Target.strokeWidth.toPx()
            val outerStrokeRadius = radius - stroke / 2 + stroke / 2
            assertEquals(radius, outerStrokeRadius, 0.0001f)
            assertTrue(side < wrapper)
            assertThrows(IllegalArgumentException::class.java) {
                B1Geometry.circleRadius(Size(side, side + 1), 999f)
            }
        }
    }

    @Test
    fun shadowBoundsIntersectionMatchesSourceGeometry() {
        val surface = Size(44f, 44f)
        val shadow = B1Geometry.shadowBounds(surface, B1Target.drop.radius.value,
            Offset(B1Target.drop.offset.x.value, B1Target.drop.offset.y.value))
        assertEquals(Rect(-12f, -9f, 56f, 59f), shadow)
        // Topbar origin in surface coordinates: wrapper origin - 2px inset.
        val topbar = Rect(-2f, -2f, 351f, 46f)
        val visible = B1Geometry.intersection(shadow, topbar)!!
        assertEquals(Rect(-2f, -2f, 56f, 46f), visible)
        assertEquals(58f, visible.width, 0f)
        assertEquals(48f, visible.height, 0f)
        assertTrue(visible.right > surface.width)
        assertNull(B1Geometry.intersection(shadow, Rect(100f, 100f, 150f, 150f)))
        // Knockout must be against the original circle, not a circle shifted down 3px.
        assertFalse(B1Target.drop.showShadowBehindNode!!)
        assertEquals(Offset(0f, 3f),
            Offset(B1Target.drop.offset.x.value, B1Target.drop.offset.y.value))
        // This helper-only test does not execute the renderer, measure touch/layout bounds,
        // or certify Canvas clipping, knockout, cache reuse or shadow pixels.
    }

    @Test
    fun rendererConsumesExistingMaterialAndKeepsComponentStrokeSeparate() {
        assertSame(MoriMaterialSpecs.darkCamera, B1Target.material)
        assertSame(MoriGradientTokens.highlight, B1Target.material.highlight)
        assertSame(B1Target.material.effects[0], B1Target.blur)
        assertSame(B1Target.material.effects[1], B1Target.inner)
        assertSame(B1Target.material.effects[2], B1Target.drop)
        assertEquals(MoriColorPrimitives.darkGlass,
            (B1Target.material.baseFill as MoriMaterialFill.Solid).color)
        assertEquals("NORMAL", B1Target.blur.blurType)
        assertEquals("INSIDE", B1Target.strokeAlignment)
        assertEquals(MoriColorPrimitives.white, B1Target.strokeColor)
        assertTrue(B1Target.strokeOpacity > B1Target.inner.opacity)
        assertTrue(B1Target.strokeOpacity < 1f)
        assertEquals(0.dp, B1Target.drop.spread)
    }
}
