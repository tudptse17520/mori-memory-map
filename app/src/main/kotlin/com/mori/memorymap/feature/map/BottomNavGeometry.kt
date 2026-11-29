package com.mori.memorymap.feature.map

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import kotlin.math.roundToInt

/** Integer boundaries shared by slot placement and the indicator. No accumulated rounding drift. */
internal fun navSlotEdges(width: Int): List<Int> {
    require(width >= 0)
    return (0..5).map { (it.toDouble() * width / 5).roundToInt() }
}

/** Optional layout-only observer for the debug UI harness. Contains no user data or navigation state. */
internal data class NavMeasuredBounds(val kind: String, val index: Int, val bounds: Rect)
internal val LocalNavBoundsObserver = staticCompositionLocalOf<((NavMeasuredBounds) -> Unit)?> { null }
