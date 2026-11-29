package com.mori.memorymap.feature.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriPalette

/**
 * Frame fills shared by A.1–A.4 (32:33 / 32:48 / 32:85 / 32:122), bottom to top: solid #FFF9F4, then five radial
 * gradients. Figma radial paints are frame-relative: centre and radii are given in the 393×852 frame and stretch with
 * the frame, so they are scaled per axis to the actual size. Stops are the exported rgba values.
 */
internal fun Modifier.onboardingBackground(): Modifier = drawBehind {
    drawRect(OnboardingBackground.base)
    OnboardingBackground.radials.forEach { drawRadial(it) }
}

internal object OnboardingBackground {
    const val FRAME_WIDTH = 393f
    const val FRAME_HEIGHT = 852f

    val base get() = MoriColorPrimitives.background

    /** gradientTransform matrix(a 0 0 d e f) with r = 10: centre (e, f), radii (10a, 10d). */
    class Radial(val cx: Float, val cy: Float, val rx: Float, val ry: Float, vararg val stops: Pair<Float, Color>) {
        /**
         * UI20 4a: this glow on the dark base. Its white ring stops take the glow's own tint, and every alpha is
         * scaled by [DARK_GLOW]: white rings that read as light on cream would read as hard lines on near-black.
         */
        fun forDark(): Radial {
            val tint = stops.first().second
            return Radial(cx, cy, rx, ry, *stops.map { (p, c) ->
                val base = if (c.red == 1f && c.green == 1f && c.blue == 1f) tint.copy(alpha = c.alpha) else c
                p to base.copy(alpha = base.alpha * DARK_GLOW)
            }.toTypedArray())
        }

        /**
         * [stops] with [SUBSTOPS] extra stops per segment, interpolated per channel without premultiplying (as Figma
         * renders, measured on 32:122): the platform gradient then only blends between near-equal neighbours, so a
         * band that fades from white into a transparent tint keeps that tint (the rings) instead of staying white.
         */
        val dense: Array<Pair<Float, Color>> = stops.toList().zipWithNext { (p0, c0), (p1, c1) ->
            (0 until SUBSTOPS).map { i -> (i / SUBSTOPS.toFloat()).let { t -> p0 + (p1 - p0) * t to lerpUnpremul(c0, c1, t) } }
        }.flatten().plus(stops.last()).toTypedArray()
    }

    private const val SUBSTOPS = 8
    private const val DARK_GLOW = 0.6f

    private fun lerpUnpremul(a: Color, b: Color, t: Float) = Color(a.red + (b.red - a.red) * t,
        a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, a.alpha + (b.alpha - a.alpha) * t)

    private fun rgba(r: Int, g: Int, b: Int, a: Float) = Color(r, g, b, (a * 255f + 0.5f).toInt())

    val radials: List<Radial> get() = when {
        MoriPalette.plus -> if (MoriPalette.dark) plusDarkRadials else plusLightRadials
        else -> if (MoriPalette.dark) darkRadials else lightRadials
    }

