package com.mori.memorymap.feature.search

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.auth.AuthField
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.timeline.MemoryCard
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.remember
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.glyphTint
import com.mori.memorymap.feature.settings.SettingsRowView

/**
 * Support 29 Search 42:1694 + results 30 42:1746, local only: Top navigation (Action/back + "Tìm lại một ký ức"),
 * Input/Search, then either the idle heading or "N ký ức" with Card/Memory/Large results (→ D.3 Memory Detail).
 * Figma's category rows (places, people, activities), result chips and "Tìm kiếm gần đây" need data or a stored history
 * this build does not have: not shown. The placeholder says what is actually searched.
 */
@Composable
internal fun SearchScreen(viewModel: SearchViewModel, onBack: () -> Unit, onOpen: (Memory) -> Unit) {
    val ui by viewModel.ui.collectAsState()
    val recent by viewModel.history.entries.collectAsState()
    val backdrop = rememberCoreBackdrop()
    val navBottom = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val open: (Memory) -> Unit = { memory -> viewModel.remember(); onOpen(memory) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)
            .union(WindowInsets.ime.only(WindowInsetsSides.Bottom)))) {
            // Top navigation 42:1698 (outside the scrolling Content): 64 high, padding 20, gap 12: Action/back + Title.
            Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val back = stringResource(R.string.detail_back)
                Box(Modifier.size(44.dp).clickable(role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = back }, contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.detail_icon_back), null, Modifier.size(24.dp),
                        colorFilter = glyphTint(R.drawable.detail_icon_back))
                }
                Text(stringResource(R.string.search_title), Modifier.semantics { heading() },
                    color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            }
            // Content 42:1703: padding 20 at the top, gap 24.
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 20.dp, bottom = navBottom + 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)) {
                item(key = "filter") {
                    val applied by viewModel.filter.collectAsState()
                    com.mori.memorymap.feature.map.ActiveFilterLine(applied, viewModel::clearFilter,
                        Modifier.padding(horizontal = 20.dp))
                }
                item(key = "field") {
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        AuthField(viewModel.query, R.string.search_placeholder, R.drawable.map_icon_search, backdrop,
                            error = null, readOnly = false, imeAction = ImeAction.Search, onImeAction = viewModel::remember,
                            label = R.string.search_label)
                    }
                }
                when (val current = ui.outcome) {
                    SearchOutcome.Idle -> {
                        item(key = "idle") {
                            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(stringResource(R.string.search_idle_title), Modifier.semantics { heading() },
                                    color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
                                Text(stringResource(R.string.search_idle_body), color = MoriColorPrimitives.globalSecondaryText,
                                    style = MoriTypography.secondary)
                            }
                        }
                        if (recent.isNotEmpty()) item(key = "recent") {
                            RecentSearches(recent, backdrop, viewModel::use, viewModel.history::clear)
                        }
                        if (ui.suggestions.isNotEmpty()) item(key = "suggest") {
                            Suggestions(ui.suggestions, backdrop, viewModel::use)
                        }
                    }
                    SearchOutcome.Unavailable -> item(key = "unavailable") {
                        Text(stringResource(R.string.timeline_unavailable), Modifier.padding(horizontal = 20.dp),
                            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                    }
                    is SearchOutcome.Results -> {
                        item(key = "count") {
                            val text = if (current.memories.isEmpty()) stringResource(R.string.search_none)
                                else pluralStringResource(R.plurals.search_count, current.memories.size, current.memories.size)
                            Text(text, Modifier.fillMaxWidth().padding(horizontal = 20.dp).semantics {
                                heading()
                                liveRegion = LiveRegionMode.Polite
                            }, color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
                        }
                        if (current.memories.isEmpty()) {
                            item(key = "none") {
                                Text(stringResource(R.string.search_none_body), Modifier.padding(horizontal = 20.dp),
                                    color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                            }
                            if (ui.suggestions.isNotEmpty()) item(key = "suggest") {
                                Suggestions(ui.suggestions, backdrop, viewModel::use)
                            }
                        }
                        items(current.memories, key = { it.id }) { memory ->
                            val marks = remember(memory.title, ui.query) { highlightRanges(memory.title.orEmpty(), ui.query) }
                            Box(Modifier.animateItem().padding(horizontal = 20.dp)) { // UI17 I
                                MemoryCard(memory, viewModel::photo, backdrop, open, titleHighlights = marks, glass = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "Tìm kiếm gần đây" (UI17 E1, owner decision; Figma 42:1694 shows the heading): rows that refill the field. */
@Composable
private fun RecentSearches(entries: List<String>, backdrop: CoreBackdropHandle, onUse: (String) -> Unit,
    onClear: () -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.search_recent), Modifier.weight(1f).semantics { heading() },
                color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            Text(stringResource(R.string.search_clear_history), Modifier.heightIn(min = 44.dp)
                .clickable(role = Role.Button, onClick = onClear).padding(horizontal = 8.dp, vertical = 12.dp),
                color = MoriColorPrimitives.warm, style = MoriTypography.secondary)
        }
        for (entry in entries) SettingsRowView(entry, null, R.drawable.map_icon_search, backdrop) { onUse(entry) }
    }
}

/** Words to try, taken from the user's own memories (place names, years): never invented. */
@Composable
private fun Suggestions(words: List<String>, backdrop: CoreBackdropHandle, onUse: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.search_try), color = MoriColorPrimitives.globalSecondaryText,
            style = MoriTypography.secondary)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (word in words) {
                MoriCoreGlassPanel(CoreSurface.Soft, backdrop, MoriShapes.radius999, unavailable = {
                    Text(word, Modifier.align(Alignment.Center).padding(horizontal = 14.dp, vertical = 12.dp),
                        color = MoriColorPrimitives.globalText, style = MoriTypography.secondary)
                }, Modifier.heightIn(min = 44.dp).clickable(role = Role.Button) { onUse(word) }) {
                    Text(word, Modifier.align(Alignment.Center).padding(horizontal = 14.dp, vertical = 12.dp),
                        color = MoriColorPrimitives.globalText, style = MoriTypography.secondary)
                }
            }
        }
    }
}
