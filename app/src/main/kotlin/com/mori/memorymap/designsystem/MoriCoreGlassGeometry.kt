package com.mori.memorymap.designsystem

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

// Shared app-module foundation; validation limits are recorded in docs/MORI_REPORT.md.

/** Resolved physical-pixel optics. Empirical mappings and remaining limits: report 1P–1X. */
@Immutable
internal data class CoreOpticsPx(
    val frostRadius: Float,
    val frostSupport: Float,
    /** Argument for RenderEffect.createBlurEffect, which treats it as a radius, not a sigma. */
    val blurEffectRadius: Float,
    val displacement: Float,
    val depth: Float,
    /** Distance inside the outline over which refraction falls to zero (px). */
    val refractionFalloff: Float,
    val padding: Float,
    val lightDirection: Offset,
    val lightIntensity: Float,
    /** Edge-light band: full strength up to [rimBandStart], fading out by [rimBandEnd] (px inside). */
    val rimBandStart: Float,
    val rimBandEnd: Float,
) {
    /** Empirical 1Y rule, validated across widths/heights/radii: lens depth cannot exceed half
     * the shortest surface extent. Keep the original ROI halo conservative; frost/light are unchanged.
     */
    fun boundedTo(size: Size): CoreOpticsPx {
        val bounded = minOf(depth, size.width / 2f, size.height / 2f)
        if (bounded == depth) return this
        val ratio = bounded / depth
        return copy(depth = bounded, displacement = displacement * ratio,
            refractionFalloff = refractionFalloff * ratio)
    }
}

internal object CoreExperimentalOptics {
    const val STATUS = "UNVERIFIED"

    // Experimental choice, not a Figma equation: Gaussian support of 3 frost radii.
    const val FROST_SUPPORT_RADII = 3f

    // Refraction measured against the DIAG Checkerboard copies in two pattern phases (report 1W): the inward
    // sampling shift at signed distance d inside the outline is
    //   GAIN × refraction × depth × (1 − d / (FALLOFF × depth))², zero beyond FALLOFF × depth.
    // Fitted on Soft (all four edges). Interactive also informed family selection; it is not an untouched holdout.
    // Interactive fit gives k 1.09, L 0.72. Do not treat these empirical values as Figma's internal equation.
    const val REFRACTION_GAIN = 1.14f
    const val REFRACTION_FALLOFF_DEPTHS = 0.72f

    // Tight corners (corner radius below the refraction falloff, report 1Z): Figma's sampling direction turns toward
    // the diagonal instead of following the rounded-box SDF normal. Measured as the gradient direction of the outline
    // mask blurred by a Gaussian of sigma = K × (falloff − radius); K chosen on 104×44/r8, checked on unused r12 / r4
    // copies. Zero for radius ≥ falloff (all four Core masters as shipped), where the SDF normal is kept exactly.
    const val CORNER_DIRECTION_BLUR = 1.8f

    fun cornerDirectionBlur(refractionFalloff: Float, cornerRadius: Float): Float =
        CORNER_DIRECTION_BLUR * (refractionFalloff - cornerRadius).coerceAtLeast(0f)

    // Edge light measured against the DIAG Black/White copies (report 1R): Figma mixes the frosted
    // content toward white by r = intensity × band(d) × lobe, where band(d) = 1 − smoothstep(0.25 dp,
    // 1.0 dp, d) is a thin dp-sized band independent of depth, and lobe = OPPOSITE × s(−n·L) +
    // FACING × s(n·L) with s = smoothstep(0.25, 1, ·): the side facing away from the light is brighter.
    const val RIM_BAND_START_DP = 0.25f
    const val RIM_BAND_END_DP = 1.0f
    const val RIM_FACING = 0.67f
    const val RIM_OPPOSITE = 0.89f

    // Measured against the V1 Figma 3x references and DIAG copies (report 1P, 1Q): Figma renders a
    // blur radius r (GLASS frost and shadow radius alike) as a Gaussian with sigma ≈ 0.43 × r.
    // Frost: Soft 0.39–0.46, Interactive 0.43; drop shadow: Soft 0.42–0.43, Interactive 0.43.
    const val FIGMA_SIGMA_PER_RADIUS = 0.43f

