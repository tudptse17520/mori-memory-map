package com.mori.memorymap.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

// Pure decision/geometry checks. They do not execute the RuntimeShader, RenderEffect,
// GraphicsLayer caching or shadow painters, and certify no pixels or Figma fidelity.
class MoriCoreGlassGeometryTest {
    @Test
    fun scrollingChangesTheDrawRegionWithoutChangingTheSupportedContentPresentation() {
        val source = source(Offset.Zero, IntSize(1000, 1000), 1f)
        val first = decide(source, placement(Offset(100f, 150f), Size(104f, 44f))) as CoreAvailability.Supported
        val moved = decide(source, placement(Offset(100f, 151.25f), Size(104f, 44f))) as CoreAvailability.Supported
        assertTrue(CorePresentationPolicy.equivalent(first, moved))
        assertNotEquals(first.regionKey, moved.regionKey)
        assertFalse(CorePresentationPolicy.equivalent(first, CoreAvailability.MissingSource))
        assertFalse(CorePresentationPolicy.equivalent(CoreAvailability.AwaitingSource, first))
        assertTrue(CorePresentationPolicy.equivalent(CoreAvailability.MissingSource, CoreAvailability.MissingSource))
    }

    private fun placement(origin: Offset, size: Size) =
        CorePlacement(origin, origin + Offset(size.width, 0f), origin + Offset(0f, size.height), size)

    private fun source(origin: Offset, size: IntSize, density: Float, generation: Int = 1) =
        CoreSourceSnapshot(
            placement(origin, Size(size.width.toFloat(), size.height.toFloat())),
            CoreRecording(generation, size, density),
        )

    private fun decide(
        source: CoreSourceSnapshot?,
        surface: CorePlacement?,
        density: Density = Density(1f),
        sdkInt: Int = 33,
        optics: CoreGlassOptics = CoreMaterials.soft.optics,
        radius: Dp = MoriShapes.radius16,
    ) = CoreGlassGeometry.decide(sdkInt, optics, source, surface, radius, density)

    @Test
    fun mappingIsTranslationInvariantAndDensityAware() {
        for (scale in listOf(1f, 1.5f, 2.625f, 3f)) {
            val density = Density(scale)
            with(density) {
                val guard = 32.dp.toPx()
                val sourceSize = IntSize(ceil(393.dp.toPx() + guard * 2).toInt(),
                    ceil(420.dp.toPx() + guard * 2).toInt())
                val sourceOrigin = Offset(-guard, -guard)
                val surfaceSize = Size(353.dp.toPx(), 52.dp.toPx())
                for (movement in listOf(Offset.Zero, Offset(16.dp.toPx(), 24.dp.toPx()))) {
                    val target = Offset(20.dp.toPx(), 24.dp.toPx()) + movement
                    val shift = Offset(17f, -105f)
                    val a = decide(source(sourceOrigin, sourceSize, scale),
                        placement(target, surfaceSize), density) as CoreAvailability.Supported
                    val b = decide(source(sourceOrigin + shift, sourceSize, scale),
                        placement(target + shift, surfaceSize), density) as CoreAvailability.Supported
                    assertEquals(a.sample, b.sample)
                    assertEquals(a.regionKey, b.regionKey)
                    val expected = target - sourceOrigin
                    assertEquals(expected.x, a.sample.surface.left, 1e-3f)
                    assertEquals(expected.y, a.sample.surface.top, 1e-3f)
                    assertEquals(surfaceSize, a.sample.surface.size)
                    // Density-scaled optics drive the ROI, so the padding scales with density.
                    val optics = CoreExperimentalOptics.resolve(CoreMaterials.soft.optics, density)
                    assertEquals(optics, a.optics)
                    assertTrue(a.sample.padded.left <= a.sample.surface.left - optics.padding)
                    assertTrue(a.sample.padded.bottom >= a.sample.surface.bottom + optics.padding)
                    // Drawing the buffer at bufferInSurface must recover source coordinates.
                    val recovered = a.sample.surface.topLeft + a.sample.bufferInSurface
                    assertEquals(a.sample.padded.left, recovered.x, 1e-3f)
                    assertEquals(a.sample.padded.top, recovered.y, 1e-3f)
                    assertEquals(Offset.Zero, a.sample.bufferInSurface + a.sample.surfaceInBuffer)
                    assertEquals(scale, a.density)
                }
            }
        }
    }

