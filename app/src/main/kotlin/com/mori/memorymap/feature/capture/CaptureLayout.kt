package com.mori.memorymap.feature.capture

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.State
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.concentricRadius

/**
 * UI17 G geometry (owner-requested camera, not in Figma): the preview is a rounded card under the top bar, not the
 * whole screen. Its corner and the flash button in it are concentric (UI17 B4 rule: inner radius = outer − inset).
 */
internal val PreviewSide = 12.dp
internal val PreviewRadius = 32.dp
internal val PreviewInset = 10.dp
internal val PreviewButton = concentricRadius(PreviewRadius, PreviewInset) * 2
internal val TopBarGap = 8.dp
internal val TopBarHeight = 48.dp
internal const val FLIP_TURN_MILLIS = 560
internal val PreviewGap = 12.dp
internal val ControlsGap = 16.dp
internal val HistoryHeight = 40.dp
internal val HistoryGap = 8.dp
internal val CoverGap = 8.dp
internal val CoverShutterSize = 64.dp
internal val CameraText get() = MoriColorPrimitives.cameraText

/** Lift the whole shutter dock on tall screens and leave more room for the viewfinder on short screens. */
internal fun cameraDockLift(height: Dp): Dp = ((height - 400.dp) * .06f).coerceIn(0.dp, 24.dp)

/**
 * The preview card in dp: [width] − 2 × [PreviewSide] wide, 3:4 (portrait) when it fits between the top bar and the
 * controls (shutter row, "Lịch sử", bottom navigation [navHeight]); on a short screen it gets the height that is left,
 * so it never runs under the controls. The capture is cropped to exactly what the card shows. Pure.
 */
internal fun previewCard(width: Dp, height: Dp, statusTop: Dp, navHeight: Dp, ratio: PhotoRatio = PhotoRatio.R3x4,
    cover: Boolean = false): Rect {
    val top = stageTop(statusTop, cover)
    val below = stageBottom(navHeight, cover)
    val (cardWidth, cardHeight) = ratioCardSize((width - PreviewSide * 2).value, maxOf(height - top - below, 0.dp).value, ratio)
    val left = (width.value - cardWidth) / 2f
    return Rect(left, top.value, left + cardWidth, top.value + cardHeight)
}

/** The area every ratio's card fits in (dp): the card is placed inside it; the top bar and controls never move. Pure. */
internal fun previewStage(width: Dp, height: Dp, statusTop: Dp, navHeight: Dp, cover: Boolean = false): Rect {
    val top = stageTop(statusTop, cover)
    val below = stageBottom(navHeight, cover)
    return Rect(PreviewSide.value, top.value, (width - PreviewSide).value, top.value + maxOf(height - top - below, 0.dp).value)
}

private fun stageTop(statusTop: Dp, cover: Boolean): Dp =
    statusTop + TopBarGap + TopBarHeight + (if (cover) CoverGap else PreviewGap)

private fun stageBottom(navHeight: Dp, cover: Boolean): Dp = navHeight + if (cover) {
    CoverGap + CoverShutterSize + CoverGap
} else {
    ControlsGap + ShutterSize + ControlsGap + HistoryHeight + HistoryGap
}

/** The card's rounded outline at [frame] (dp, in its stage). */
internal class FrameShape(private val frame: Rect, private val radius: Float, private val density: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(frame.left * this.density, frame.top * this.density, frame.right * this.density,
            frame.bottom * this.density, CornerRadius(radius)))
}

/** Places the content at [frame] (dp, in the parent) with its size; read in layout only, so the parent never recomposes. */
internal fun Modifier.followFrame(frame: State<Rect>): Modifier = layout { measurable, constraints ->
    val r = frame.value
    val placeable = measurable.measure(Constraints.fixed(r.width.dp.roundToPx().coerceAtLeast(0),
        r.height.dp.roundToPx().coerceAtLeast(0)))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(r.left.dp.roundToPx(), r.top.dp.roundToPx()) }
}
