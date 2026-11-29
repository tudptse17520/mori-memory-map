package com.mori.memorymap.designsystem

import kotlinx.coroutines.delay
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** How a streak flame is burning. */
enum class FlameMode {
    /** Nothing today and no run going: a cold outline. */
    Out,

    /** A run is going but today is still open: a small, unsteady flame. */
    Low,

    /** Today is done: full flame. */
    Lit,

    /** A milestone day: full flame with a pulsing halo and more sparks. */
    Blazing,
}

/** The unlit flame, the same for every palette. */
private object ColdFlame {
    val light get() = themed(Color(0xFFD9CFCB), Color(0xFF5A504C))
    val line get() = themed(Color(0xFFB7ABA6), Color(0xFF80746F))
}

private const val FRAME_MILLIS = 33L
private const val IGNITE_MILLIS = 1_250

/** Sideways lean of the tip at time [t] seconds, about -1…1. Sums of unrelated sines never visibly repeat. Pure. */
internal fun flameSway(t: Float, seed: Float): Float =
    (sin(t * 5.3f + seed) * 0.55f + sin(t * 8.9f + seed * 2.1f) * 0.3f + sin(t * 13.7f + seed * 0.6f) * 0.15f)

/** How much taller than its rest height the flame is at [t] seconds, about 0.9…1.1. Pure. */
internal fun flameStretch(t: Float, seed: Float): Float =
    1f + sin(t * 7.1f + seed * 1.3f) * 0.06f + sin(t * 11.3f + seed) * 0.04f

/**
 * The flame's size through the lighting ([progress] 0…1): nothing while the spark rises, then a jump past full size
 * that settles. Pure.
 */
internal fun igniteScale(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    if (p < 0.18f) return 0f
    val grow = ((p - 0.18f) / 0.42f).coerceAtMost(1f)
    val settle = ((p - 0.6f) / 0.4f).coerceIn(0f, 1f)
    return grow * grow * (3f - 2f * grow) * 1.22f - 0.22f * settle
}

/**
 * Whether a flame keeps the shared beat going: it flickers, animations are on, it is not out, and its screen is started.
 * A kept tab hidden behind another is only CREATED, as is an app in the background: a beat there redrew the whole
 * window 30 times a second, glass included, while nothing visible moved (UI21: 150 frames in 5 s on idle tabs). Pure.
 */
internal fun flameBeats(mode: FlameMode, moving: Boolean, flicker: Boolean, lifecycle: Lifecycle.State): Boolean =
    moving && flicker && mode != FlameMode.Out && lifecycle.isAtLeast(Lifecycle.State.STARTED)

/**
 * The beat every flame on screen shares (smoothness: one redraw for all of them, about 30 times a second). Each running
 * flame nudges it; the time is rounded to the beat, so flames ticking together write the same value and cause one frame.
 */
private object FlameBeat {
    var seconds by mutableFloatStateOf(0f)

    fun tick() {
        val now = System.nanoTime() / 1_000_000L
        seconds = ((now / FRAME_MILLIS * FRAME_MILLIS) % 3_600_000L) / 1000f
    }
}

/**
 * The streak flame, drawn and animated in the draw phase only (no recomposition per frame, about 30 fps). When [ignite]
 * turns true it plays the lighting once (a spark rises, the flame jumps up past full size and settles, a ring and
 * sparks burst out) and calls [onIgnited]. [palette] colours it (one per milestone). With system animations off the flame
 * stands still and the lighting is skipped.
 */
