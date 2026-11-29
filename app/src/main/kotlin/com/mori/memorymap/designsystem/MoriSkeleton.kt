package com.mori.memorymap.designsystem

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.runtime.State
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.platform.LocalContext

/** Base and highlight of the loading placeholder: Mori's soft warm surface and a lighter sweep (UI17 F). */
internal val SkeletonBase get() = themed(Color(0xFFF3E7DF), Color(0xFF2C2421))
internal val SkeletonHighlight get() = themed(Color(0xFFFFF7F1), Color(0xFF3A302C))

/** One sweep across the placeholder. */
const val SKELETON_SWEEP_MILLIS = 1_200

/** Whether the placeholder may move: the system "animation scale" is not 0 (reduced motion → a still placeholder). */
fun skeletonAnimates(animatorScale: Float): Boolean = animatorScale > 0f

/**
 * Where the highlight band's centre is for [progress] 0…1 over a placeholder [width] wide: it starts one band before
 * the left edge and ends one band past the right one, so it enters and leaves smoothly. Pure.
 */
fun skeletonBandCentre(progress: Float, width: Float, band: Float): Float =
    -band + (width + 2 * band) * progress.coerceIn(0f, 1f)

/** The system animator duration scale (Settings > Developer options; 0 when animations are off). */
@Composable
fun animatorScale(): Float {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        } catch (_: Exception) {
            1f
        }
    }
}

/**
 * Loading placeholder (UI17 F): the base colour with a soft highlight sweeping across, drawn in the draw phase only
 * (the progress is read while drawing, so no recomposition per frame). One transition per placeholder, one Brush per
 * frame; with animations off it stays still. Use it only while data is really loading: a missing photo keeps its
 * placeholder without motion, so nothing pretends to load forever.
 */
@Composable
fun Modifier.moriSkeleton(shape: Shape = RectangleShape): Modifier {
    val moving = skeletonAnimates(animatorScale())
    val progress: State<Float> = if (moving) {
        rememberInfiniteTransition(label = "skeleton").animateFloat(0f, 1f,
            infiniteRepeatable(tween(SKELETON_SWEEP_MILLIS, easing = LinearEasing), RepeatMode.Restart), label = "sweep")
    } else remember { mutableFloatStateOf(0.5f) }
    return drawBehind {
        val band = size.width * 0.35f
        val brush = if (moving) {
            val centre = skeletonBandCentre(progress.value, size.width, band)
            Brush.linearGradient(listOf(SkeletonBase, SkeletonHighlight, SkeletonBase),
                start = Offset(centre - band, 0f), end = Offset(centre + band, 0f))
        } else null
        val outline = shape.createOutline(size, layoutDirection, this)
        if (brush != null) drawOutline(outline, brush) else drawOutline(outline, SkeletonBase)
    }
}
