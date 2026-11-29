package com.mori.memorymap.feature.more

import com.mori.memorymap.feature.memory.awake
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.feature.profile.EditableAvatar
import com.mori.memorymap.feature.profile.BirthdayRow
import com.mori.memorymap.feature.profile.ProfileExtrasStore
import com.mori.memorymap.designsystem.MoriStaticGlass
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriNotice
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.MoriIconTile
import com.mori.memorymap.designsystem.MoriTileHue
import com.mori.memorymap.designsystem.MoriTileIcon
import com.mori.memorymap.designsystem.moriEntrance
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.auth.AuthField
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.settings.SettingsTopNavigation
import com.mori.memorymap.feature.timeline.MemoryCard
import java.time.ZoneId
import kotlinx.coroutines.launch

/** Calm background, Support top navigation (back + title) and the content (owner request 2026-11-04 screens). */
@Composable
private fun MoreScaffold(title: String, onBack: () -> Unit, content: @Composable (CoreBackdropHandle) -> Unit) {
    val backdrop = rememberCoreBackdrop()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))) {
            SettingsTopNavigation(title, onBack)
            content(backdrop)
        }
    }
}

/** A list of memory cards (Timeline cards), or [empty] when there is none. */
@Composable
private fun MemoryList(memories: List<Memory>, repository: MemoryRepository, backdrop: CoreBackdropHandle,
                       onOpen: (Memory) -> Unit, header: (@Composable () -> Unit)? = null, empty: @Composable () -> Unit) {
    if (memories.isEmpty() && header == null) {
        Box(Modifier.fillMaxSize().padding(20.dp)) { empty() }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp,
        bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        header?.let { item(key = "header") { it() } }
        if (memories.isEmpty()) item(key = "empty") { empty() }
        items(memories, key = { it.id }) { memory ->
            MemoryCard(memory, repository::photo, backdrop, onOpen, Modifier.animateItem(), glass = false)
        }
    }
}

@Composable
private fun EmptyText(title: Int, body: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(title), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText,
            style = MoriTypography.h2)
        Text(stringResource(body), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
    }
}

/** I.4 "Ký ức đã lưu": the memories marked with the heart (Detail → Tuỳ chọn khác → Lưu vào yêu thích). */
@Composable
internal fun SavedMemoriesScreen(repository: MemoryRepository, onBack: () -> Unit, onOpen: (Memory) -> Unit) {
    val list = repository.memories.collectAsState().value?.awake()
    MoreScaffold(stringResource(R.string.saved_title), onBack) { backdrop ->
        MemoryList(savedMemories(list), repository, backdrop, onOpen) {
            EmptyText(R.string.saved_empty_title, R.string.saved_empty_body)
        }
    }
}

