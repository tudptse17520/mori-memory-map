package com.mori.memorymap.feature.capture

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How the lens answered a tap. */
internal enum class FocusPhase { Searching, Focused, Missed }

/**
 * Everything the viewfinder animates (owner request 2026-11-11). Values are read only while drawing or in a layer, so
 * a moving ring or iris never recomposes the screen, and every animation ends: an untouched viewfinder draws nothing
 * of its own (smoothness first).
 */
@Stable
internal class ViewfinderFx {
    /** The focus ring's centre in px of the card, or null when no ring is shown. */
    var focusAt by mutableStateOf<Offset?>(null)
        private set
    var locked by mutableStateOf(false)
        private set
    var phase by mutableStateOf(FocusPhase.Searching)
        private set
    val arrive = Animatable(0f)
    val pulse = Animatable(0f)
    val ringAlpha = Animatable(0f)
    var sunTrack by mutableFloatStateOf(0f)
    var exposure by mutableFloatStateOf(0f)

    /** A dark cover over the frames (1 = opaque) and the iris opening in it (0 = closed, 1 = fully open). */
    val cover = Animatable(1f)
    val iris = Animatable(0f)
    val grid = Animatable(1f)
    val punch = Animatable(0f)
    val turn = Animatable(0f)
    val bubble = Animatable(0f)
    var bubbleRatio by mutableFloatStateOf(1f)

    /** Bumped by a pinch: the zoom wheel opens and follows it. */
    var flipping = false
    private var serial = 0
    private var ringJob: Job? = null
    private var bubbleJob: Job? = null

    /** A new ring at [at]: it lands large and settles; returns its serial so a late answer for an old one is ignored. */
    fun showFocus(scope: CoroutineScope, at: Offset, lock: Boolean): Int {
        ringJob?.cancel()
        focusAt = at
        locked = lock
        phase = FocusPhase.Searching
        ringJob = scope.launch {
            ringAlpha.snapTo(1f)
            pulse.snapTo(0f)
            arrive.snapTo(0f)
            arrive.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 480f))
        }
        return ++serial
    }

    fun focusResult(scope: CoroutineScope, id: Int, ok: Boolean, view: View) {
        if (id != serial || focusAt == null) return
        phase = if (ok) FocusPhase.Focused else FocusPhase.Missed
        if (ok) view.performHapticFeedback(confirmHaptic())
        scope.launch { pulse.snapTo(1f); pulse.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 520f)) }
        rest(scope)
    }

    /** The ring stays bright while used, dims after a moment, and leaves when the camera returns to continuous focus. */
    fun rest(scope: CoroutineScope) {
        val id = serial
        ringJob?.cancel()
        ringJob = scope.launch {
            ringAlpha.snapTo(1f)
            if (arrive.value < 1f) launch { arrive.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 480f)) }
            delay(RING_BRIGHT_MILLIS)
            ringAlpha.animateTo(0.5f, tween(380))
            if (locked) return@launch
            delay(FOCUS_HOLD_SECONDS * 1000 - RING_BRIGHT_MILLIS - 380)
            ringAlpha.animateTo(0f, tween(320))
            if (id == serial) clearFocus()
        }
    }

    fun clearFocus() {
        ringJob?.cancel()
        focusAt = null
        locked = false
        sunTrack = 0f
    }

    /** The zoom bubble shows the live ratio while pinching and fades a moment after the fingers lift. */
    fun showBubble(scope: CoroutineScope, ratio: Float, lifted: Boolean) {
        bubbleRatio = ratio
        bubbleJob?.cancel()
        bubbleJob = scope.launch {
            if (lifted) {
                delay(520)
                bubble.animateTo(0f, tween(260))
            } else if (bubble.value < 1f) bubble.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 700f))
        }
    }

    /** The shutter's punch: an aperture blinks in from the edges and springs open while the flash fires. */
    fun punch(scope: CoroutineScope) {
        scope.launch { punch.snapTo(1f); punch.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 420f)) }
    }

    /** The thirds grid passes over the card while it changes shape. */
    fun ratioChanged(scope: CoroutineScope) {
        scope.launch { grid.snapTo(0f); grid.animateTo(1f, tween(GRID_MILLIS, easing = LinearEasing)) }
    }

    /** Opens the iris over fresh frames (the camera opening, returning, or a flip settling). */
    suspend fun openIris() {
        iris.snapTo(0f)
        iris.animateTo(1f, tween(IRIS_MILLIS, easing = MoriMotion.EmphasizedDecelerate))
        cover.snapTo(0f)
        iris.snapTo(0f)
    }

    private companion object {
        const val RING_BRIGHT_MILLIS = 1_500L
        const val GRID_MILLIS = 900
        const val IRIS_MILLIS = 460
    }
}

