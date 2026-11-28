package com.mori.memorymap.feature.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.timeline.MemoryCard
import java.io.File

/**
 * Cluster sheet 18:321 while open: the memories of the tapped Marker/Cluster in the cluster's order (newest first),
 * and the place named most often among them (null: none has a place name).
 */
@Immutable
data class ClusterSheetState(val memories: List<Memory>, val place: String?)

/**
 * The sheet for a cluster's memory [ids] over the memories on this device: each id once, in the given order; ids no
 * longer stored are left out. Null when none is left (nothing to show). Pure.
 */
fun clusterSheetOf(memories: List<Memory>, ids: List<String>): ClusterSheetState? {
    val byId = memories.associateBy { it.id }
    val shown = ids.distinct().mapNotNull(byId::get)
    if (shown.isEmpty()) return null
    val place = shown.mapNotNull { memory -> memory.placeName?.takeIf { memory.location != null } }
        .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
    return ClusterSheetState(shown, place)
}

/**
 * Cluster sheet 18:321 of 13 — Cluster 18:233 in the [MapSheet] frame (gap 12): H2 "N ký ức quanh đây", Secondary
 * "‹place› · những nơi quen thuộc" (the place is the one named most often in the cluster; without one the line is
 * left out — inferred), then Nearby memories 18:325: Card/Memory/Large 255 wide, gap 12, scrolling sideways. Figma
 * gives the sheet no reactions: a card opens D.3 Memory Detail like a pin, a tap above the sheet or Back closes it
 * (inferred, as the Filter sheet).
 */
@Composable
internal fun MemoryClusterSheet(
    sheet: ClusterSheetState,
    backdrop: CoreBackdropHandle,
    photo: (Memory) -> File?,
    bottomClearance: Dp,
    onOpen: (Memory) -> Unit,
    onClose: () -> Unit,
) {
    MapSheet(pluralStringResource(R.plurals.cluster_title, sheet.memories.size, sheet.memories.size), stringResource(R.string.cluster_close),
        backdrop, bottomClearance, gap = 12.dp, onClose = onClose) { inner ->
        sheet.place?.let { place ->
            Text(stringResource(R.string.cluster_subtitle, place), Modifier.fillMaxWidth(),
                color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary,
                textAlign = TextAlign.Center)
        }
        // UI21 (owner: the sheet stuttered while swiping): static glass cards, as the Timeline's long list, since a
        // refracting card is recomputed on every frame it moves; and the photos of the next cards are decoded ahead.
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        com.mori.memorymap.feature.timeline.PrefetchCardPhotos(list, sheet.memories, photo)
        LazyRow(Modifier.fillMaxWidth(), state = list, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(sheet.memories, key = { it.id }) { memory ->
                MemoryCard(memory, photo, inner, onOpen, Modifier.width(255.dp), glass = false)
            }
        }
    }
}
