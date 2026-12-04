package com.mori.memorymap.feature.capture

import com.mori.memorymap.feature.onboarding.guideAnchor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.MoriBottomSheet
import com.mori.memorymap.designsystem.MoriSheetIcon
import com.mori.memorymap.designsystem.SheetGlyph
import com.mori.memorymap.designsystem.moriPress
import androidx.compose.foundation.verticalScroll

/** Camera / Aspect Ratio Trigger 384:438: the current ratio on the dark camera glass, top right of the preview. */
@Composable
internal fun RatioButton(ratio: PhotoRatio, onClick: () -> Unit, modifier: Modifier) {
    val label = stringResource(R.string.capture_ratio)
    Box(modifier.size(PreviewButton).guideAnchor(R.string.guide_camera_ratio).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label; stateDescription = ratio.label }, contentAlignment = Alignment.Center) {
        CameraSurfaceBox(CameraSurface.Dark, CircleShape, Modifier.size(PreviewButton)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RatioGlyph(ratio, MoriColorPrimitives.white, Modifier.size(14.dp))
                Text(ratio.label, Modifier.clearAndSetSemantics { }, color = MoriColorPrimitives.white, style = MoriTypography.caption)
            }
        }
    }
}

/** Every supported format keeps a visible crop outline and a selectable tile. */
@Composable
internal fun RatioPanel(chosen: PhotoRatio, onPick: (PhotoRatio) -> Unit, onDismiss: () -> Unit) {
    MoriBottomSheet(onDismiss) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.capture_ratio), Modifier.weight(1f),
                color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            MoriSheetIcon(stringResource(android.R.string.cancel), SheetGlyph.Close, onDismiss)
        }
        BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 12.dp, bottom = 14.dp)) {
            val columns = if (maxWidth >= 325.dp) 4 else 3
            val rows = remember(columns) { PhotoRatio.entries.chunked(columns) }
            Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                rows.forEach { ratios ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        for (ratio in ratios) RatioOption(ratio, ratio == chosen, Modifier.weight(1f)) { onPick(ratio) }
                        repeat(columns - ratios.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RatioOption(ratio: PhotoRatio, picked: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(17.dp)
    // Picking a ratio closes the sheet and animates the viewfinder, so tiles never need to animate between selections.
    val ink = if (picked) MoriColorPrimitives.deepWarm else MoriColorPrimitives.globalText
    val fill = if (picked) MoriColorPrimitives.softWarm else MoriColorPrimitives.surface
    Column(modifier.heightIn(min = 68.dp).moriPress(interaction).clip(shape).background(fill)
        .border(1.dp, ink.copy(alpha = if (picked) .42f else .12f), shape)
        .selectable(picked, interactionSource = interaction, indication = null, role = Role.RadioButton, onClick = onPick)
        .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) {
        RatioGlyph(ratio, ink, Modifier.size(25.dp))
        Text(ratio.label, color = ink, style = MoriTypography.caption.copy(fontFeatureSettings = "tnum"), maxLines = 1)
    }
}
/** Camera / Ratio Glyph 403:1039–1051: the ratio's own outline, centred in the box. */
@Composable
private fun RatioGlyph(ratio: PhotoRatio, colour: Color, modifier: Modifier) {
    Canvas(modifier.clearAndSetSemantics { }) {
        val (w, h) = ratioCardSize(size.width, size.height, ratio)
        val stroke = 1.6.dp.toPx()
        drawRoundRect(colour, Offset((size.width - w) / 2 + stroke / 2, (size.height - h) / 2 + stroke / 2),
            Size(w - stroke, h - stroke), CornerRadius(2.dp.toPx()), style = Stroke(stroke))
    }
}
