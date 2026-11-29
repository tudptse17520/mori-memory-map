package com.mori.memorymap.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Button/Destructive master 10:30 (set 10:38): solid color/Error, radius 16, 353 × 52 dp, Button SemiBold 16/24 in
 * white. No glass and no backdrop, so it is available on every API level; shares [CoreLabel] (large-font rule) and
 * the focus ring with the other controls. Not drawn (UI15 C, visual check pending): the master's Elevation / 3 —
 * Primary drop shadow and inner highlight.
 */
@Composable
internal fun MoriDestructiveButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val haptic = rememberPressHaptic()
    Box(modifier.width(353.dp).heightIn(min = 52.dp)
        .moriPress(interactionSource) // UI17 I
        .background(MoriColorPrimitives.errorFill, RoundedCornerShape(MoriShapes.radius16))
        .coreFocusRing(interactionSource, MoriShapes.radius16)
        .clickable(interactionSource, indication = null, role = Role.Button, onClick = { haptic(); onClick() }),
        contentAlignment = Alignment.Center) {
        CoreLabel(label, MoriColorPrimitives.white, MoriTypography.button.copy(letterSpacing = 0.sp), 52.dp, 14.dp,
            MoriShapes.radius16)
    }
}
