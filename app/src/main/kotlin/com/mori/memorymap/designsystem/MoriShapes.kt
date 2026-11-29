package com.mori.memorymap.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp

/**
 * Approved corner-radius primitives in dp, not global component assignments.
 * Consumers select the actual source binding. The 999dp source radius does not
 * define a circle's dimensions; preserve the component's pill/circle geometry.
 */
@Immutable
object MoriShapes {
    val radius12 = 12.dp
    val radius16 = 16.dp
    val radius20 = 20.dp
    val radius24 = 24.dp
    val radius32 = 32.dp
    val radius999 = 999.dp
}
