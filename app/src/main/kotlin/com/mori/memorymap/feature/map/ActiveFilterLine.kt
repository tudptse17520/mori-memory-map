package com.mori.memorymap.feature.map

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.feature.memory.labelResource
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography

/** The parts of an applied filter in words (year, place, with/without location), in that order. Pure. */
fun filterParts(filter: MemoryFilter, withLocation: String, withoutLocation: String): List<String> = listOfNotNull(
    filter.year?.toString(),
    filter.placeLabel,
    when (filter.location) {
        LocationFilter.Any -> null
        LocationFilter.WithLocation -> withLocation
        LocationFilter.WithoutLocation -> withoutLocation
    },
)

/** "Đang lọc: 2026 · Hà Nội" with "Xoá lọc" (UI17 E2): shown on Timeline and Search while a filter is applied. */
@Composable
internal fun ActiveFilterLine(filter: MemoryFilter, onClear: () -> Unit, modifier: Modifier = Modifier) {
    if (filter.isDefault) return
    val parts = listOfNotNull(filter.group?.let { stringResource(it.labelResource) }) +
        filterParts(filter, stringResource(R.string.filter_with_location), stringResource(R.string.filter_without_location))
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.filter_active, parts.joinToString(" · ")), Modifier.weight(1f)
            .semantics { liveRegion = LiveRegionMode.Polite }, color = MoriColorPrimitives.globalSecondaryText,
            style = MoriTypography.secondary)
        Text(stringResource(R.string.filter_clear), Modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onClear)
            .padding(horizontal = 8.dp, vertical = 12.dp), color = MoriColorPrimitives.warm, style = MoriTypography.secondary)
    }
}