    @Test
    fun roundedButtonAndCapsuleChipRadiiClampLikeNativeShapes() {
        val density = Density(2.625f)
        with(density) {
            val button = Size(353.dp.toPx(), 52.dp.toPx())
            assertEquals(16.dp.toPx(), CoreGlassGeometry.cornerRadius(button, MoriShapes.radius16.toPx())!!, 1e-4f)
            val chip = Size(104.dp.toPx(), 44.dp.toPx())
            // 999dp is a capsule after clamping, not a 999dp circle definition.
            assertEquals(chip.height / 2f, CoreGlassGeometry.cornerRadius(chip, MoriShapes.radius999.toPx())!!, 0f)
            val sourceSize = IntSize(1000, 600)
            val supported = decide(source(Offset.Zero, sourceSize, density.density),
                placement(Offset(200f, 200f), chip), density,
                optics = CoreMaterials.interactive.optics,
                radius = MoriShapes.radius999) as CoreAvailability.Supported
            assertEquals(chip.height / 2f, supported.cornerRadius, 0f)
        }
        assertEquals(0f, CoreGlassGeometry.cornerRadius(Size(10f, 10f), 0f)!!, 0f)
        for (size in listOf(Size.Zero, Size(-1f, 44f), Size(Float.NaN, 44f), Size(44f, Float.POSITIVE_INFINITY))) {
            assertNull(CoreGlassGeometry.cornerRadius(size, 4f))
        }
        assertNull(CoreGlassGeometry.cornerRadius(Size(44f, 44f), -1f))
        assertNull(CoreGlassGeometry.cornerRadius(Size(44f, 44f), Float.NaN))
    }

    @Test
    fun roiPaddingCoversDisplacementPlusFrostAndRoundsOutward() {
        for (material in listOf(CoreMaterials.soft, CoreMaterials.interactive)) {
            for (scale in listOf(1f, 2.625f)) {
                val optics = CoreExperimentalOptics.resolve(material.optics, Density(scale))
                val needed = optics.displacement + optics.frostSupport
                assertTrue(optics.padding >= needed)
                assertTrue(optics.padding - needed < 1f)
                assertEquals(optics.padding, ceil(optics.padding), 0f)
                assertEquals(1f, optics.lightDirection.getDistance(), 1e-5f)
            }
        }
        val sample = CoreGlassGeometry.sample(Offset.Zero, Size(400f, 400f),
            Offset(50.25f, 51.75f), Size(104f, 44f), 13f)!!
        assertEquals(Rect(37f, 38f, 168f, 109f), sample.padded)
        assertEquals(IntSize(131, 71), sample.bufferSize)
        assertTrue(sample.padded.left <= sample.surface.left - 13f)
        assertTrue(sample.padded.right >= sample.surface.right + 13f)
    }

    @Test
    fun blurEffectRadiusEncodesFrostSigmaThroughHwuiConversion() {
        val optics = CoreExperimentalOptics.resolve(CoreMaterials.soft.optics, Density(3f))
        val sigma = optics.blurEffectRadius * 0.57735f + 0.5f
        assertEquals(optics.frostRadius * CoreExperimentalOptics.FIGMA_SIGMA_PER_RADIUS, sigma, 1e-3f)
        // Sampling support is still sized from the frost radius, which exceeds 4 sigma.
        assertTrue(optics.frostSupport >= 4f * sigma)
        assertEquals(0f, CoreExperimentalOptics.blurEffectRadius(0.2f), 0f)
        // Shadow radius 14 dp at 3x: Figma sigma 0.43 × 42 px, re-encoded for BlurMaskFilter.
        val density = Density(3f)
        val shadowPx = with(density) { CoreExperimentalOptics.shadowRadius(14.dp, density).toPx() }
        assertEquals(0.43f * 42f, shadowPx * 0.57735f + 0.5f, 1e-2f)
    }

