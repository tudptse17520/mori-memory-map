package com.mori.memorymap.feature.map

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriRollingNumber
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriPress

/**
 * Year summary 32:383: Soft capsule, padding 12, Secondary 14/20 in Text colour. Owner request 2026-11-12: it is not a
 * static label any more. It opens the year's statistics; the count rolls like an odometer when it appears and whenever
 * a memory is added; it sinks under the finger, and a small chevron says it leads somewhere.
 */
@Composable
internal fun YearSummaryCapsule(summary: YearSummary, backdrop: CoreBackdropHandle, modifier: Modifier, onOpen: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val described = when (summary) {
        is YearSummary.Count -> pluralStringResource(R.plurals.map_summary_count, summary.count, summary.year, summary.count)
        YearSummary.Empty -> stringResource(R.string.map_summary_empty)
    }
    val hint = stringResource(R.string.map_summary_open)
    val ink = MoriColorPrimitives.globalText
    val content: @Composable BoxScope.() -> Unit = {
        Row(Modifier.align(Alignment.CenterStart).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            when (summary) {
                is YearSummary.Count -> {
                    // One line each, never broken inside a word (UI21: at font 2.0 "ký ức" stood as a column of letters).
                    Text(stringResource(R.string.map_summary_year, summary.year), color = ink, style = MoriTypography.secondary,
                        maxLines = 1, softWrap = false)
                    MoriRollingNumber(summary.count, MoriTypography.secondary, MoriColorPrimitives.warm)
                    Text(stringResource(R.string.map_summary_unit), color = ink, style = MoriTypography.secondary,
                        maxLines = 1, softWrap = false)
                }
                YearSummary.Empty -> Text(described, color = ink, style = MoriTypography.secondary)
            }
            Image(painterResource(R.drawable.line_icon_chevron_right), null, Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(MoriColorPrimitives.globalSecondaryText))
        }
    }
    MoriCoreGlassPanel(CoreSurface.Soft, backdrop, MoriShapes.radius999, unavailable = { content() },
        modifier.widthIn(min = 120.dp).moriPress(interaction)
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = hint, onClick = onOpen)
            .semantics { contentDescription = described }, content = content)
}
