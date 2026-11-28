package com.mori.memorymap.feature.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.feature.memory.MemoryGroup
import com.mori.memorymap.feature.memory.labelResource
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.MoriBottomSheet
import com.mori.memorymap.designsystem.MoriIconTile
import com.mori.memorymap.designsystem.MoriSheetButton
import com.mori.memorymap.designsystem.MoriSheetIcon
import com.mori.memorymap.designsystem.MoriSheetGlyph
import com.mori.memorymap.designsystem.MoriTileHue
import com.mori.memorymap.designsystem.MoriTileIcon
import com.mori.memorymap.designsystem.SheetGlyph
import com.mori.memorymap.designsystem.moriPress

/** Shared filters for Map and Timeline, with the live match count and actions below the scrollable options. */
@Composable
internal fun MemoryFilterSheet(
    sheet: FilterSheetState,
    onYear: (Int?) -> Unit,
    onPlace: (PlaceOption) -> Unit,
    onReset: () -> Unit,
    /** UI17 E2 (inferred row, owner to approve): with / without a location. */
    onLocation: (LocationFilter) -> Unit = {},
    onGroup: (MemoryGroup?) -> Unit,
    onApply: () -> Unit,
    onClose: () -> Unit,
) {
    val title = stringResource(R.string.filter_title)
    MoriBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).semantics { paneTitle = title }) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoriIconTile(MoriTileIcon(R.drawable.mori_filter_sliders, MoriTileHue.Violet), useFeatureColour = true)
                Text(title, Modifier.weight(1f).semantics { heading() }, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                MoriSheetIcon(stringResource(R.string.filter_close), SheetGlyph.Close, onClose)
            }
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                val all = stringResource(R.string.map_filter_all)
                val category = MoriTileHue.Violet
                val time = MoriTileHue.Azure
                val placeHue = MoriTileHue.Coral
                val location = MoriTileHue.Mint
                Section(stringResource(R.string.memory_groups), R.drawable.line_icon_image_plus, category) {
                    Chip(all, sheet.draft.group == null, category) { onGroup(null) }
                    for (group in MemoryGroup.entries) {
                        Chip(stringResource(group.labelResource), sheet.draft.group == group, category) { onGroup(group) }
                    }
                }
                Section(stringResource(R.string.filter_year), R.drawable.streak_icon_calendar, time) {
                    Chip(all, sheet.draft.year == null, time) { onYear(null) }
                    for (year in sheet.years) {
                        Chip(year.toString(), sheet.draft.year == year, time) { onYear(year) }
                    }
                }
                Section(stringResource(R.string.filter_location), R.drawable.permission_glyph_location, location) {
                    Chip(all, sheet.draft.location == LocationFilter.Any, location) { onLocation(LocationFilter.Any) }
                    Chip(stringResource(R.string.filter_with_location), sheet.draft.location == LocationFilter.WithLocation, location) {
                        onLocation(LocationFilter.WithLocation)
                    }
                    Chip(stringResource(R.string.filter_without_location), sheet.draft.location == LocationFilter.WithoutLocation,
                        location) { onLocation(LocationFilter.WithoutLocation) }
                }
                if (sheet.places.isNotEmpty()) Section(stringResource(R.string.filter_place), R.drawable.line_icon_map_pin, placeHue) {
                    for (place in sheet.places) {
                        Chip(place.label, sheet.draft.place == place.key, placeHue) { onPlace(place) }
                    }
                }
            }
            val matches = if (sheet.matches == 0) stringResource(R.string.filter_none)
                else pluralStringResource(R.plurals.filter_matches, sheet.matches, sheet.matches)
            Text(matches, Modifier.fillMaxWidth().padding(start = 4.dp, top = 10.dp, bottom = 7.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }, color = MoriColorPrimitives.globalSecondaryText,
                style = MoriTypography.caption)
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoriSheetButton(stringResource(R.string.filter_reset), onReset, Modifier.weight(1f))
                MoriSheetButton(stringResource(R.string.filter_apply), onApply, Modifier.weight(1.45f),
                    enabled = sheet.matches > 0, prominent = true, glyph = SheetGlyph.Check)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(label: String, icon: Int, hue: MoriTileHue, chips: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(MoriColorPrimitives.surface.copy(alpha = .82f), RoundedCornerShape(19.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(painterResource(icon), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(hue.featureInk))
            Text(label, Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText, style = MoriTypography.button)
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) { chips() }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, hue: MoriTileHue, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    Row(Modifier.heightIn(min = 44.dp).moriPress(interaction).clip(shape)
        .then(if (selected) Modifier.background(hue.featureFill) else Modifier.background(MoriColorPrimitives.cream))
        .border(1.dp, hue.featureInk.copy(alpha = if (selected) .36f else .18f), shape)
        .selectable(selected, interactionSource = interaction, indication = null, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (selected) MoriSheetGlyph(SheetGlyph.Check, hue.featureInk, Modifier.size(15.dp))
        Text(label, color = if (selected) hue.featureInk else MoriColorPrimitives.globalText, style = MoriTypography.secondary)
    }
}

@Composable
internal fun MemoryToolbarAction(label: String, icon: Int, hue: MoriTileHue, modifier: Modifier = Modifier,
    active: Boolean = false, iconOnly: Boolean = false, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(17.dp)
    val ink = hue.featureInk
    val activeLabel = stringResource(R.string.filter_toolbar_active)
    Row(modifier.heightIn(min = 48.dp).moriPress(interaction).clip(shape).background(hue.featureFill)
        .border(1.dp, ink.copy(alpha = if (active) .55f else .23f), shape)
        .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
        .semantics {
            if (iconOnly) contentDescription = label
            if (active) stateDescription = activeLabel
        }
        .padding(horizontal = if (iconOnly) 13.dp else 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            Image(painterResource(icon), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(ink))
            if (active) Box(Modifier.align(Alignment.TopEnd).size(6.dp).background(ink, CircleShape))
        }
        if (!iconOnly) Text(label, color = ink, style = MoriTypography.secondary)
    }
}