    private val lightRadials = listOf(
        // Was peach (sapphire since 2026-11-13): matrix(33.405 0 0 34.08 -39.3 204.48).
        Radial(-39.3f, 204.48f, 334.05f, 340.8f, 0f to rgba(170, 190, 255, 0.3f), 1f to rgba(170, 190, 255, 0f)),
        // Was yellow: matrix(35.37 0 0 32.376 393 102.24).
        Radial(393f, 102.24f, 353.7f, 323.76f, 0f to rgba(140, 170, 255, 0.28f), 1f to rgba(140, 170, 255, 0f)),
        // Was orange: matrix(45.588 0 0 29.82 58.95 877.56).
        Radial(58.95f, 877.56f, 455.88f, 298.2f,
            0f to rgba(120, 150, 245, 0.0576f), 0.68f to rgba(120, 150, 245, 0.096f),
            0.88f to rgba(120, 150, 245, 0.208f), 0.91f to rgba(200, 214, 255, 0.3128f),
            0.94f to rgba(255, 255, 255, 0.4176f), 1f to rgba(120, 150, 245, 0f)),
        // Was pink: matrix(28.296 0 0 27.264 389.07 715.68).
        Radial(389.07f, 715.68f, 282.96f, 272.64f,
            0f to rgba(90, 120, 235, 0.0396f), 0.68f to rgba(90, 120, 235, 0.066f),
            0.88f to rgba(90, 120, 235, 0.143f), 0.94f to rgba(255, 255, 255, 0.2871f),
            1f to rgba(90, 120, 235, 0f)),
        // Blue: matrix(19.65 0 0 19.596 -19.65 843.48).
        Radial(-19.65f, 843.48f, 196.5f, 195.96f,
            0f to rgba(191, 231, 250, 0.0702f), 0.68f to rgba(191, 231, 250, 0.117f),
            0.88f to rgba(191, 231, 250, 0.2535f), 0.94f to rgba(255, 255, 255, 0.50895f),
            1f to rgba(191, 231, 250, 0f)),
    )
    private val darkRadials = lightRadials.map { it.forDark() }
    private val plusLightRadials = listOf(
        // Mori+ gold, after the peach: matrix(33.405 0 0 34.08 -39.3 204.48).
        Radial(-39.3f, 204.48f, 334.05f, 340.8f, 0f to rgba(255, 222, 160, 0.3f), 1f to rgba(255, 222, 160, 0f)),
        // After the yellow: matrix(35.37 0 0 32.376 393 102.24).
        Radial(393f, 102.24f, 353.7f, 323.76f, 0f to rgba(255, 206, 120, 0.28f), 1f to rgba(255, 206, 120, 0f)),
        // After the orange: matrix(45.588 0 0 29.82 58.95 877.56).
        Radial(58.95f, 877.56f, 455.88f, 298.2f,
            0f to rgba(232, 176, 74, 0.0576f), 0.68f to rgba(232, 176, 74, 0.096f),
            0.88f to rgba(232, 176, 74, 0.208f), 0.91f to rgba(255, 236, 196, 0.3128f),
            0.94f to rgba(255, 255, 255, 0.4176f), 1f to rgba(232, 176, 74, 0f)),
        // After the pink: matrix(28.296 0 0 27.264 389.07 715.68).
        Radial(389.07f, 715.68f, 282.96f, 272.64f,
            0f to rgba(214, 160, 70, 0.0396f), 0.68f to rgba(214, 160, 70, 0.066f),
            0.88f to rgba(214, 160, 70, 0.143f), 0.94f to rgba(255, 255, 255, 0.2871f),
            1f to rgba(214, 160, 70, 0f)),
        // Blue: matrix(19.65 0 0 19.596 -19.65 843.48).
        Radial(-19.65f, 843.48f, 196.5f, 195.96f,
            0f to rgba(191, 231, 250, 0.0702f), 0.68f to rgba(191, 231, 250, 0.117f),
            0.88f to rgba(191, 231, 250, 0.2535f), 0.94f to rgba(255, 255, 255, 0.50895f),
            1f to rgba(191, 231, 250, 0f)),
    )
    private val plusDarkRadials = plusLightRadials.map { it.forDark() }
}

/**
 * The same fills anchored to the window instead of to this node: a node that moves or is larger than the screen (a
 * scrolled page used as a backdrop source) shows exactly the pixels of the full-screen frame behind it, so there is no
 * seam against the host background and glass refracts the same image the user sees around it.
 */
internal fun Modifier.windowAnchoredOnboardingBackground(): Modifier = composed {
    val window = LocalWindowInfo.current.containerSize.toSize()
    var origin by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { origin = it.positionInRoot() }.drawBehind {
        val chosen = com.mori.memorymap.designsystem.MoriLookState.look.backdrop
        if (chosen != null) { with(com.mori.memorymap.designsystem.MoriLookState) { drawMoriBackdropOf(chosen) }; return@drawBehind }
        drawRect(OnboardingBackground.base)
        val area = Rect(origin, size)
        translate(-origin.x, -origin.y) {
            OnboardingBackground.radials.forEach { drawRadial(it, window, area) }
        }
    }
}