    @Test
    fun refractionUsesMeasuredGainAndFalloffInDepthUnits() {
        for (scale in listOf(1f, 2.625f, 3f)) {
            for (material in listOf(CoreMaterials.soft, CoreMaterials.interactive)) {
                val optics = CoreExperimentalOptics.resolve(material.optics, Density(scale))
                val depth = material.optics.depth.value * scale
                assertEquals(depth, optics.depth, 1e-4f)
                assertEquals(1.14f * material.optics.refraction * depth, optics.displacement, 1e-4f)
                assertEquals(0.72f * depth, optics.refractionFalloff, 1e-4f)
            }
        }
        // Soft at 3x: 1.14 × 0.08 × 42 px = 3.83 px at the outline, zero from 30.24 px inside.
        val soft = CoreExperimentalOptics.resolve(CoreMaterials.soft.optics, Density(3f))
        assertEquals(3.830f, soft.displacement, 1e-3f)
        assertEquals(30.24f, soft.refractionFalloff, 1e-3f)
    }

    @Test
    fun tightCornerDirectionRuleNeverTouchesTheShippedMasters() {
        // Masters as shipped (button r16 Soft/Interactive at 353×52, chips capsules at 104×44), at 2.625× and 3×:
        // only the Interactive button's corner (r16 < falloff 17.28 dp) is tight, and its CTA paint is opaque.
        for (scale in listOf(2.625f, 3f)) {
            val density = Density(scale)
            fun blurFor(material: CoreGlassMaterial, w: Float, h: Float, radius: Dp): Float {
                val size = Size(w * scale, h * scale)
                val optics = CoreExperimentalOptics.resolve(material.optics, density).boundedTo(size)
                val r = CoreGlassGeometry.cornerRadius(size, radius.value * scale)!!
                return CoreExperimentalOptics.cornerDirectionBlur(optics.refractionFalloff, r)
            }
            assertEquals(0f, blurFor(CoreMaterials.soft, 353f, 52f, MoriShapes.radius16), 0f)
            assertEquals(0f, blurFor(CoreMaterials.soft, 104f, 44f, MoriShapes.radius999), 0f)
            assertEquals(0f, blurFor(CoreMaterials.interactive, 104f, 44f, MoriShapes.radius999), 0f)
            assertEquals(0f, blurFor(CoreMaterials.interactive, 104f, 36f, 18.dp), 0f) // 1Y check sample
            assertTrue(blurFor(CoreMaterials.interactive, 353f, 52f, MoriShapes.radius16) > 0f)
            // The 1Z tight-corner copies: r8 chose K; r12 and r4 were held out.
            for ((w, h, r) in listOf(Triple(104f, 44f, 8.dp), Triple(104f, 44f, 12.dp))) {
                assertTrue(blurFor(CoreMaterials.interactive, w, h, r) > 0f)
            }
            assertTrue(blurFor(CoreMaterials.soft, 160f, 52f, 4.dp) > 0f)
        }
    }

    @Test
    fun edgeLightBandIsDensityScaledAndIndependentOfDepth() {
        for (scale in listOf(1f, 2f, 3f)) {
            for (material in listOf(CoreMaterials.soft, CoreMaterials.interactive)) {
                val optics = CoreExperimentalOptics.resolve(material.optics, Density(scale))
                assertEquals(CoreExperimentalOptics.RIM_BAND_START_DP * scale, optics.rimBandStart, 1e-4f)
                assertEquals(CoreExperimentalOptics.RIM_BAND_END_DP * scale, optics.rimBandEnd, 1e-4f)
                assertTrue(optics.rimBandEnd > optics.rimBandStart)
            }
        }
    }

    @Test
    fun incompleteSourceNeighborhoodIsRejectedNotClamped() {
        val source = source(Offset.Zero, IntSize(400, 200), 1f)
        val chip = Size(104f, 44f)
        val padding = CoreExperimentalOptics.resolve(CoreMaterials.soft.optics, Density(1f)).padding
        // Surface itself fits, but its ROI would read outside the recorded source.
        assertEquals(CoreAvailability.IncompleteNeighborhood,
            decide(source, placement(Offset(padding - 1f, padding), chip)))
        assertEquals(CoreAvailability.IncompleteNeighborhood,
            decide(source, placement(Offset(400f - chip.width - padding + 1f, padding), chip)))
        assertTrue(decide(source, placement(Offset(padding, padding), chip)) is CoreAvailability.Supported)
        assertTrue(decide(source, placement(Offset(400f - chip.width - padding, padding), chip))
            is CoreAvailability.Supported)
        assertNull(CoreGlassGeometry.sample(Offset.Zero, Size(100f, 100f), Offset(2f, 2f), Size(44f, 44f), 12f))
    }

