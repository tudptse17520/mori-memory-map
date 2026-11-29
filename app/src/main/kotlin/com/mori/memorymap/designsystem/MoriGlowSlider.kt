package com.mori.memorymap.designsystem

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** How often a dragged slider tells its caller (the thumb itself moves every frame). */
private const val SEND_MILLIS = 120L

/** Where [value] sits in [range], 0..1. Pure. */
fun sliderFraction(value: Float, range: ClosedFloatingPointRange<Float>): Float =
    if (range.endInclusive == range.start) 0f else ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)

/** The colour of a track made of [colours] at [fraction] (evenly spaced stops). Pure. */
fun colourAlong(colours: List<Color>, fraction: Float): Color {
    if (colours.size == 1) return colours[0]
    val x = fraction.coerceIn(0f, 1f) * (colours.size - 1)
    val i = x.toInt().coerceAtMost(colours.size - 2)
    return lerp(colours[i], colours[i + 1], x - i)
}

/**
 * A slider that shows what it does (owner 2026-11-17: a more beautiful, eye-catching slider): a thick rounded track
 * painted with what the value means ([track]: a rainbow for hue, grey to vivid for colour strength...), a glass thumb
 * filled with the colour under it that springs larger while held and floats the value ([label]) above, and a soft tick
 * in the hand at the middle and the ends. Drawn in one Canvas: nothing recomposes while dragging. Accessible as a
 * range (TalkBack can set it).
 */
@Composable
fun MoriGlowSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    track: List<Color>,
    name: String,
    label: (Float) -> String,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: () -> Unit = {},
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val press = remember { Animatable(0f) }
    val measurer = rememberTextMeasurer()
    // The thumb follows the finger every frame from its own value; the caller hears at most every [SEND_MILLIS] while
    // dragging (a map repainted on every step stuttered: 25 % janky frames on the Samsung) and once more on release.
    val local = remember { androidx.compose.runtime.mutableFloatStateOf(value) }
    val dragging = remember { androidx.compose.runtime.mutableStateOf(false) }
    if (!dragging.value && local.floatValue != value) local.floatValue = value
    val current by local
    val change by rememberUpdatedState(onValueChange)
    val finished by rememberUpdatedState(onValueChangeFinished)
    val brush = remember(track) { track }
    Canvas(modifier.fillMaxWidth().height(52.dp)
        .semantics {
            contentDescription = name
            stateDescription = label(value)
            progressBarRangeInfo = ProgressBarRangeInfo(value, range)
            setProgress { target -> change(target.coerceIn(range.start, range.endInclusive)); finished(); true }
        }
        .pointerInput(range) {
            val pad = 22.dp.toPx()
            fun valueAt(x: Float): Float {
                val f = ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f)
                return range.start + f * (range.endInclusive - range.start)
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                dragging.value = true
                scope.launch { press.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 700f)) }
                var last = sliderFraction(current, range)
                var sent = 0L
                fun move(x: Float) {
                    val v = valueAt(x)
                    val f = sliderFraction(v, range)
                    // A soft tick when passing the middle or reaching an end.
                    if ((last < 0.5f) != (f < 0.5f) || (f == 0f && last > 0f) || (f == 1f && last < 1f))
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    last = f
                    local.floatValue = v
                    val now = System.nanoTime() / 1_000_000L
                    if (now - sent >= SEND_MILLIS) {
                        sent = now
                        change(v)
                    }
                }
                move(down.position.x)
                down.consume()
                while (true) {
                    val event = awaitPointerEvent()
                    val c = event.changes.firstOrNull() ?: break
                    if (!c.pressed) break
                    move(c.position.x)
                    c.consume()
                }
                change(local.floatValue)
                dragging.value = false
                finished()
                scope.launch { press.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 500f)) }
            }
        }) {
        val pad = 22.dp.toPx()
        val h = 14.dp.toPx()
        val y = size.height * 0.62f
        val left = pad
        val right = size.width - pad
        val f = sliderFraction(current, range)
        val x = left + (right - left) * f
        // The track: a soft shadow, the meaning painted along it, a bright rim.
        drawRoundRect(Color(0x22000000), Offset(left - 1.dp.toPx(), y - h / 2 + 1.5.dp.toPx()), Size(right - left + 2.dp.toPx(), h),
            CornerRadius(h / 2))
        drawRoundRect(Brush.horizontalGradient(brush, left, right), Offset(left, y - h / 2), Size(right - left, h), CornerRadius(h / 2))
        drawRoundRect(Color.White.copy(alpha = 0.45f), Offset(left, y - h / 2), Size(right - left, h), CornerRadius(h / 2),
            style = Stroke(1.dp.toPx()))
        // A small mark at the middle (where a centred value rests).
        drawCircle(Color.White.copy(alpha = 0.7f), 2.dp.toPx(), Offset((left + right) / 2, y))
        // The thumb: a glow, a glass ring, the colour under it.
        val p = press.value
        val r = (12f + 5f * p).dp.toPx()
        val under = colourAlong(brush, f)
        drawCircle(under.copy(alpha = 0.28f * p), r * 1.9f, Offset(x, y))
        drawCircle(Color(0x33000000), r, Offset(x, y + 2.dp.toPx()))
        drawCircle(Color.White, r, Offset(x, y))
        drawCircle(under, r * 0.68f, Offset(x, y))
        drawCircle(Color.White.copy(alpha = 0.5f), r * 0.3f, Offset(x - r * 0.25f, y - r * 0.25f))
        // While held, the value floats above in a small bubble.
        if (p > 0.01f) {
            val text = measurer.measure(label(current), TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold))
            val bw = text.size.width + 16.dp.toPx()
            val bh = text.size.height + 6.dp.toPx()
            val top = y - r - bh - 8.dp.toPx() * p
            val bx = (x - bw / 2).coerceIn(0f, size.width - bw)
            drawRoundRect(lerp(under, Color(0xFF1E1A2E), 0.45f), Offset(bx, top), Size(bw, bh), CornerRadius(bh / 2), alpha = p)
            drawText(text, topLeft = Offset(bx + 8.dp.toPx(), top + 3.dp.toPx()), alpha = p)
        }
    }
}
