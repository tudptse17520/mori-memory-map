package com.mori.memorymap.designsystem

import kotlinx.coroutines.delay
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Collections
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** How an element arrives (owner request 2026-11-11: every screen gets its own entrance). */
enum class EntranceStyle {
    /** Rises a little and fades in: text, fields, rows. */
    Rise,

    /** Springs up from smaller: badges, icons, avatars. */
    Pop,

    /** Falls into place from above with a slight tilt, like a print dropped on a table: photos, headers. */
    Drop,

    /** Slides in from the end side: chips and side controls. */
    Slide,
}

/** Where one element is at a moment of its entrance. */
@Immutable
data class EntrancePose(val alpha: Float, val dxDp: Float, val dyDp: Float, val scale: Float, val rotation: Float) {
    companion object {
        val Rest = EntrancePose(1f, 0f, 0f, 1f, 0f)
    }
}

/** Timing of a host's entrance: the first element starts at [FIRST_MILLIS], each next one [STEP_MILLIS] later. */
object MoriEntrance {
    const val FIRST_MILLIS = 60
    const val STEP_MILLIS = 55
    const val MAX_STEPS = 9
    const val MILLIS = 520

    /** When the last possible element has settled; the host's clock stops there. */
    const val END_MILLIS = FIRST_MILLIS + MAX_STEPS * STEP_MILLIS + MILLIS
}

/** When element [order] starts: in order, never later than [MoriEntrance.MAX_STEPS] steps, so long screens are not slow. */
fun entranceDelayMillis(order: Int): Int = MoriEntrance.FIRST_MILLIS + order.coerceIn(0, MoriEntrance.MAX_STEPS) * MoriEntrance.STEP_MILLIS

private fun easeOutCubic(t: Float) = 1f - (1f - t).pow(3)
private fun easeOutBack(t: Float): Float {
    val u = t - 1f
    return 1f + 2.4f * u * u * u + 1.4f * u * u
}

/** Element [order] in [style], [elapsed] ms after its host appeared. Pure, so the motion is testable. */
fun entrancePose(style: EntranceStyle, elapsed: Float, order: Int): EntrancePose {
    val t = ((elapsed - entranceDelayMillis(order)) / MoriEntrance.MILLIS).coerceIn(0f, 1f)
    if (t >= 1f) return EntrancePose.Rest
    val soft = easeOutCubic(t)
    val spring = easeOutBack(t)
    val alpha = (t * 2.2f).coerceAtMost(1f)
    return when (style) {
        EntranceStyle.Rise -> EntrancePose(alpha, 0f, (1f - soft) * 22f, 0.97f + 0.03f * soft, 0f)
        EntranceStyle.Pop -> EntrancePose(alpha, 0f, 0f, 0.55f + 0.45f * spring, 0f)
        EntranceStyle.Drop -> EntrancePose(alpha, 0f, -(1f - soft) * 34f, 1.06f - 0.06f * soft, (1f - soft) * -6f)
        EntranceStyle.Slide -> EntrancePose(alpha, (1f - soft) * 36f, 0f, 1f, 0f)
    }
}

/** The clock of one screen's entrance, read only in the layer phase; [next] hands out orders in composition order. */
class EntranceClock internal constructor(start: Float) {
    var millis by mutableFloatStateOf(start)
        internal set
    private var count = 0
    internal fun next(): Int = count++
}

val LocalEntrance = staticCompositionLocalOf<EntranceClock?> { null }

/** Screens that already played their entrance in this run: tabs play it once, not on every return. */
private val played: MutableSet<String> = Collections.synchronizedSet(HashSet())

/**
 * Plays the entrance of everything inside that uses [moriEntrance]. With [once] the entrance plays the first time that
 * screen is shown in this run only; [play] false shows everything at once, and [delayMillis] holds the first element
 * back (the camera's controls wait for its opening circle). With system animations off everything is simply there.
 */
@Composable
fun MoriEntranceHost(once: String? = null, play: Boolean = true, delayMillis: Int = 0, content: @Composable () -> Unit) {
    val moving = animatorScale() != 0f && play
    val clock = remember {
        EntranceClock(if (!moving || (once != null && once in played)) MoriEntrance.END_MILLIS.toFloat() else -delayMillis.toFloat())
    }
    // A main tab built in advance, hidden (KeptTabs), keeps its entrance for the moment it is first shown.
    val shown = tabShown()
    LaunchedEffect(clock, shown) {
        if (clock.millis >= MoriEntrance.END_MILLIS || !shown) return@LaunchedEffect
        once?.let(played::add)
        val start = withFrameMillis { it }
        while (clock.millis < MoriEntrance.END_MILLIS) withFrameMillis { now -> clock.millis = (now - start - delayMillis).toFloat() }
    }
    CompositionLocalProvider(LocalEntrance provides clock, content = content)
}

