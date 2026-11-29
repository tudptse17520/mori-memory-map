package com.mori.memorymap.feature.capture

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Owner request 2026-11-11 (camera motion): the pure rules behind the viewfinder's gestures and feedback. The screen
 * only draws them; tests pin the numbers.
 */

/** The shutter waits this many seconds; the timer button cycles Off → 3 s → 10 s. */
enum class SelfTimer(val seconds: Int) {
    Off(0), Three(3), Ten(10);

    fun next(): SelfTimer = entries[(ordinal + 1) % entries.size]
}

/** Pinch: the ratio after the fingers' span changed by [scale] since the gesture began at [start], clamped. Pure. */
internal fun pinchZoom(start: Float, scale: Float, min: Float, max: Float): Float {
    if (max < min) return start
    if (scale.isNaN() || scale <= 0f) return start.coerceIn(min, max)
    return (start * scale).coerceIn(min, max)
}

/**
 * Exposure after a vertical drag of [dy] px from [start] (up, a negative dy, brightens), where [span] px crosses the
 * whole [range]. Nothing changes without a range. Pure.
 */
internal fun dragExposure(start: Int, dy: Float, span: Float, range: IntRange): Int {
    if (range.isEmpty() || range.first == range.last || span <= 0f) return if (range.isEmpty()) 0 else start.coerceIn(range)
    val steps = range.last - range.first
    return (start + (-dy / span * steps).roundToInt()).coerceIn(range)
}

/** Where the sun sits on the exposure slider: −1 darkest … 0 neutral … 1 brightest. Pure. */
internal fun exposureFraction(index: Int, range: IntRange): Float = when {
    range.isEmpty() || index == 0 -> 0f
    index > 0 -> if (range.last > 0) (index.toFloat() / range.last).coerceAtMost(1f) else 0f
    else -> if (range.first < 0) -(index.toFloat() / range.first).coerceAtMost(1f) else 0f
}

/** A tap is the second of a double tap when it lands within [timeoutMillis] and [slopPx] of the first one. Pure. */
internal fun isDoubleTap(firstAt: Long, firstX: Float, firstY: Float, at: Long, x: Float, y: Float,
                         timeoutMillis: Long, slopPx: Float): Boolean =
    firstAt > 0L && at - firstAt in 0..timeoutMillis && hypot(x - firstX, y - firstY) <= slopPx

/** The live ratio as the bubble shows it while pinching ("1.0×", "2.4×"). Pure. */
internal fun zoomBubbleLabel(ratio: Float): String = String.format(Locale.ROOT, "%.1f×", ratio)

internal fun zoomLabel(preset: Float): String =
    (if (preset == preset.toInt().toFloat()) preset.toInt().toString() else preset.toString()) + "×"

/** Rule-of-thirds grid opacity during a ratio change: in quickly, holds, out softly ([t] 0…1 of the morph). Pure. */
internal fun gridAlpha(t: Float): Float = when {
    t <= 0f || t >= 1f -> 0f
    t < 0.18f -> t / 0.18f
    t < 0.55f -> 1f
    else -> (1f - t) / 0.45f
}

/**
 * Zoom wheel (owner request 2026-11-11, "vừa vuốt vừa nhấn điều chỉnh tiêu cự"): the ruler moves under a fixed needle,
 * [pxPerDoubling] px of drag doubles or halves the ratio (as optical zoom feels); dragging left zooms in. Pure.
 */
internal fun wheelZoom(start: Float, dx: Float, pxPerDoubling: Float, min: Float, max: Float): Float {
    if (pxPerDoubling <= 0f || max < min) return start.coerceIn(min, maxOf(min, max))
    return (start * 2.0.pow((-dx / pxPerDoubling).toDouble()).toFloat()).coerceIn(min, max)
}

/** The wheel's fine ticks: a tenth of a doubling apart, anchored at 1×, inside [min]…[max]. Pure. */
internal fun wheelTicks(min: Float, max: Float): List<Float> {
    if (min <= 0f || max < min) return emptyList()
    val from = ceil(log2(min) * 10f - 1e-3f).toInt()
    val to = floor(log2(max) * 10f + 1e-3f).toInt()
    return (from..to).map { 2.0.pow(it / 10.0).toFloat() }
}

/** The step a ratio is on (for the tick the hand feels when the ruler passes one). Pure. */
internal fun wheelStep(ratio: Float): Int = floor(log2(ratio) * 10f + 1e-4f).toInt()

/** Labelled marks on the wheel: the camera's levels, plus 5× and 10× when the range reaches them. Pure. */
internal fun wheelMarks(levels: List<Float>, max: Float): List<Float> =
    (levels + listOf(5f, 10f).filter { it <= max + 0.01f }).distinct().sorted()

/** A level close enough to [ratio] for the wheel to settle on it (within [tolerance] of a doubling), or null. Pure. */
internal fun magnetLevel(ratio: Float, marks: List<Float>, tolerance: Float = 0.09f): Float? =
    marks.minByOrNull { abs(log2(it / ratio)) }?.takeIf { abs(log2(it / ratio)) <= tolerance }