private fun confirmHaptic() =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY

/**
 * What the viewfinder draws above the frames: the cover and its iris, the thirds grid during a ratio change, the focus
 * ring with the exposure sun beside it. One canvas; it reads its animations only while drawing.
 */
@Composable
internal fun ViewfinderOverlay(fx: ViewfinderFx, hasExposure: Boolean) {
    Canvas(Modifier.fillMaxSize().graphicsLayer().clearAndSetSemantics { }) {
        drawGrid(gridAlpha(fx.grid.value))
        val at = fx.focusAt
        if (at != null && fx.ringAlpha.value > 0f) drawFocusRing(fx, at, hasExposure)
        drawCover(fx.cover.value, fx.iris.value)
        drawLens(fx.cover.value, fx.turn.value)
        drawBlink(fx.punch.value)
    }
}

private val Gold get() = MoriColorPrimitives.gold
private val CoverInk get() = MoriColorPrimitives.cameraText

private fun DrawScope.drawCover(alpha: Float, iris: Float) {
    if (alpha <= 0f) return
    val radius = hypot(size.width, size.height) / 2f * iris
    val draw: DrawScope.() -> Unit = {
        drawRect(CoverInk, alpha = alpha)
        // A warm glow at the centre, the lens about to open.
        drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = 0.22f * alpha), Color.Transparent), center,
            size.minDimension * 0.6f), size.minDimension * 0.6f, center)
    }
    if (radius <= 0f) draw() else {
        val hole = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, radius)) }
        clipPath(hole, ClipOp.Difference) { draw() }
        // The iris' edge: a thin gold ring that thins out as it opens.
        drawCircle(Gold.copy(alpha = alpha * (1f - iris)), radius, center, style = Stroke(3.dp.toPx()))
    }
}

/** While the camera flips: a lens on the cover turns over (it narrows to its edge and opens on the other side). */
private fun DrawScope.drawLens(cover: Float, turn: Float) {
    if (cover <= 0f || turn <= 0f || turn >= 180f) return
    val squeeze = abs(cos(turn * PI.toFloat() / 180f)).coerceAtLeast(0.04f)
    val radius = 30.dp.toPx()
    withTransform({ scale(squeeze, 1f, center) }) {
        drawCircle(Gold.copy(alpha = cover), radius, center, style = Stroke(2.dp.toPx()))
        drawCircle(Gold.copy(alpha = 0.35f * cover), radius * 0.55f, center, style = Stroke(1.4.dp.toPx()))
        drawCircle(Color.White.copy(alpha = 0.8f * cover), radius * 0.16f, Offset(center.x - radius * 0.22f, center.y - radius * 0.22f))
    }
}

/** The shutter's blink: a dark aperture closes in from the card's edges and opens again with the punch. */
private fun DrawScope.drawBlink(punch: Float) {
    if (punch <= 0.001f) return
    val band = size.minDimension * 0.16f * punch
    drawRect(Color.Black.copy(alpha = 0.5f * punch), topLeft = Offset(band / 2f, band / 2f),
        size = Size(size.width - band, size.height - band), style = Stroke(band))
}

private fun DrawScope.drawGrid(alpha: Float) {
    if (alpha <= 0f) return
    val ink = Color.White.copy(alpha = 0.42f * alpha)
    val stroke = 1.dp.toPx()
    for (i in 1..2) {
        val x = size.width * i / 3f
        val y = size.height * i / 3f
        drawLine(ink, Offset(x, 0f), Offset(x, size.height), stroke)
        drawLine(ink, Offset(0f, y), Offset(size.width, y), stroke)
    }
}

private fun DrawScope.drawFocusRing(fx: ViewfinderFx, at: Offset, hasExposure: Boolean) {
    val alpha = fx.ringAlpha.value
    val side = 76.dp.toPx()
    // Lands at 1.45× and settles; a focus confirmation squeezes it briefly.
    val scale = (1.45f - 0.45f * fx.arrive.value) * (1f - 0.1f * fx.pulse.value)
    val half = side * scale / 2f
    val ink = when (fx.phase) {
        FocusPhase.Missed -> Color.White.copy(alpha = 0.75f * alpha)
        else -> Gold.copy(alpha = alpha)
    }
    val topLeft = Offset(at.x - half, at.y - half)
    val corner = CornerRadius(18.dp.toPx() * scale)
    if (fx.phase == FocusPhase.Focused && fx.pulse.value > 0f) {
        drawRoundRect(Gold.copy(alpha = 0.2f * fx.pulse.value * alpha), topLeft, Size(half * 2, half * 2), corner)
    }
    drawRoundRect(ink, topLeft, Size(half * 2, half * 2), corner, style = Stroke(1.6.dp.toPx()))
    // A short tick in the middle of each side, pointing in.
    val tick = 6.dp.toPx()
    val stroke = 1.6.dp.toPx()
    drawLine(ink, Offset(at.x, at.y - half), Offset(at.x, at.y - half + tick), stroke)
    drawLine(ink, Offset(at.x, at.y + half), Offset(at.x, at.y + half - tick), stroke)
    drawLine(ink, Offset(at.x - half, at.y), Offset(at.x - half + tick, at.y), stroke)
    drawLine(ink, Offset(at.x + half, at.y), Offset(at.x + half - tick, at.y), stroke)
    if (fx.locked) drawLockMark(ink, Offset(at.x, at.y - half - 14.dp.toPx()))
    if (hasExposure) drawSun(fx, at, half, alpha)
}

