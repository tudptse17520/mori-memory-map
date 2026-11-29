package com.mori.memorymap.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** One row of [MoriActionSheet]; [destructive] rows use the error colour. */
data class MoriSheetAction(val label: String, val destructive: Boolean = false, val onClick: () -> Unit)

/**
 * A short list of actions for Detail and Photo Preview. Picking an action closes the sheet first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoriActionSheet(title: String, actions: List<MoriSheetAction>, onDismiss: () -> Unit) {
    MoriBottomSheet(onDismissRequest = onDismiss,
        containerColor = MoriColorPrimitives.cream) {
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).verticalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, Modifier.padding(horizontal = 12.dp, vertical = 8.dp).semantics { heading() },
                color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            actions.forEach { action ->
                val ink = if (action.destructive) MoriColorPrimitives.error else MoriColorPrimitives.globalText
                val shape = RoundedCornerShape(16.dp)
                Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(shape).background(MoriColorPrimitives.surface)
                    .clickable(role = Role.Button) { onDismiss(); action.onClick() }.padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(action.label, Modifier.weight(1f), color = ink, style = MoriTypography.body)
                    MoriSheetGlyph(SheetGlyph.Right, ink, Modifier.size(16.dp))
                }
            }
        }
    }
}