@Composable
fun MoriFlame(mode: FlameMode, size: Dp, modifier: Modifier = Modifier, ignite: Boolean = false, seed: Float = 0f,
    igniteDelayMillis: Int = 0, palette: FlamePalette = FlameTier.Ember.palette, flicker: Boolean = true,
    legend: FlameLegend = LocalFlameLegend.current, onIgnited: () -> Unit = {}) {
    val moving = animatorScale() != 0f
    val lighting = remember { Animatable(if (ignite && moving) 0f else 1f) }
    val done by rememberUpdatedState(onIgnited)
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val beats = flameBeats(mode, moving, flicker, lifecycle)
    LaunchedEffect(beats) {
        if (!beats) return@LaunchedEffect
        // A timer, not a frame callback: nothing wakes between beats.
        while (true) {
            FlameBeat.tick()
            delay(FRAME_MILLIS)
        }
    }
    LaunchedEffect(ignite, moving) {
        if (!ignite) return@LaunchedEffect
        if (moving) {
            lighting.snapTo(0f)
            lighting.animateTo(1f, tween(IGNITE_MILLIS, igniteDelayMillis, LinearEasing))
        }
        done()
    }
    Box(modifier.size(size)) {
        // Its own layer: a beat re-records this canvas only, not the card or the screen around it.
        Canvas(Modifier.size(size).graphicsLayer()) {
            // A still flame never reads the beat, so it is not redrawn when the others flicker.
            val t = if (flicker) FlameBeat.seconds else seed
            val p = lighting.value
            // A legendary flame (Mori+) wears its own colours and draws its own shapes around the flame.
            val colours = (legend.palette ?: palette).at(t)
            val lit = mode != FlameMode.Out && p >= 0.4f
            val small = this.size.minDimension < 40f * density
            drawHalo(mode, t, seed, p, colours)
            if (lit) drawLegendBehind(legend, t, colours, small)
            drawFlame(mode, t, seed, p, moving, colours)
            if (lit) drawLegendFront(legend, t, colours, small)
            if (mode == FlameMode.Lit || mode == FlameMode.Blazing) drawSparks(t, seed, if (mode == FlameMode.Blazing) 8 else 4, moving, colours)
            if (p < 1f) drawLighting(p, colours)
        }
    }
}

private fun DrawScope.drawHalo(mode: FlameMode, t: Float, seed: Float, lighting: Float, c: FlamePalette) {
    val strength = when (mode) {
        FlameMode.Out -> return
        FlameMode.Low -> 0.16f
        FlameMode.Lit -> 0.3f
        FlameMode.Blazing -> 0.42f + sin(t * 3.1f + seed) * 0.1f
    } * lighting.coerceIn(0f, 1f)
    val center = Offset(size.width / 2f, size.height * 0.62f)
    drawCircle(Brush.radialGradient(listOf(c.halo.copy(alpha = strength), c.halo.copy(alpha = 0f)),
        center, size.minDimension * 0.62f), size.minDimension * 0.62f, center)
}

private fun DrawScope.drawFlame(mode: FlameMode, t: Float, seed: Float, lighting: Float, moving: Boolean, c: FlamePalette) {
    val w = size.width
    val h = size.height
    if (mode == FlameMode.Out) {
        val outline = flamePath(w, h, 0f, 1f, 0.78f, 0f)
        drawPath(outline, ColdFlame.light)
        drawPath(outline, ColdFlame.line, style = Stroke(width = w * 0.05f))
        return
    }
    // The cold outline shows until the flame has caught, so a lighting starts from something visibly unlit.
    if (lighting < 0.4f) {
        val outline = flamePath(w, h, 0f, 1f, 0.78f, 0f)
        val fade = 1f - lighting / 0.4f
        drawPath(outline, ColdFlame.light.copy(alpha = fade))
        drawPath(outline, ColdFlame.line.copy(alpha = fade), style = Stroke(width = w * 0.05f))
    }
    val rest = if (mode == FlameMode.Low) 0.62f else 1f
    val unsteady = if (mode == FlameMode.Low) 1.6f else 1f
    val scale = rest * igniteScale(lighting)
    if (scale <= 0f) return
    val sway = if (moving) flameSway(t, seed) * unsteady else 0f
    val stretch = if (moving) flameStretch(t, seed) else 1f
    drawPath(flamePath(w, h, sway * 0.09f, stretch, scale, 0f), Brush.verticalGradient(
        0f to c.tip, 0.5f to c.body, 1f to c.base, startY = h * 0.08f, endY = h * 0.94f))
    val innerSway = if (moving) flameSway(t * 1.3f, seed + 2f) else 0f
    drawPath(flamePath(w, h, innerSway * 0.07f, stretch, scale * 0.6f, h * 0.012f, tongue = false), Brush.verticalGradient(
        0f to c.coreTop, 1f to c.coreBase, startY = h * 0.36f, endY = h * 0.94f))
}