    @Test
    fun invalidGeometryTransformsAndInputsAreRejected() {
        val source = source(Offset.Zero, IntSize(400, 400), 1f)
        val chip = Size(104f, 44f)
        val origin = Offset(100f, 100f)
        assertTrue(decide(source, placement(Offset(Float.NaN, 100f), chip)) is CoreAvailability.InvalidGeometry)
        assertTrue(decide(source, placement(origin, Size.Zero)) is CoreAvailability.InvalidGeometry)
        assertTrue(decide(source(Offset.Zero, IntSize(0, 0), 1f), placement(origin, chip))
            is CoreAvailability.InvalidGeometry)
        val scaled = CorePlacement(origin, origin + Offset(chip.width * 0.9f, 0f),
            origin + Offset(0f, chip.height * 0.9f), chip)
        assertEquals(CoreAvailability.InvalidGeometry("unverified root transform"), decide(source, scaled))
        val rotated = CorePlacement(origin, origin + Offset(0f, chip.width),
            origin + Offset(-chip.height, 0f), chip)
        assertFalse(CoreGlassGeometry.isTranslationOnly(rotated))
        assertTrue(decide(source, rotated) is CoreAvailability.InvalidGeometry)
        assertTrue(CoreGlassGeometry.isTranslationOnly(placement(origin, chip)))
        for (padding in listOf(-1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) {
                CoreGlassGeometry.sample(Offset.Zero, Size(200f, 200f), Offset(60f, 60f), chip, padding)
            }
        }
        val dispersive = CoreMaterials.soft.optics.copy(dispersion = 0.1f)
        assertEquals(CoreAvailability.UnsupportedOptics, decide(source, placement(origin, chip), optics = dispersive))
        assertEquals(CoreAvailability.UnsupportedOptics,
            decide(source, placement(origin, chip), optics = CoreMaterials.soft.optics.copy(frostRadius = 0.dp)))
        assertThrows(IllegalArgumentException::class.java) {
            CoreExperimentalOptics.resolve(dispersive, Density(1f))
        }
        val white = MoriColorPrimitives.white
        assertThrows(IllegalArgumentException::class.java) {
            CoreGradientPaint(listOf(MoriGradientStop(0f, white)), CorePaints.vertical)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CoreGradientPaint(listOf(MoriGradientStop(0.5f, white), MoriGradientStop(0.4f, white)),
                CorePaints.vertical)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CoreGradientPaint(listOf(MoriGradientStop(0f, white, 1.2f), MoriGradientStop(1f, white)),
                CorePaints.vertical)
        }
    }

    @Test
    fun generationTrackingInvalidatesAndNeverReusesStaleNumbers() {
        val tracker = CoreGenerationTracker()
        val key = CoreRecordKey(1, IntSize(100, 80), 2f)
        val first = tracker.record(key)!!
        assertEquals(1, first.generation)
        assertSame(first, tracker.record(key))
        assertEquals(2, tracker.record(key.copy(size = IntSize(120, 80)))!!.generation)
        assertEquals(3, tracker.record(key.copy(revision = 2))!!.generation)
        assertEquals(4, tracker.record(key.copy(density = 3f))!!.generation)
        tracker.invalidate()
        assertNull(tracker.current)
        // A restored source with the original key is a new generation, not the stale one.
        assertEquals(5, tracker.record(key)!!.generation)
        assertNull(tracker.record(key.copy(size = IntSize(0, 80))))
        assertNull(tracker.current)
        assertNull(tracker.record(key.copy(density = Float.NaN)))

        val chip = Size(104f, 44f)
        val origin = Offset(100f, 100f)
        fun regionKey(generation: Int, at: Offset, size: Size = chip, density: Float = 1f) =
            (decide(source(Offset.Zero, IntSize(400, 400), density, generation), placement(at, size),
                Density(density)) as CoreAvailability.Supported).regionKey
        // Region cache identity changes on source generation, movement, resize and density.
        assertEquals(regionKey(1, origin), regionKey(1, origin))
        assertNotEquals(regionKey(1, origin), regionKey(2, origin))
        assertNotEquals(regionKey(1, origin), regionKey(1, origin + Offset(1f, 0f)))
        assertNotEquals(regionKey(1, origin), regionKey(1, origin, Size(120f, 44f)))
        assertNotEquals(regionKey(1, origin), regionKey(1, origin, density = 1.5f))
    }

