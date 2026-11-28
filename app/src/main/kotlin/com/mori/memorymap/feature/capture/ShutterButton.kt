package com.mori.memorymap.feature.capture

import com.mori.memorymap.feature.onboarding.guideAnchor
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import com.mori.memorymap.designsystem.animatorScale
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.rememberPressHaptic
import kotlinx.coroutines.delay

/**
 * Shutter: white disc in a gold ring (owner reference). Tap: a photo (the disc sinks with a spring, the ring punches
 * out, a light runs round it while the photo is made). Hold (owner request 2026-11-11): a video while held; the shutter
 * grows, the disc becomes a red rounded square and a red ring fills over the [VIDEO_LIMIT_MILLIS]; sliding the finger
 * up zooms in ([onHoldMove] gets the distance). Self-timer: the disc shrinks and the ring empties; a tap cancels.
 * TalkBack: a double tap takes a photo; "Quay video" / "Dừng quay" record. Disabled: 55 % with its reason.
 */
@Composable
internal fun Shutter(
    enabled: Boolean,
    disabledState: String,
    busy: Boolean,
    countdown: (() -> Float)?,
    recording: Boolean,
    recorded: () -> Float,
    /** The camera just opened: the gold ring draws itself round, then the white disc springs in. */
    intro: Boolean = false,
    studioAccent: Color? = null,
    booth: BoothCountdown? = null,
    coverCountdown: Int? = null,
    diameter: Dp = ShutterSize,
    onClick: () -> Unit,
    onHoldStart: () -> Unit,
    onHoldMove: (Float) -> Unit,
    onHoldEnd: () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val haptic = rememberPressHaptic()
    val label = stringResource(R.string.capture_shutter)
    val hint = stringResource(R.string.capture_shutter_hint)
    val counting = countdown != null || booth != null
    val countingState = stringResource(R.string.capture_timer_cancel)
    val boothLabel = booth?.let {
        if (it.seconds > 0) stringResource(R.string.camera_booth_counting, it.photo, it.total, it.seconds)
        else stringResource(R.string.camera_booth_exposing, it.photo, it.total)
    }
    val recordLabel = stringResource(R.string.capture_record)
    val stopLabel = stringResource(R.string.capture_record_stop)
    val disc by animateFloatAsState(when {
        booth != null || coverCountdown != null -> if (pressed) .88f else 1f
        counting -> 0.42f
        pressed && !recording -> 0.84f
        else -> 1f
    }, spring(dampingRatio = 0.55f, stiffness = 600f), label = "shutterDisc")
    val morph by animateFloatAsState(if (recording) 1f else 0f, spring(dampingRatio = 0.62f, stiffness = 420f),
        label = "shutterRecord")
    val introPlays = intro && animatorScale() != 0f
    val drawIn = remember { Animatable(if (introPlays) 0f else 1f) }
    val discIn = remember { Animatable(if (introPlays) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (drawIn.value >= 1f) return@LaunchedEffect
        delay(SHUTTER_INTRO_DELAY_MILLIS)
        launch {
            delay(SHUTTER_RING_MILLIS * 2L / 3L)
            discIn.animateTo(1f, spring(dampingRatio = 0.48f, stiffness = 420f))
        }
        drawIn.animateTo(1f, tween(SHUTTER_RING_MILLIS, easing = MoriMotion.EmphasizedDecelerate))
    }
    val ring = remember { Animatable(0f) }
    val boothSweep = remember { Animatable(0f) }
    LaunchedEffect(booth?.photo) {
        if (booth == null) return@LaunchedEffect
        boothSweep.snapTo(1f)
        boothSweep.animateTo(0f, tween(BoothCountdownSeconds * 1_000, easing = LinearEasing))
    }
    LaunchedEffect(busy) {
        if (!busy) return@LaunchedEffect
        ring.snapTo(1f)
        ring.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 380f))
    }
    val live by rememberUpdatedState(enabled)
    val hold by rememberUpdatedState(Triple(onHoldStart, onHoldMove, onHoldEnd))
    val tapAction by rememberUpdatedState(onClick)
    Box(Modifier.size(diameter)
        .graphicsLayer {
            val grow = 1f + 0.16f * morph
            scaleX = grow
            scaleY = grow
        }
        .guideAnchor(R.string.capture_shutter, R.string.guide_camera_shutter)
        .semantics {
            contentDescription = label
            when {
                boothLabel != null -> stateDescription = boothLabel
                counting -> stateDescription = countingState
                recording -> stateDescription = stopLabel
                !enabled -> { disabled(); stateDescription = disabledState }
                else -> stateDescription = hint
            }
            onClick { if (recording) hold.third() else if (enabled || counting) { haptic(); tapAction() }; true }
            if ((enabled && !counting) || recording) customActions = listOf(CustomAccessibilityAction(if (recording) stopLabel else recordLabel) {
                if (recording) hold.third() else hold.first(); true
            })
        }
        .pointerInput(counting) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (!live && !counting) return@awaitEachGesture
                pressed = true
                var ended = false
                val up = withTimeoutOrNull(HOLD_TO_RECORD_MILLIS) { waitForUpOrCancellation().also { ended = true } }
                if (ended) {
                    pressed = false
                    if (up != null) { haptic(); tapAction() }
                    return@awaitEachGesture
                }
                if (counting || !live) {
                    waitForUpOrCancellation()
                    pressed = false
                    return@awaitEachGesture
                }
                hold.first()
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    change.consume()
                    hold.second(change.position.y - down.position.y)
                }
                pressed = false
                hold.third()
            }
        }
        .alpha(if (enabled || counting || recording) 1f else 0.55f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
            val width = 5.dp.toPx()
            val grow = 1f + 0.09f * ring.value
            val radius = (size.minDimension - width) / 2f * grow
            val arc = Size(radius * 2, radius * 2)
            val corner = Offset(center.x - radius, center.y - radius)
            val ringInk = lerp(studioAccent ?: MoriColorPrimitives.gold, Color.White.copy(alpha = 0.45f), morph)
            if (drawIn.value >= 1f) drawCircle(ringInk, radius, style = Stroke(width))
            else drawArc(ringInk, -90f, 360f * drawIn.value, false, corner, arc, style = Stroke(width, cap = StrokeCap.Round))
            if (morph > 0f) {
                // The recorded share of the limit, in red over the ring (read while drawing).
                drawArc(RecordRed.copy(alpha = morph), -90f, 360f * recorded(), false, corner, arc,
                    style = Stroke(width, cap = StrokeCap.Round))
            }
            if (countdown != null) {
                // The part still to wait, in white over the gold (read while drawing: no recomposition per frame).
                drawArc(Color.White, -90f, 360f * (1f - countdown()), false, corner, arc, style = Stroke(width, cap = StrokeCap.Round))
            }
            if (booth != null && booth.seconds > 0) {
                drawArc(Brush.sweepGradient(listOf(Color(0xFFC18C5C), Color(0xFFFDE7AD), Color(0xFFC18C5C))),
                    -90f, 360f * boothSweep.value, false, corner, arc, style = Stroke(width, cap = StrokeCap.Round))
            }
            // The disc turns into a red rounded square while recording.
            val scale = diameter / ShutterSize
            val side = lerpFloat(68.dp.toPx() * scale * disc * discIn.value, 30.dp.toPx() * scale, morph)
            val cornerRadius = lerpFloat(side / 2f, 8.dp.toPx(), morph)
            val fill = if (booth != null || coverCountdown != null) Color(0xFFFFF3E2) else lerp(Color.White, RecordRed, morph)
            drawRoundRect(fill, Offset(center.x - side / 2f, center.y - side / 2f), Size(side, side), CornerRadius(cornerRadius))
            if (morph < 1f) {
                drawRoundRect(CameraLightEdge.copy(alpha = 0.44f * (1f - morph)), Offset(center.x - side / 2f, center.y - side / 2f),
                    Size(side, side), CornerRadius(cornerRadius), style = Stroke(1.dp.toPx()))
            }
        }
        if (booth != null) BoothShutterNumber(booth, diameter / ShutterSize)
        else if (coverCountdown != null) ShutterNumber(coverCountdown, null, diameter / ShutterSize)
        if (busy && (booth == null || booth.seconds == 0)) BusyArc(diameter)
    }
}