/**
 * This element's entrance inside the nearest [MoriEntranceHost] (nothing outside one). [order] null takes the next place
 * in the order the screen composes its elements; [fade] false moves it in without fading. Drawn in the layer only:
 * no relayout, no recomposition per frame.
 */
@Composable
fun Modifier.moriEntrance(style: EntranceStyle = EntranceStyle.Rise, order: Int? = null, fade: Boolean = true): Modifier {
    val clock = LocalEntrance.current ?: return this
    val place = remember(clock) { order ?: clock.next() }
    return graphicsLayer {
        val pose = entrancePose(style, clock.millis, place)
        // [fade] false: always fully drawn, waiting in its starting pose, then moving into place. A part-transparent
        // glass control with shadows is redrawn through an offscreen buffer every frame, and one hidden until its turn
        // pays its first drawing (shadows, text) in the middle of the motion (both measured on the camera's opening).
        alpha = if (fade) pose.alpha else 1f
        translationX = pose.dxDp * density
        translationY = pose.dyDp * density
        scaleX = pose.scale
        scaleY = pose.scale
        rotationZ = pose.rotation
    }
}

/** A child with its own entrance, for components that take no modifier. */
@Composable
fun MoriEnter(style: EntranceStyle = EntranceStyle.Rise, content: @Composable () -> Unit) {
    Box(Modifier.moriEntrance(style)) { content() }
}

/** A gentle idle drift for illustrations: up and down by [amplitude] and a degree of sway, out of phase per [seed]. */
@Composable
fun Modifier.moriFloat(seed: Float, amplitude: Dp = 4.dp): Modifier {
    if (animatorScale() == 0f) return this
    val drift = remember { Animatable(0f) }
    // Two slow breaths after the screen appears, then it rests: a still screen draws nothing (smoothness, battery).
    LaunchedEffect(Unit) { drift.animateTo(FLOAT_BREATHS * 2f * PI.toFloat(), tween(FLOAT_BREATHS * FLOAT_PERIOD_MILLIS, easing = LinearEasing)) }
    // Moved while drawing only: the element's place in the layout and in the accessibility tree stays still, so screen
    // readers are not told about a change on every frame (a layer translation reported the bounds as moving).
    return drawWithContent {
        val time = drift.value // read while drawing: the drift never recomposes the screen
        val lift = sin(time + seed) * amplitude.toPx()
        withTransform({
            translate(top = lift)
            rotate(sin(time * 2f + seed * 1.7f) * 0.6f)
        }) { this@drawWithContent.drawContent() }
    }
}

private const val FLOAT_PERIOD_MILLIS = 5_200
private const val FLOAT_BREATHS = 2
private const val GLINT_PERIOD_MILLIS = 3_200
private const val GLINT_SWEEP_SHARE = 0.32f
private const val GLINT_PASSES = 3

/** Where the glint is across a control at [phase] (0…1 of its period): it sweeps once, then rests until the next. Pure. */
fun glintCentre(phase: Float, width: Float, band: Float): Float? {
    if (phase > GLINT_SWEEP_SHARE) return null
    val t = phase / GLINT_SWEEP_SHARE
    return -band + (width + 2 * band) * t
}

/** A soft light passing over a main action now and then (the last onboarding page, sign-in), inside its [radius]. */
@Composable
fun Modifier.moriGlint(radius: Dp, enabled: Boolean = true): Modifier {
    if (!enabled || animatorScale() == 0f) return this
    val sweep = remember { Animatable(1f) }
    // A few passes, each a short sweep followed by a rest in which nothing is drawn; then the action stays still.
    LaunchedEffect(Unit) {
        repeat(GLINT_PASSES) {
            delay((GLINT_PERIOD_MILLIS * (1f - GLINT_SWEEP_SHARE)).toLong())
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween((GLINT_PERIOD_MILLIS * GLINT_SWEEP_SHARE).toInt(), easing = LinearEasing))
        }
    }
    // The control keeps its own layer under the glint, so each frame of a pass redraws only the light, never the glass
    // or text beneath it (owner 2026-11-13: smooth over live glass).
    return drawWithContent {
        drawContent()
        val band = size.width * 0.28f
        val centre = glintCentre(sweep.value * GLINT_SWEEP_SHARE, size.width, band)?.takeIf { sweep.value < 1f } ?: return@drawWithContent
        drawRoundRect(Brush.linearGradient(listOf(Color.Transparent, GlintColour, Color.Transparent),
            start = Offset(centre - band, 0f), end = Offset(centre + band, size.height)), cornerRadius = CornerRadius(radius.toPx()))
    }.graphicsLayer()
}

private val GlintColour = Color.White.copy(alpha = 0.42f)