/** [frame]: the size the Figma frame is stretched to; [area]: the region to cover, in the frame's coordinates. */
private fun DrawScope.drawRadial(
    radial: OnboardingBackground.Radial,
    frame: Size = size,
    area: Rect = Rect(Offset.Zero, size),
) {
    val sx = frame.width / OnboardingBackground.FRAME_WIDTH
    val sy = frame.height / OnboardingBackground.FRAME_HEIGHT
    val rx = radial.rx * sx
    val ry = radial.ry * sy
    val cx = radial.cx * sx
    val cy = radial.cy * sy
    val brush = Brush.radialGradient(*radial.dense, center = Offset.Zero, radius = 1f)
    // Unit circle stretched to the ellipse; the rect covers [area] in that unit space.
    translate(cx, cy) {
        withTransform({ scale(rx, ry, pivot = Offset.Zero) }) {
            drawRect(brush, Offset((area.left - cx) / rx, (area.top - cy) / ry), Size(area.width / rx, area.height / ry))
        }
    }
}

/**
 * Mori Glass / Background / Calm (B.5 Create Memory 32:545, B.6 Saving Memory 32:596), bottom to top: solid #FFF9F4,
 * then two radial gradients (the CSS export lists the top layer first). Same frame-relative rule as [onboardingBackground].
 */
internal object CalmBackground {
    val radials: List<OnboardingBackground.Radial> get() = when {
        MoriPalette.plus -> if (MoriPalette.dark) plusDarkRadials else plusLightRadials
        MoriPalette.dark -> darkRadials
        else -> lightRadials
    }

    private val lightRadials = listOf(
        // matrix(25.938 0 0 30.672 -47.16 238.56); sapphire since 2026-11-13 (was peach).
        OnboardingBackground.Radial(-47.16f, 238.56f, 259.38f, 306.72f,
            0f to Color(176, 196, 255, (0.26f * 255 + 0.5f).toInt()), 1f to Color(176, 196, 255, 0)),
        // matrix(28.296 0 0 36.636 432.3 749.76); a deeper blue (was apricot).
        OnboardingBackground.Radial(432.3f, 749.76f, 282.96f, 366.36f,
            0f to Color(130, 160, 250, (0.22f * 255 + 0.5f).toInt()), 1f to Color(130, 160, 250, 0)),
    )
    private val darkRadials = lightRadials.map { it.forDark() }

    // Mori+: the same two glows in champagne (top left) and gold (bottom right).
    private val plusLightRadials = listOf(
        OnboardingBackground.Radial(-47.16f, 238.56f, 259.38f, 306.72f,
            0f to Color(255, 226, 160, (0.3f * 255 + 0.5f).toInt()), 1f to Color(255, 226, 160, 0)),
        OnboardingBackground.Radial(432.3f, 749.76f, 282.96f, 366.36f,
            0f to Color(232, 176, 74, (0.24f * 255 + 0.5f).toInt()), 1f to Color(232, 176, 74, 0)),
    )
    private val plusDarkRadials = plusLightRadials.map { it.forDark() }
}

internal fun Modifier.calmBackground(): Modifier = drawBehind {
    // Mori+ (owner 2026-11-16): the person's chosen background, else the approved calm one.
    val chosen = com.mori.memorymap.designsystem.MoriLookState.look.backdrop
    if (chosen != null) { with(com.mori.memorymap.designsystem.MoriLookState) { drawMoriBackdropOf(chosen) }; return@drawBehind }
    drawRect(OnboardingBackground.base)
    CalmBackground.radials.forEach { drawRadial(it) }
}

/** [calmBackground] anchored to the window (scrolled backdrop sources; see [windowAnchoredOnboardingBackground]). */
internal fun Modifier.windowAnchoredCalmBackground(): Modifier = composed {
    val window = LocalWindowInfo.current.containerSize.toSize()
    var origin by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { origin = it.positionInRoot() }.drawBehind {
        val chosen = com.mori.memorymap.designsystem.MoriLookState.look.backdrop
        if (chosen != null) { with(com.mori.memorymap.designsystem.MoriLookState) { drawMoriBackdropOf(chosen) }; return@drawBehind }
        drawRect(OnboardingBackground.base)
        val area = Rect(origin, size)
        translate(-origin.x, -origin.y) {
            CalmBackground.radials.forEach { drawRadial(it, window, area) }
        }
    }
}