@Composable
internal fun BoothShutterNumber(booth: BoothCountdown, scale: Float) =
    ShutterNumber(booth.seconds, "${booth.photo}/${booth.total}", scale)

@Composable
internal fun ShutterNumber(seconds: Int, progress: String?, scale: Float) {
    val density = LocalDensity.current
    val time = with(density) { (29.dp * scale).toSp() }
    val position = with(density) { (10.dp * scale).toSp() }
    Column(Modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedContent(seconds, transitionSpec = {
            (fadeIn(tween(150)) + scaleIn(MoriMotion.soft(), initialScale = .68f)) togetherWith
                (fadeOut(tween(110)) + scaleOut(tween(110), targetScale = 1.22f))
        }, label = "boothCountdown") { seconds ->
            Text(if (seconds > 0) seconds.toString() else "•", color = Color(0xFF643D29),
                style = TextStyle(fontSize = time, lineHeight = time, fontWeight = FontWeight.Bold))
        }
        if (progress != null) Text(progress, color = Color(0xFF78533D),
            style = TextStyle(fontSize = position, fontWeight = FontWeight.SemiBold))
    }
}

private const val SHUTTER_INTRO_DELAY_MILLIS = 260L
private const val SHUTTER_RING_MILLIS = 560

/** How long the shutter is held before it records instead of taking a photo. */
private const val HOLD_TO_RECORD_MILLIS = 320L

/** The recording red (iOS-like convention; inferred, awaiting approval: Figma's video frames do not give one). */
internal val RecordRed = Color(0xFFF2364B)

private fun lerpFloat(a: Float, b: Float, t: Float) = a + (b - a) * t

/** A short light running round the ring while the photo is being made (only then: it ends with the capture). */
@Composable
private fun BusyArc(size: Dp) {
    val spin by rememberInfiniteTransition(label = "busy").animateFloat(0f, 360f,
        infiniteRepeatable(tween(820, easing = LinearEasing), RepeatMode.Restart), label = "busySpin")
    Canvas(Modifier.size(size).clearAndSetSemantics { }.graphicsLayer { rotationZ = spin }) {
        val width = 5.dp.toPx()
        val radius = (this.size.minDimension - width) / 2f
        drawArc(Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.95f))), 0f, 110f, false,
            Offset(center.x - radius, center.y - radius), Size(radius * 2, radius * 2), style = Stroke(width, cap = StrokeCap.Round))
    }
}
