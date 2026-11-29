package com.mori.memorymap.designsystem

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Concentric corners (UI17 B4, owner rule): a shape drawn [inset] inside another follows it at a constant distance only
 * when its radius is the outer radius minus that inset (never below 0). Used for every nested outline: a capsule's
 * indicator, an inside stroke's centre line, a highlight drawn inside a control, a photo inside a framed card.
 */
fun concentricRadius(outer: Dp, inset: Dp): Dp = (outer - inset).coerceAtLeast(0.dp)

/** Pixel form of [concentricRadius] (Canvas drawing). */
fun concentricRadius(outer: Float, inset: Float): Float = (outer - inset).coerceAtLeast(0f)

/**
 * Whether a capsule of [innerHeight] placed inside a capsule of [outerHeight] is concentric at both ends: the vertical
 * inset must equal the horizontal inset at the ends, so both end arcs share their centres.
 */
fun capsulesConcentric(outerHeight: Dp, innerHeight: Dp, endInset: Dp): Boolean {
    val vertical = (outerHeight - innerHeight) / 2
    return kotlin.math.abs((vertical - endInset).value) < 0.01f &&
        kotlin.math.abs((concentricRadius(outerHeight / 2, vertical) - innerHeight / 2).value) < 0.01f
}
