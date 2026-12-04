package com.mori.memorymap.designsystem

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.runtime.State
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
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

private val LocalMoriAnimatorScale = compositionLocalOf<State<Float>?> { null }

private fun ContentResolver.moriAnimatorScale(): Float = runCatching {
    Settings.Global.getFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
}.getOrDefault(1f)

/** Observe the setting once for the theme, instead of querying it for each item created while scrolling. */
@Composable
internal fun ProvideMoriAnimatorScale(content: @Composable () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val scale = remember(resolver) { mutableFloatStateOf(resolver.moriAnimatorScale()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                scale.floatValue = resolver.moriAnimatorScale()
            }
        }
        val listening = runCatching {
            resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        }.isSuccess
        onDispose { if (listening) resolver.unregisterContentObserver(observer) }
    }
    CompositionLocalProvider(LocalMoriAnimatorScale provides scale, content = content)
}

@Composable
fun animatorScale(): Float {
    val scale = LocalMoriAnimatorScale.current
    if (scale != null) return scale.value
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) { resolver.moriAnimatorScale() }
}

/**
 * Loading placeholder (UI17 F): the base colour with a soft highlight sweeping across, drawn in the draw phase only
 * (the progress is read while drawing, so no recomposition per frame). One transition per placeholder, one Brush per
 * frame; with animations off it stays still. Use it only while data is really loading: a missing photo keeps its
 * placeholder without motion, so nothing pretends to load forever.
 */
@Composable
fun Modifier.moriSkeleton(shape: Shape = RectangleShape): Modifier {
    val moving = MoriGlassQuality.tier == GlassTier.Full && skeletonAnimates(animatorScale())
    val progress: State<Float> = if (moving) {
        rememberInfiniteTransition(label = "skeleton").animateFloat(0f, 1f,
            infiniteRepeatable(tween(SKELETON_SWEEP_MILLIS, easing = LinearEasing), RepeatMode.Restart), label = "sweep")
    } else remember { mutableFloatStateOf(0.5f) }
    return drawWithCache {
        val base = SkeletonBase
        val colors = listOf(base, SkeletonHighlight, base)
        val band = size.width * 0.35f
        val outline = shape.createOutline(size, layoutDirection, this)
        onDrawBehind {
            if (moving) {
                val centre = skeletonBandCentre(progress.value, size.width, band)
                drawOutline(outline, Brush.linearGradient(colors, start = Offset(centre - band, 0f), end = Offset(centre + band, 0f)))
            } else drawOutline(outline, base)
        }
    }
}