/** 22:193 Notifications, built as "Ngày này năm trước" from memories on this device (no server notifications yet). */
@Composable
internal fun NotificationsScreen(repository: MemoryRepository, onBack: () -> Unit, onOpen: (Memory) -> Unit,
                                 now: () -> Long = System::currentTimeMillis, zone: ZoneId = ZoneId.systemDefault()) {
    val list = repository.memories.collectAsState().value
    val at = now()
    val today = remember(list, zone, java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate()) {
        onThisDay(list.orEmpty().awake(), at, zone)
    }
    MoreScaffold(stringResource(R.string.notifications_title), onBack) { backdrop ->
        MemoryList(today, repository, backdrop, onOpen, header = {
            Text(stringResource(R.string.notifications_on_this_day), Modifier.semantics { heading() },
                color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
        }) {
            Text(stringResource(R.string.notifications_empty), color = MoriColorPrimitives.globalSecondaryText,
                style = MoriTypography.secondary)
        }
    }
}

/** B.4 "Thêm vào ký ức": pick the memory the photo joins; it is added as that memory's last photo. */
@Composable
internal fun AddToMemoryScreen(repository: MemoryRepository, captureFile: String, onBack: () -> Unit,
                               onAdded: (Memory) -> Unit) {
    val list = repository.memories.collectAsState().value?.awake()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        MoreScaffold(stringResource(R.string.add_to_memory_title), onBack) { backdrop ->
            MemoryList(list.orEmpty(), repository, backdrop, onOpen = { memory ->
                if (busy) return@MemoryList
                busy = true
                scope.launch {
                    if (repository.addPhoto(memory.id, captureFile)) onAdded(memory) else failed++
                    busy = false
                }
            }, header = {
                Text(stringResource(R.string.add_to_memory_body), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary)
            }) {
                Text(stringResource(R.string.add_to_memory_empty), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary)
            }
        }
        if (failed != 0) {
            LaunchedEffect(failed) { kotlinx.coroutines.delay(com.mori.memorymap.designsystem.MORI_NOTICE_MILLIS); failed = 0 }
            MoriNotice(stringResource(R.string.memory_save_failed), Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** I.3 Life Statistics 27:33 ("Năm Y của tôi") from the memories on this device. */
@Composable
internal fun LifeStatisticsScreen(repository: MemoryRepository, year: Int, onBack: () -> Unit,
                                  onRecap: () -> Unit = {}, zone: ZoneId = ZoneId.systemDefault()) {
    val list = repository.memories.collectAsState().value?.awake()
    val stats = remember(list, year, zone) { yearStats(list.orEmpty(), year, zone) }
    MoreScaffold(stringResource(R.string.recap_stats_nav), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            YearCover(year, stringResource(R.string.recap_entry), Modifier.moriEntrance(),
                summary = if (list != null && stats.memories == 0) stringResource(R.string.recap_closing_empty, year) else null,
                showYear = true, onOpen = onRecap)
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(stats.memories, R.string.stats_memories, MoriTileIcon(R.drawable.line_icon_image_plus, MoriTileHue.Violet), Modifier.weight(1f))
                StatTile(stats.photos, R.string.stats_photos, MoriTileIcon(R.drawable.permission_glyph_camera, MoriTileHue.Coral), Modifier.weight(1f))
            }
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(stats.places, R.string.stats_places, MoriTileIcon(R.drawable.line_icon_map_pin, MoriTileHue.Mint), Modifier.weight(1f))
                StatTile(stats.activeMonths, R.string.stats_months, MoriTileIcon(R.drawable.streak_icon_calendar, MoriTileHue.Azure), Modifier.weight(1f))
            }
            if (stats.memories > 0) {
                MonthBars(stats)
                Text(stringResource(R.string.stats_favorites, stats.favorites), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary, modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
}

@Composable
private fun StatTile(value: Int, label: Int, tile: MoriTileIcon, modifier: Modifier) {
    val text = stringResource(label)
    val content: @Composable BoxScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(12.dp).clearAndSetSemantics { contentDescription = "$value $text" },
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            MoriIconTile(tile, useFeatureColour = true)
            Text(value.toString(), color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
            Text(text, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
        }
    }
    MoriStaticGlass(MoriShapes.radius20, modifier.fillMaxHeight().moriEntrance(), content)
}

/** Memories per month as bars that grow in with the soft spring (animator scale 0: at once). */
@Composable
private fun MonthBars(stats: YearStats) {
    val max = stats.perMonth.maxOrNull()?.coerceAtLeast(1) ?: 1
    val description = stringResource(R.string.stats_per_month_label, stats.perMonth.joinToString(", "))
    val content: @Composable BoxScope.() -> Unit = {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.recap_stats_months), Modifier.semantics { heading() },
                color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            Row(Modifier.fillMaxWidth().height(96.dp).clearAndSetSemantics { contentDescription = description },
                horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                stats.perMonth.forEachIndexed { index, count ->
                    var shown by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { kotlinx.coroutines.delay(26L * index); shown = true }
                    val fraction by animateFloatAsState(if (shown) count / max.toFloat() else 0f, MoriMotion.soft(), label = "bar")
                    Box(Modifier.weight(1f).fillMaxHeight().background(MoriColorPrimitives.softWarm.copy(alpha = .34f),
                        RoundedCornerShape(6.dp)), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(fraction.coerceIn(0.02f, 1f))
                            .background(if (index + 1 == stats.busiestMonth) MoriColorPrimitives.deepWarm else MoriColorPrimitives.warm,
                                RoundedCornerShape(6.dp)))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.SpaceBetween) {
                for (month in listOf(1, 4, 7, 10, 12)) Text(month.toString(), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.caption)
            }
            stats.busiestMonth?.let { Text(stringResource(R.string.recap_months_line, it, stats.perMonth[it - 1]),
                color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption) }
        }
    }
    MoriStaticGlass(MoriShapes.radius20, Modifier.fillMaxWidth(), content)
}

/** I.2 Profile / Edit 165:467: the avatar, the display name and the birthday. */
@Composable
internal fun EditProfileScreen(viewModel: EditProfileViewModel, onBack: () -> Unit, onSaved: () -> Unit,
    extras: ProfileExtrasStore, onAvatar: () -> Unit, onBirthday: () -> Unit) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(state.step) { if (state.step == EditProfileStep.Saved) onSaved() }
    MoreScaffold(stringResource(R.string.profile_edit), onBack) { backdrop ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            EditableAvatar(extras, onAvatar)
            val error = when (state.problem) {
                NameProblem.Empty -> stringResource(R.string.edit_profile_empty)
                NameProblem.TooLong -> stringResource(R.string.edit_profile_too_long)
                null -> null
            }
            AuthField(viewModel.name, R.string.edit_profile_placeholder, R.drawable.auth_icon_user, backdrop,
                error = error, readOnly = state.step != EditProfileStep.Editing && state.step != EditProfileStep.Failed,
                imeAction = ImeAction.Done, onImeAction = viewModel::save, label = R.string.edit_profile_name,
                capitalization = KeyboardCapitalization.Words)
            state.email?.let {
                Text(stringResource(R.string.edit_profile_email, it), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary)
            }
            BirthdayRow(extras, backdrop, onBirthday)
            com.mori.memorymap.feature.stats.OriginRows(backdrop)
            if (state.step == EditProfileStep.Failed) {
                Text(stringResource(R.string.edit_profile_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MoriColorPrimitives.warm, style = MoriTypography.caption)
            }
            Spacer(Modifier.height(8.dp))
            val save = stringResource(if (state.step == EditProfileStep.Saving) R.string.edit_profile_saving
                else R.string.edit_profile_save)
            MoriCoreButton(save, viewModel::save, backdrop, unavailable = {
                CoreUnavailableAction(save, MoriColorPrimitives.warm, viewModel::save)
            }, Modifier.fillMaxWidth(), enabled = state.step == EditProfileStep.Editing || state.step == EditProfileStep.Failed)
        }
    }
}