    // HWUI converts a createBlurEffect / BlurMaskFilter radius r to sigma = 0.57735 r + 0.5
    // (measured 7.4 px for r = 12; Compose Shadow passes its radius to BlurMaskFilter).
    private const val HWUI_SIGMA_PER_RADIUS = 0.57735f
    private const val HWUI_SIGMA_OFFSET = 0.5f

    fun blurEffectRadius(sigma: Float): Float =
        ((sigma - HWUI_SIGMA_OFFSET) / HWUI_SIGMA_PER_RADIUS).coerceAtLeast(0f)

    /** Compose Shadow radius that renders a Figma shadow radius with the measured Figma sigma. */
    fun shadowRadius(figmaRadius: Dp, density: Density): Dp = with(density) {
        blurEffectRadius(figmaRadius.toPx() * FIGMA_SIGMA_PER_RADIUS).toDp()
    }

    /** Dispersion must stay zero: this candidate never splits color channels. */
    fun isSupported(optics: CoreGlassOptics): Boolean =
        optics.dispersion == 0f &&
            optics.frostRadius.value.isFinite() && optics.frostRadius.value > 0f &&
            optics.depth.value.isFinite() && optics.depth.value > 0f &&
            optics.refraction.isFinite() && optics.refraction >= 0f &&
            optics.lightAngleDegrees.isFinite() &&
            optics.lightIntensity.isFinite() && optics.lightIntensity in 0f..1f

    fun resolve(optics: CoreGlassOptics, density: Density): CoreOpticsPx = with(density) {
        require(isSupported(optics))
        val frost = optics.frostRadius.toPx()
        val depth = optics.depth.toPx()
        val displacement = REFRACTION_GAIN * optics.refraction * depth
        val support = frost * FROST_SUPPORT_RADII
        val blurRadius = blurEffectRadius(frost * FIGMA_SIGMA_PER_RADIUS)
        CoreOpticsPx(frost, support, blurRadius, displacement, depth, REFRACTION_FALLOFF_DEPTHS * depth,
            ceil(displacement + support),
            lightDirection(optics.lightAngleDegrees), optics.lightIntensity,
            RIM_BAND_START_DP.dp.toPx(), RIM_BAND_END_DP.dp.toPx())
    }

    /** Unit vector toward the light, y-down screen space. Angle convention is unverified. */
    fun lightDirection(degrees: Float): Offset {
        val radians = Math.toRadians(degrees.toDouble())
        return Offset(cos(radians).toFloat(), -sin(radians).toFloat())
    }
}

/** Root-space images of a node's local origin and axis ends, physical pixels. */
@Immutable
internal data class CorePlacement(
    val origin: Offset,
    val xAxisEnd: Offset,
    val yAxisEnd: Offset,
    val size: Size,
)

@Immutable
internal data class CoreRecording(val generation: Int, val size: IntSize, val density: Float)

@Immutable
internal data class CoreSourceSnapshot(
    val placement: CorePlacement,
    val recording: CoreRecording,
    // Generation numbers are local to an owner; replacing an owner must also invalidate the ROI.
    val sourceIdentity: Long = 0L,
)

@Immutable
internal data class CoreRecordKey(val revision: Int, val size: IntSize, val density: Float)

/** Generation changes on revision/size/density; numbers are never reused after loss. */
internal class CoreGenerationTracker {
    private var serial = 0
    private var key: CoreRecordKey? = null
    var current: CoreRecording? = null
        private set

    fun record(key: CoreRecordKey): CoreRecording? {
        if (key.size.width <= 0 || key.size.height <= 0 ||
            !key.density.isFinite() || key.density <= 0f) {
            invalidate()
            return null
        }
        current?.let { if (this.key == key) return it }
        serial++
        this.key = key
        return CoreRecording(serial, key.size, key.density).also { current = it }
    }

