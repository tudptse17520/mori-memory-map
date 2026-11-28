package com.mori.memorymap.designsystem

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Larger than the widest glass sampling support in use (Floating: 3 × frost 6 + refraction shift ≈ 22 dp; Elevated:
 * 3 × frost 7 + ≈ 3 dp ≈ 24 dp).
 */
internal val CoreBackdropOverscan = 32.dp

/**
 * Lays a backdrop source out [margin] larger on every side than its constraints, centred over the original bounds.
 * Glass placed near a screen edge needs a sampling neighbourhood beyond that edge; without it the renderer correctly
 * withholds the material (IncompleteNeighborhood, UI03.4 #2). Whatever the source draws must extend into the margin
 * (a continuous background), never content the user cannot see.
 */
internal fun Modifier.coreBackdropOverscan(margin: Dp = CoreBackdropOverscan): Modifier = layout { measurable, constraints ->
    val extra = margin.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth + 2 * extra,
        constraints.maxHeight + 2 * extra))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-extra, -extra) }
}