    @Test
    fun replacingSourceOwnerInvalidatesRegionEvenWithSameGenerationAndGeometry() {
        val source = source(Offset.Zero, IntSize(400, 400), 1f)
        val surface = placement(Offset(100f, 100f), Size(104f, 44f))
        val a = decide(source.copy(sourceIdentity = 11L), surface) as CoreAvailability.Supported
        val b = decide(source.copy(sourceIdentity = 12L), surface) as CoreAvailability.Supported
        assertEquals(a.sample, b.sample)
        assertEquals(a.generation, b.generation)
        assertNotEquals(a.regionKey, b.regionKey)
        assertEquals(a.regionKey, (decide(source.copy(sourceIdentity = 11L), surface)
            as CoreAvailability.Supported).regionKey)
    }

    @Test
    fun thinSurfaceLimitsLensWhileKeepingConservativeSamplingHalo() {
        for (scale in listOf(1f, 2.625f, 3f)) {
            val density = Density(scale)
            val nominal = CoreExperimentalOptics.resolve(CoreMaterials.interactive.optics, density)
            val source = source(Offset.Zero, IntSize((800*scale).toInt(),(800*scale).toInt()),scale)
            var lastDisplacement = 0f
            for (height in listOf(30f,36f,44f,52f,88f)) {
                val size = Size(104f*scale,height*scale)
                val actual = decide(source,placement(Offset(100f*scale,100f*scale),size),density,
                    optics=CoreMaterials.interactive.optics) as CoreAvailability.Supported
                assertTrue(actual.optics.depth <= size.height/2)
                assertTrue(actual.optics.displacement >= lastDisplacement)
                assertTrue(actual.optics.displacement <= nominal.displacement)
                assertEquals(nominal.frostRadius,actual.optics.frostRadius,0f)
                assertEquals(nominal.padding,actual.optics.padding,0f)
                assertTrue(actual.optics.padding >= actual.optics.displacement+actual.optics.frostSupport)
                lastDisplacement=actual.optics.displacement
            }
            assertEquals(nominal.displacement,lastDisplacement,0f)
        }
    }

    @Test
    fun controlsCannotActivateAgainstMissingStaleOrUnsupportedGlass() {
        val source = source(Offset.Zero, IntSize(400, 400), 1f)
        val surface = placement(Offset(100f, 100f), Size(104f, 44f))
        assertTrue(coreCanActivate(true, decide(source, surface)))
        assertFalse(coreCanActivate(false, decide(source, surface)))
        // UI21: a control still waiting for layout is shown and takes the tap (decide(source, null) is transient).
        assertTrue(coreCanActivate(true, decide(source, null)))
        for (failure in listOf(decide(null, surface),
            decide(source, surface, sdkInt = 32), decide(source, surface, Density(3f)),
            decide(source, placement(Offset.Zero, Size(104f, 44f))))) {
            assertFalse(coreCanActivate(true, failure))
        }
    }

    @Test
    fun attachedSourceAwaitingItsFirstRecordingIsTransientNotLost() {
        val surface = placement(Offset(100f, 100f), Size(104f, 44f))
        val pending = CoreGlassGeometry.decide(33, CoreMaterials.soft.optics, null, surface, MoriShapes.radius999,
            Density(1f), sourcePending = true)
        assertEquals(CoreAvailability.AwaitingSource, pending)
        assertTrue(pending.transient)
        assertTrue(decide(source(Offset.Zero, IntSize(400, 400), 1f), null).transient)
        // UI21 (owner: taps on a freshly opened page were dropped): a transient state activates a shown control;
        // failures stay failures even while a source is attached.
        assertTrue(coreCanActivate(true, pending))
        assertEquals(CoreAvailability.UnsupportedPlatform, CoreGlassGeometry.decide(32, CoreMaterials.soft.optics,
            null, surface, MoriShapes.radius999, Density(1f), sourcePending = true))
        for (failure in listOf(decide(null, surface), decide(source(Offset.Zero, IntSize(400, 400), 1f), surface,
            Density(3f)), decide(source(Offset.Zero, IntSize(400, 400), 1f), placement(Offset.Zero, Size(104f, 44f))),
            decide(source(Offset.Zero, IntSize(400, 400), 1f), surface, sdkInt = 26))) {
            assertFalse(failure.transient)
        }
    }