    fun invalidate() {
        key = null
        current = null
    }
}

@Immutable
internal data class CoreSample(val surface: Rect, val padded: Rect) {
    val bufferSize get() = IntSize(padded.width.toInt(), padded.height.toInt())
    val bufferInSurface get() = padded.topLeft - surface.topLeft
    val surfaceInBuffer get() = surface.topLeft - padded.topLeft
    val shaderRegion get() = CoreShaderRegion(surfaceInBuffer, surface.size)
}

/** Exact, possibly fractional, surface origin and extent in sample-buffer pixels. */
@Immutable
internal data class CoreShaderRegion(val origin: Offset, val size: Size)

/**
 * Region cache identity: anything that changes the sampled pixels or optical stage. The
 * shader reads its geometry only from this key, so sub-pixel movement inside unchanged
 * rounded bounds still rebuilds the effect.
 */
@Immutable
internal data class CoreRegionKey(
    val generation: Int,
    val padded: Rect,
    val shaderRegion: CoreShaderRegion,
    val density: Float,
    val optics: CoreOpticsPx,
    val cornerRadius: Float,
    val sourceIdentity: Long,
)

@Immutable
internal sealed interface CoreAvailability {
    val label: String
    /** Pre-layout / pre-first-recording state of a healthy source: not a failure, decided again at draw. */
    val transient: Boolean get() = false

    data class Supported(
        val sample: CoreSample,
        val optics: CoreOpticsPx,
        val cornerRadius: Float,
        val generation: Int,
        val density: Float,
        val sourceIdentity: Long,
    ) : CoreAvailability {
        override val label get() = "Generation $generation / buffer " +
            "${sample.bufferSize.width}×${sample.bufferSize.height} px / optics ${CoreExperimentalOptics.STATUS}"
        val regionKey get() =
            CoreRegionKey(generation, sample.padded, sample.shaderRegion, density, optics, cornerRadius,
                sourceIdentity)
    }

    data object UnsupportedPlatform : CoreAvailability {
        override val label = "UNSUPPORTED — API ${CoreGlassGeometry.MIN_SDK}+ required, material withheld"
    }

    data object UnsupportedOptics : CoreAvailability {
        override val label = "UNSUPPORTED OPTICS — material withheld"
    }

    data object MissingSource : CoreAvailability {
        override val label = "SOURCE UNAVAILABLE — material withheld"
    }

    data object StaleSource : CoreAvailability {
        override val label = "SOURCE STALE — material withheld"
    }

    data object AwaitingLayout : CoreAvailability {
        override val label = "Awaiting layout — material withheld"
        override val transient get() = true
    }

    /** The designated source is attached but has not completed its first recording yet. */
    data object AwaitingSource : CoreAvailability {
        override val label = "Awaiting source recording — material withheld"
        override val transient get() = true
    }

    data class InvalidGeometry(val reason: String) : CoreAvailability {
        override val label get() = "INVALID GEOMETRY ($reason) — material withheld"
    }

    data object IncompleteNeighborhood : CoreAvailability {
        override val label = "SAMPLE UNAVAILABLE — no complete neighborhood"
    }
}

/** Pure decisions; all coordinates are physical pixels in one Compose root. */
internal object CoreGlassGeometry {
    const val MIN_SDK = 33 // Build.VERSION_CODES.TIRAMISU: RuntimeShader + createRuntimeShaderEffect.

    // Float tolerance for detecting rotation/scale; not a rendering acceptance tolerance.
    private const val TRANSFORM_EPSILON = 0.01f

    /** Native radius clamping: 999dp on a 44dp chip becomes a capsule. */
    fun cornerRadius(size: Size, sourceRadius: Float): Float? {
        if (!size.width.isFinite() || !size.height.isFinite() || !sourceRadius.isFinite()) return null
        if (size.width <= 0f || size.height <= 0f || sourceRadius < 0f) return null
        return minOf(sourceRadius, size.width / 2f, size.height / 2f)
    }