/** A small padlock above a locked ring (the "AE/AF" lock); its name is read out by the screen. */
private fun DrawScope.drawLockMark(ink: Color, centre: Offset) {
    val w = 10.dp.toPx()
    val h = 8.dp.toPx()
    drawRoundRect(ink, Offset(centre.x - w / 2, centre.y - h / 2), Size(w, h), CornerRadius(2.dp.toPx()))
    drawArc(ink, 180f, 180f, false, Offset(centre.x - w * 0.32f, centre.y - h / 2 - w * 0.5f), Size(w * 0.64f, w * 0.64f),
        style = Stroke(1.6.dp.toPx()))
}

/** The exposure sun beside the ring, on a track that shows while it is dragged; brighter is higher. */
private fun DrawScope.drawSun(fx: ViewfinderFx, at: Offset, half: Float, alpha: Float) {
    val gap = 18.dp.toPx()
    val x = if (at.x + half + gap + 12.dp.toPx() < size.width) at.x + half + gap else at.x - half - gap
    val reach = 64.dp.toPx()
    val y = at.y - fx.exposure * reach
    val track = fx.sunTrack * alpha
    if (track > 0f) {
        val stroke = 1.2.dp.toPx()
        val clear = 11.dp.toPx()
        val ink = Gold.copy(alpha = 0.7f * track)
        if (y - clear > at.y - reach) drawLine(ink, Offset(x, at.y - reach), Offset(x, y - clear), stroke)
        if (y + clear < at.y + reach) drawLine(ink, Offset(x, y + clear), Offset(x, at.y + reach), stroke)
    }
    val sun = Gold.copy(alpha = alpha)
    drawCircle(sun, 4.5.dp.toPx(), Offset(x, y))
    val inner = 7.dp.toPx()
    val outer = 9.5.dp.toPx()
    for (i in 0 until 8) {
        val a = i * PI.toFloat() / 4f
        drawLine(sun, Offset(x + cos(a) * inner, y + sin(a) * inner), Offset(x + cos(a) * outer, y + sin(a) * outer),
            1.4.dp.toPx())
    }
}

/** The live zoom ratio in the middle of the card while pinching. */
@Composable
internal fun ZoomBubble(fx: ViewfinderFx, modifier: Modifier) {
    Box(modifier.graphicsLayer {
        val shown = fx.bubble.value
        alpha = shown
        val s = 0.8f + 0.2f * shown
        scaleX = s
        scaleY = s
    }.clearAndSetSemantics { }) {
        CameraSurfaceBox(CameraSurface.Dark, CircleShape) {
            Text(zoomBubbleLabel(fx.bubbleRatio), Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                color = Color.White, style = MoriTypography.button.copy(fontWeight = FontWeight.SemiBold))
        }
    }
}

/**
 * The self-timer's count in the middle of the card: each number lands large and fades as the next one comes, with a
 * tick the hand can feel. Read out politely for screen readers.
 */
@Composable
internal fun CountdownNumber(seconds: Int, modifier: Modifier) {
    if (seconds <= 0) return
    key(seconds) {
        val beat = remember { Animatable(0f) }
        LaunchedEffect(Unit) { beat.animateTo(1f, tween(980, easing = LinearEasing)) }
        Text(seconds.toString(), modifier.semantics { liveRegion = LiveRegionMode.Polite }.graphicsLayer {
            val t = beat.value
            val land = (t / 0.22f).coerceAtMost(1f)
            val s = 1.7f - 0.7f * (1f - (1f - land) * (1f - land))
            scaleX = s
            scaleY = s
            alpha = if (t < 0.7f) land else (1f - t) / 0.3f
        }, color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.Light,
            style = MoriTypography.title.copy(shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 4f), 18f)))
    }
}