    @Test
    fun labelsFollowFigmaHugTextBoxCentredInTheControl() {
        // Figma text nodes read in 1Z (hug width = advance rounded up to whole dp, centred):
        // "Tiếp tục" box 64 dp at x 144.5 in 353, "Chuyến đi" 67 at 18.5 in 104, "Tất cả" 41 at 31.5 in 104;
        // line boxes at y 14 (24 in 52) and 12 (20 in 44). Inter 3.19: ascent −0.96875 em, descent 0.2421875 em.
        data class Case(val w: Float, val h: Float, val advanceDp: Float, val boxLeftDp: Float, val size: Float,
                        val lineDp: Float, val lineTopDp: Float)
        val cases = listOf(Case(353f, 52f, 63.23f, 144.5f, 16f, 24f, 14f), Case(104f, 44f, 66.68f, 18.5f, 14f, 20f, 12f),
            Case(104f, 44f, 40.9f, 31.5f, 14f, 20f, 12f))
        for (d in listOf(3f, 2.625f)) for (c in cases) {
            val width = (c.w * d).roundToInt(); val height = (c.h * d).roundToInt()
            val advance = c.advanceDp * d
            val textWidth = ceil(advance).toInt()
            val lineStart = (textWidth - advance) / 2f // TextAlign.Center inside the measured Text
            val line = c.lineDp * d
            val ideal = coreIdealBaselineInLine(line, -0.96875f * c.size * d, 0.2421875f * c.size * d)
            for (composeBaseline in listOf(floor(ideal), ceil(ideal))) { // Compose's own integer rounding either way
                val o = coreLabelOrigin(width, height, textWidth, line.roundToInt(), 1, lineStart, advance,
                    composeBaseline, line, ideal, d)
                // The first glyph starts at Figma's (fractional) text-box left, measured from the container's own
                // centre so the whole-pixel container size does not matter.
                assertEquals(c.boxLeftDp * d - c.w * d / 2f, o.x + lineStart - width / 2f, 1e-3f)
                // Baseline on Figma's whole dp: round(line top + half-leading + ascent).
                val baselineDp = Math.round(c.lineTopDp + ideal / d).toFloat()
                assertEquals(baselineDp * d - c.h * d / 2f, o.y + composeBaseline - height / 2f, 0.51f)
            }
        }
        // Wrapped labels (large font scale): the measured block is centred; no whole-dp rule is claimed.
        assertEquals(Offset(20f, 10f), coreLabelOrigin(312, 200, 272, 180, 2, 0f, 0f, 0f, 0f, 0f, 3f))
    }

    @Test
    fun subPixelMovementInsideUnchangedBoundsUpdatesShaderRegionIdentity() {
        val source = source(Offset.Zero, IntSize(400, 400), 1f)
        val chip = Size(104f, 44f)
        val a = decide(source, placement(Offset(100.25f, 100f), chip)) as CoreAvailability.Supported
        val b = decide(source, placement(Offset(100.75f, 100f), chip)) as CoreAvailability.Supported
        // Soft at density 1: padding ceil(1.14 × 1.12 + 12) = 14, so both round out to the same ROI.
        assertEquals(14f, a.optics.padding, 0f)
        assertEquals(Rect(86f, 86f, 219f, 158f), a.sample.padded)
        assertEquals(a.sample.padded, b.sample.padded)
        assertEquals(IntSize(133, 72), a.sample.bufferSize)
        assertEquals(a.sample.bufferSize, b.sample.bufferSize)
        // The shader's exact fractional origin moved, so the cached effect must not be reused.
        assertNotEquals(a.regionKey, b.regionKey)
        assertEquals(CoreShaderRegion(Offset(14.25f, 14f), chip), a.regionKey.shaderRegion)
        assertEquals(CoreShaderRegion(Offset(14.75f, 14f), chip), b.regionKey.shaderRegion)
        for (supported in listOf(a, b)) {
            val region = supported.regionKey.shaderRegion
            // Buffer origin plus shader origin recovers the source-space surface rectangle.
            assertEquals(supported.sample.surface, Rect(supported.sample.padded.topLeft + region.origin, region.size))
            assertEquals(Offset.Zero, region.origin + supported.sample.bufferInSurface)
        }
    }