    fun isValid(placement: CorePlacement): Boolean = listOf(
        placement.origin.x, placement.origin.y, placement.xAxisEnd.x, placement.xAxisEnd.y,
        placement.yAxisEnd.x, placement.yAxisEnd.y, placement.size.width, placement.size.height,
    ).all { it.isFinite() } && placement.size.width > 0f && placement.size.height > 0f

    /** Only translation is a verified mapping; rotation, scale or skew is rejected. */
    fun isTranslationOnly(placement: CorePlacement): Boolean {
        val x = placement.xAxisEnd - placement.origin
        val y = placement.yAxisEnd - placement.origin
        return abs(x.x - placement.size.width) <= TRANSFORM_EPSILON && abs(x.y) <= TRANSFORM_EPSILON &&
            abs(y.x) <= TRANSFORM_EPSILON && abs(y.y - placement.size.height) <= TRANSFORM_EPSILON
    }

    /** Outward-rounded ROI; incomplete neighborhoods return null, never clamped. */
    fun sample(
        sourceOrigin: Offset,
        sourceSize: Size,
        surfaceOrigin: Offset,
        surfaceSize: Size,
        padding: Float,
    ): CoreSample? {
        require(listOf(sourceOrigin.x, sourceOrigin.y, surfaceOrigin.x, surfaceOrigin.y,
            sourceSize.width, sourceSize.height, surfaceSize.width, surfaceSize.height,
            padding).all { it.isFinite() })
        require(sourceSize.width > 0f && sourceSize.height > 0f)
        require(surfaceSize.width > 0f && surfaceSize.height > 0f && padding >= 0f)
        val surface = Rect(surfaceOrigin - sourceOrigin, surfaceSize)
        val padded = Rect(floor(surface.left - padding), floor(surface.top - padding),
            ceil(surface.right + padding), ceil(surface.bottom + padding))
        return if (padded.left < 0f || padded.top < 0f ||
            padded.right > sourceSize.width || padded.bottom > sourceSize.height) null
        else CoreSample(surface, padded)
    }

    fun decide(
        sdkInt: Int,
        optics: CoreGlassOptics,
        source: CoreSourceSnapshot?,
        surface: CorePlacement?,
        sourceRadius: Dp,
        density: Density,
        sourcePending: Boolean = false,
    ): CoreAvailability {
        if (sdkInt < MIN_SDK) return CoreAvailability.UnsupportedPlatform
        if (!CoreExperimentalOptics.isSupported(optics)) return CoreAvailability.UnsupportedOptics
        if (source == null || source.recording.generation <= 0) {
            return if (sourcePending) CoreAvailability.AwaitingSource else CoreAvailability.MissingSource
        }
        val recorded = source.recording.size
        if (source.recording.density != density.density ||
            recorded.width.toFloat() != source.placement.size.width ||
            recorded.height.toFloat() != source.placement.size.height) {
            return CoreAvailability.StaleSource
        }
        if (surface == null) return CoreAvailability.AwaitingLayout
        if (!isValid(source.placement) || !isValid(surface)) {
            return CoreAvailability.InvalidGeometry("non-finite or empty bounds")
        }
        if (!isTranslationOnly(source.placement) || !isTranslationOnly(surface)) {
            return CoreAvailability.InvalidGeometry("unverified root transform")
        }
        val radius = cornerRadius(surface.size, with(density) { sourceRadius.toPx() })
            ?: return CoreAvailability.InvalidGeometry("corner radius")
        val px = CoreExperimentalOptics.resolve(optics, density).boundedTo(surface.size)
        val sample = sample(source.placement.origin, source.placement.size,
            surface.origin, surface.size, px.padding) ?: return CoreAvailability.IncompleteNeighborhood
        if (sample.bufferSize.width <= 0 || sample.bufferSize.height <= 0) {
            return CoreAvailability.InvalidGeometry("empty sample buffer")
        }
        return CoreAvailability.Supported(sample, px, radius, source.recording.generation, density.density,
            source.sourceIdentity)
    }
}
