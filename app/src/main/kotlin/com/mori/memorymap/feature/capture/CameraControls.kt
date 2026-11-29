package com.mori.memorymap.feature.capture

import com.mori.memorymap.feature.memory.Memory
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.exp

/**
 * UI17 G (owner-requested camera, not in Figma): the pure rules behind the new camera's zoom, flash and history
 * controls. The screen only renders them; the device's real CameraX zoom range decides which levels exist.
 */

/** Shortcuts are zoom ratios. Both endpoints come from the active CameraX lens. */
internal fun zoomLevelsFor(min: Float, max: Float): List<Float> {
    if (!min.isFinite() || !max.isFinite() || min <= 0f || max <= min) return emptyList()
    return (listOf(min) + listOf(1f, 2f, 3f, 5f, 10f).filter { it > min && it < max } + max).distinct()
}

/** Retain the normal lens and useful shortcuts when the panel is narrow. Drag and pinch cover the whole range. */
internal fun zoomButtons(levels: List<Float>, slots: Int): List<Float> =
    if (levels.isEmpty() || slots <= 0) emptyList() else listOf(1f, levels.first(), 2f).distinct().filter { it in levels }
        .ifEmpty { listOf(levels.first()) }.take(slots).sorted()

/**
 * Continuous zoom while the selector is held and dragged: [dx] pixels over [span] pixels moves across the whole range
 * on a log scale (each equal drag multiplies the ratio by the same factor, as optical zoom feels), from [start],
 * clamped to [min]…[max]. Dragging to the end (right in LTR) zooms in. Pure.
 */
internal fun dragZoom(start: Float, dx: Float, span: Float, min: Float, max: Float): Float {
    if (span <= 0f || max <= min) return start.coerceIn(min, max)
    val factor = exp(ln(max / min) * (dx / span))
    return (start * factor).coerceIn(min, max)
}

/** The level crossed or reached moving from [from] to [to] (for the haptic tick), or null. Pure. */
internal fun crossedLevel(from: Float, to: Float, levels: List<Float>): Float? {
    if (from == to) return null
    val low = minOf(from, to)
    val high = maxOf(from, to)
    return levels.firstOrNull { level -> abs(level - from) > 0.001f && level >= low - 0.001f && level <= high + 0.001f }
}

/** The level a ratio is shown as selected (within 0.05), else null (between levels while dragging). Pure. */
internal fun selectedLevel(ratio: Float, levels: List<Float>): Float? = levels.firstOrNull { abs(it - ratio) < 0.05f }

/**
 * Limits CameraX zoom requests during a drag or a spring: at most one per [intervalMillis], and only for a change of
 * at least [minStep]; [flush] sends the last value so the camera always ends where the finger stopped.
 */
internal class ZoomThrottle(private val intervalMillis: Long = 33, private val minStep: Float = 0.01f) {
    private var lastAt = Long.MIN_VALUE
    private var sent = Float.NaN
    private var pending = Float.NaN

    /** True when [ratio] should be sent to the camera now. */
    fun offer(nowMillis: Long, ratio: Float): Boolean {
        pending = ratio
        val due = lastAt == Long.MIN_VALUE || nowMillis - lastAt >= intervalMillis
        val moved = sent.isNaN() || abs(ratio - sent) >= minStep
        if (!due || !moved) return false
        lastAt = nowMillis
        sent = ratio
        return true
    }

    /** The value still to send at the end of a gesture, or null when the camera already has it. */
    fun flush(): Float? = pending.takeIf { !it.isNaN() && (sent.isNaN() || abs(it - sent) > 0.0001f) }
        ?.also { sent = it }
}

/** Flash for photos; the button cycles Off → Auto → On. */
internal enum class CameraFlash { Off, Auto, On;

    fun next(): CameraFlash = entries[(ordinal + 1) % entries.size]
}

/** Memories saved in the last [days] days ("Lịch sử" badge: what is new lately; inferred, owner reference). Pure. */
internal fun recentMemoryCount(memories: List<Memory>?, nowMillis: Long, days: Int = 7): Int =
    memories.orEmpty().count { nowMillis - it.createdAtMillis in 0..days * 86_400_000L }

/** The badge text: nothing for 0, the number up to 99, then "99+". Pure. */
internal fun historyBadge(count: Int): String? = when {
    count <= 0 -> null
    count > 99 -> "99+"
    else -> count.toString()
}