    @Test
    fun capabilityDecisionsDistinguishPlatformSourceAndLayout() {
        val density = Density(2f)
        val valid = source(Offset.Zero, IntSize(800, 400), 2f, generation = 7)
        val surface = placement(Offset(100f, 100f), Size(208f, 88f))
        assertEquals(33, CoreGlassGeometry.MIN_SDK)
        for (sdk in listOf(26, 31, 32)) {
            assertEquals(CoreAvailability.UnsupportedPlatform, decide(valid, surface, density, sdk))
        }
        assertEquals(CoreAvailability.MissingSource, decide(null, surface, density))
        assertEquals(CoreAvailability.MissingSource,
            decide(source(Offset.Zero, IntSize(800, 400), 2f, generation = 0), surface, density))
        assertEquals(CoreAvailability.AwaitingLayout, decide(valid, null, density))
        // Recording density/size must match the current density and source layout.
        assertEquals(CoreAvailability.StaleSource, decide(valid, surface, Density(3f)))
        val resized = CoreSourceSnapshot(placement(Offset.Zero, Size(900f, 400f)), valid.recording)
        assertEquals(CoreAvailability.StaleSource, decide(resized, surface, density))
        val supported = decide(valid, surface, density) as CoreAvailability.Supported
        assertEquals(7, supported.generation)
        for (sdk in listOf(33, 36, 37)) {
            assertTrue(decide(valid, surface, density, sdk) is CoreAvailability.Supported)
        }
    }

    @Test
    fun corePaintsReuseVerifiedTransformsAndKeepIndependentAlpha() {
        val size = Size(353f, 52f)
        val horizontal = MoriBrushes.coordinates(CorePaints.horizontal, size)
        assertEquals(Offset(0f, 26f), horizontal.start)
        assertEquals(Offset(353f, 26f), horizontal.end)
        val vertical = MoriBrushes.coordinates(CorePaints.vertical, size)
        assertEquals(Offset(176.5f, 0f), vertical.start)
        assertEquals(Offset(176.5f, 52f), vertical.end)
        // Variable-length highlight that the three-stop MoriGradientSpec cannot hold.
        assertEquals(6, CorePaints.cta.highlight.stops.size)
        assertEquals(CorePaints.vertical, CorePaints.cta.highlight.transform)
        val ctaBase = (CorePaints.cta.base as CoreBaseFill.Gradient).paint
        assertEquals(CorePaints.horizontal, ctaBase.transform)
        // CTA stays opaque; its opacity is not lowered to make refraction visible.
        assertTrue(ctaBase.stops.all { it.opacity == 1f && it.color.alpha == 1f } && ctaBase.opacity == 1f)
        assertSame(ctaBase, (CorePaints.ctaPressed.base as CoreBaseFill.Gradient).paint)
        for (paint in listOf(CorePaints.soft, CorePaints.interactive)) {
            val base = paint.base as CoreBaseFill.Solid
            assertEquals(1f, base.color.alpha, 0f)
            assertTrue(base.opacity < 1f)
        }
        for (material in listOf(CoreMaterials.soft, CoreMaterials.interactive)) {
            assertEquals(0f, material.optics.dispersion, 0f)
            assertTrue(CoreExperimentalOptics.isSupported(material.optics))
            assertEquals(listOf(material.whiteInner, material.warmInner, material.drop), material.shadows)
            assertEquals(false, material.drop.showShadowBehindNode)
            assertEquals(0.dp, material.drop.spread)
        }
        assertSame(CoreMaterials.interactive, CoreSpecimens.primary.material)
        assertSame(CorePaints.cta, CoreSpecimens.primary.paint)
        assertSame(CoreMaterials.soft, CoreSpecimens.secondary.material)
        assertSame(CorePaints.soft, CoreSpecimens.chipDefault.paint)
        assertSame(CorePaints.interactive, CoreSpecimens.chipSelected.paint)
        assertEquals("UNVERIFIED", CoreExperimentalOptics.STATUS)
    }
}