/**
 * A flame standing on the bottom of the box: a belly, a main tip that curves with [lean], and with [tongue] a smaller
 * lick on its left. [stretch] sets the height, [scale] the whole flame around the base. All points are fractions of the
 * half width (x) and of the height (y, 0 at the base).
 */
private fun flamePath(w: Float, h: Float, lean: Float, stretch: Float, scale: Float, lift: Float, tongue: Boolean = true): Path {
    val cx = w / 2f
    val base = h * 0.94f - lift
    val height = h * 0.86f * scale * stretch
    val half = w * 0.42f * scale
    val shift = lean * w
    fun x(u: Float) = cx + u * half
    fun y(v: Float) = base - v * height
    return Path().apply {
        moveTo(x(0.04f) + shift * 1.3f, y(1f))
        cubicTo(x(0.22f) + shift * 0.8f, y(0.8f), x(0.46f), y(0.72f), x(0.66f), y(0.5f))
        cubicTo(x(0.88f), y(0.27f), x(0.68f), y(0f), x(0f), y(0f))
        cubicTo(x(-0.68f), y(0f), x(-0.9f), y(0.26f), x(-0.72f), y(0.47f))
        if (tongue) {
            cubicTo(x(-0.64f), y(0.56f), x(-0.6f), y(0.64f), x(-0.56f) - shift * 0.5f, y(0.8f))
            cubicTo(x(-0.44f), y(0.68f), x(-0.32f), y(0.6f), x(-0.2f), y(0.63f))
            cubicTo(x(-0.14f), y(0.74f), x(-0.08f) + shift * 0.8f, y(0.88f), x(0.04f) + shift * 1.3f, y(1f))
        } else {
            cubicTo(x(-0.56f), y(0.66f), x(-0.2f) + shift * 0.8f, y(0.84f), x(0.04f) + shift * 1.3f, y(1f))
        }
        close()
    }
}

/** Embers that leave the flame and fade as they climb; each follows its own phase. */
private fun DrawScope.drawSparks(t: Float, seed: Float, count: Int, moving: Boolean, c: FlamePalette) {
    if (!moving || size.minDimension < 28f * density) return
    for (i in 0 until count) {
        val rate = 0.42f + i * 0.07f
        val life = ((t * rate + i * 0.37f + seed) % 1f)
        val drift = sin(life * 6f + i * 1.9f) * size.width * 0.14f
        val x = size.width / 2f + drift + (i - count / 2f) * size.width * 0.03f
        val y = size.height * (0.6f - life * 0.58f)
        val alpha = (1f - life) * (life * 6f).coerceAtMost(1f)
        drawCircle(c.spark.copy(alpha = alpha * 0.9f), size.minDimension * (0.024f - life * 0.012f), Offset(x, y))
    }
}

/** The spark that rises before the flame catches, then the ring and sparks that burst when it does. */
private fun DrawScope.drawLighting(p: Float, c: FlamePalette) {
    val cx = size.width / 2f
    val base = size.height * 0.94f
    if (p < 0.22f) {
        val rise = p / 0.22f
        drawCircle(c.coreTop, size.minDimension * 0.05f, Offset(cx, base - rise * size.height * 0.26f),
            blendMode = BlendMode.SrcOver)
        return
    }
    val burst = ((p - 0.22f) / 0.78f).coerceIn(0f, 1f)
    val center = Offset(cx, size.height * 0.6f)
    drawCircle(c.spark.copy(alpha = (1f - burst) * 0.75f), size.minDimension * (0.2f + burst * 0.42f), center,
        style = Stroke(width = size.minDimension * 0.035f * (1f - burst * 0.7f)))
    for (i in 0 until 10) {
        val angle = i * 2f * PI.toFloat() / 10f + 0.3f
        val reach = size.minDimension * (0.16f + burst * 0.44f)
        drawCircle(c.spark.copy(alpha = 1f - burst), size.minDimension * 0.022f * (1f - burst * 0.5f),
            Offset(center.x + cos(angle) * reach, center.y + sin(angle) * reach))
    }
}
