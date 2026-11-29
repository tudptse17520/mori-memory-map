package com.mori.memorymap.feature.memory

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography

internal val MemoryGroup.labelResource: Int
    @StringRes get() = when (this) {
        MemoryGroup.Friends -> R.string.map_filter_friends
        MemoryGroup.Trips -> R.string.map_filter_trips
        MemoryGroup.Food -> R.string.map_filter_food
        MemoryGroup.Events -> R.string.map_filter_events
    }

/** The existing glass chip treatment, with separate checkable hit regions for multiple assigned groups. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MemoryGroupOptions(
    groups: Set<MemoryGroup>,
    enabled: Boolean,
    backdrop: CoreBackdropHandle,
    onToggle: (MemoryGroup) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (group in MemoryGroup.entries) {
            val selected = group in groups
            val content: @Composable BoxScope.() -> Unit = {
                Text(stringResource(group.labelResource), Modifier.align(Alignment.Center).padding(horizontal = 14.dp, vertical = 12.dp),
                    color = if (selected) MoriColorPrimitives.deepWarm else MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary)
            }
            MoriCoreGlassPanel(if (selected) CoreSurface.Selected else CoreSurface.Soft, backdrop, MoriShapes.radius999,
                unavailable = { content() }, Modifier.heightIn(min = 44.dp)
                    .toggleable(selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle(group) }),
                content = content)
        }
    }
}
