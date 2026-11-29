package com.mori.memorymap.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces

@Immutable
data class MoriGradientCoordinates(val start: Offset, val end: Offset)

/** Only the two source transforms verified for Mori's scoped linear paints. */
object MoriBrushes {
    /**
     * Figma maps normalized object coordinates into gradient space. Inverting
     * its matrix at canonical handles (0, .5) and (1, .5) gives object-space
     * endpoints; only then are x/y scaled by the actual width/height in pixels.
     *
     * Identity -> (0, .5)..(1, .5).
     * [[0,1,0],[-1,0,1]] -> (.5, 0)..(.5, 1).
     *
     * Reject unknown transforms rather than guessing an angle, clamping handles
     * or pretending that arbitrary shear is faithfully supported.
     */
    fun coordinates(transform: MoriGradientTransform, size: Size): MoriGradientCoordinates {
        require(size.width.isFinite() && size.height.isFinite())
        require(size.width > 0f && size.height > 0f)
        val result = when (transform) {
            MoriGradientTokens.primary.transform -> MoriGradientCoordinates(
                Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f),
            )
            MoriGradientTokens.highlight.transform -> MoriGradientCoordinates(
                Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height),
            )
            else -> error("Unverified Mori gradient transform.")
        }
        check(result.start != result.end)
        return result
    }

    /** Resolve inside drawWithCache so brushes are rebuilt only when needed. */
    fun primary(size: Size): Brush = linear(MoriGradientTokens.primary, size)

    /** Independent paint; this does not include a surface tint, shadow or blur. */
    fun highlight(size: Size): Brush = linear(MoriGradientTokens.highlight, size)

    private fun linear(spec: MoriGradientSpec, size: Size): Brush {
        val coordinates = coordinates(spec.transform, size)
        return Brush.linearGradient(
            spec.first.position to colorFor(spec.first),
            spec.middle.position to colorFor(spec.middle),
            spec.last.position to colorFor(spec.last),
            start = coordinates.start,
            end = coordinates.end,
        )
    }

    internal fun colorFor(stop: MoriGradientStop): Color {
        if (stop.opacity == 1f) return stop.color
        // Keep exact source opacity in the spec. Extended sRGB avoids reducing
        // the faint .025 white highlight to 8-bit sRGB alpha at this boundary.
        // Compose Color still quantizes alpha; rendering requires visual QA.
        return stop.color.convert(ColorSpaces.ExtendedSrgb).copy(
            alpha = stop.color.alpha * stop.opacity,
        )
    }
}
