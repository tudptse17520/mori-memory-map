package com.mori.memorymap.feature.timeline

import com.mori.memorymap.feature.onboarding.guideAnchor

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.moriSkeleton
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.moriSharedPhoto
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.capture.rememberMemoryThumbnail
import com.mori.memorymap.feature.map.ActiveFilterLine
import com.mori.memorymap.feature.map.MainBottomNav
import com.mori.memorymap.feature.map.MemoryFilterSheet
import com.mori.memorymap.feature.map.MemoryToolbarAction
import com.mori.memorymap.designsystem.MoriTileHue
import com.mori.memorymap.feature.map.MainTab
import com.mori.memorymap.feature.map.mainBottomNavHeight
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.formatCaptureTime
import com.mori.memorymap.feature.memory.formatTimelineDay
import com.mori.memorymap.feature.onboarding.calmBackground
import java.io.File
import com.mori.memorymap.designsystem.themed
import com.mori.memorymap.designsystem.MoriStaticGlass

/** Card/Memory/Large fill (Mori Glass / Elevated paint) for frames where the glass material is withheld. */
private val CardFallback get() = themed(Color(0xD6F9FAFF), Color(0xD61A2030), Color(0xD6FFFCF5), Color(0xD6221B10))

/**
 * Support 27 Main Timeline 42:1639: title, year chips, "THÁNG n" sections and Card/Memory/Large per saved memory, with
 * Nav/Bottom/Timeline. Only real fields are shown: the photo, the title (or an honest "untitled"), the day and time, and
 * whether a location was attached; Figma's place names, people and photo counts need data this build does not have.
 * No memory: the S1 No memories 42:1954 content ("Mở camera" → Camera). A tap on a card asks for D.3 Memory Detail
 * 32:1530 ([onOpen]; not built yet, so the host reports it). [listState] is owned by the back-stack entry (UI12 D), so
 * the position survives Camera → Back, when this screen leaves the composition.
 */
@Composable
internal fun TimelineScreen(
    viewModel: TimelineViewModel,
    onSelect: (MainTab) -> Unit,
    onOpen: (Memory) -> Unit,
    onCalendar: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    val content by viewModel.state.collectAsState()
    val applied by viewModel.filter.collectAsState()
    // Fixed backdrop source behind the list: cards move over it, so it stays the screen's background only.
    val backdrop = rememberCoreBackdrop()
    // Measured, not the 100 % formula: at large font sizes the tab labels wrap and the navigation grows.
    val density = LocalDensity.current
    val minNav = mainBottomNavHeight()
    var navHeight by remember { mutableStateOf(minNav) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))) {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 13.dp, bottom = 9.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.timeline_title), Modifier.semantics { heading() },
                    color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MemoryToolbarAction(stringResource(R.string.calendar_title), R.drawable.streak_icon_calendar, MoriTileHue.Azure,
                        Modifier.weight(1f).guideAnchor(R.string.guide_timeline_calendar, R.string.guide_timeline_calendar_body),
                        onClick = onCalendar)
                    MemoryToolbarAction(stringResource(R.string.timeline_filters), R.drawable.mori_filter_sliders, MoriTileHue.Violet,
                        Modifier.weight(1f).guideAnchor(R.string.timeline_filters, R.string.tour_filters_body),
                        active = !applied.isDefault, onClick = viewModel.filters::open)
                }
            }
            ActiveFilterLine(applied, viewModel::clearFilter, Modifier.padding(horizontal = 20.dp))
            when (val state = content) {
                TimelineContent.NoMatch -> Text(stringResource(R.string.timeline_no_match), Modifier.padding(20.dp),
                    color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                TimelineContent.Unavailable -> Text(stringResource(R.string.timeline_unavailable),
                    Modifier.padding(20.dp), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary)
                TimelineContent.Empty -> EmptyTimeline(backdrop, navHeight) { onSelect(MainTab.Capture) }
                is TimelineContent.Ready -> TimelineList(state, viewModel, backdrop, navHeight, listState, onOpen)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).onSizeChanged {
            navHeight = maxOf(minNav, with(density) { it.height.toDp() })
        }) {
            MainBottomNav(MainTab.Timeline, backdrop, onSelect)
        }
        val sheet by viewModel.filters.sheet.collectAsState()
        sheet?.let {
            val model = viewModel.filters
            MemoryFilterSheet(it, onYear = model::year, onPlace = model::place,
                onReset = model::reset, onApply = model::apply, onClose = model::close, onLocation = model::location,
                onGroup = model::group)
        }
    }
}

@Composable
private fun TimelineList(
    state: TimelineContent.Ready,
    viewModel: TimelineViewModel,
    backdrop: CoreBackdropHandle,
    navHeight: Dp,
    listState: LazyListState,
    onOpen: (Memory) -> Unit,
) {
    PrefetchCardPhotos(listState, remember(state.months) { state.months.flatMap { it.memories } }, viewModel::photo)
    // Content 42:1645: padding 20, gap 20; the end stays clear of the bottom navigation.
    LazyColumn(Modifier.fillMaxWidth(), listState, contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp,
        bottom = navHeight + 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item(key = "years", contentType = "years") { YearChips(state, backdrop, viewModel::selectYear) }
        for (month in state.months) {
            item(key = "month-${month.year}-${month.month}", contentType = "month") {
                Text(stringResource(R.string.timeline_month, month.month), Modifier.semantics { heading() },
                    color = MoriColorPrimitives.warm, style = MoriTypography.caption)
            }
            // UI17 I: a deleted or filtered-out card animates out, the others slide into place.
            items(month.memories, key = { it.id }, contentType = { "memory" }) { memory ->
                MemoryCard(memory, viewModel::photo, backdrop, onOpen, Modifier.animateItem(), glass = false)
            }
        }
    }
}

/** Filters 42:1646: one chip per year that has memories (Chip/Selected for the shown year), gap 8, 58 × 44. */
@Composable
private fun YearChips(state: TimelineContent.Ready, backdrop: CoreBackdropHandle, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (year in state.years) {
            val selected = year == state.selectedYear
            val chip: @Composable BoxScope.() -> Unit = {
                Text(year.toString(), Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
                    color = if (selected) MoriColorPrimitives.deepWarm else MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary, maxLines = 1)
            }
            MoriCoreGlassPanel(if (selected) CoreSurface.Selected else CoreSurface.Soft, backdrop, MoriShapes.radius999,
                unavailable = { chip() }, Modifier.widthIn(min = 58.dp).heightIn(min = 44.dp)
                    .selectable(selected, role = Role.Tab, onClick = { if (!selected) onSelect(year) }), content = chip)
        }
    }
}

/**
 * Card/Memory/Large 10:193: Mori Glass / Elevated, radius 20, gap 12, padding bottom 16; photo 174 high (radius 20,
 * cropped), then Title and Secondary lines with 16 side padding and gap 4. Shared by the Timeline, Search results
 * (Support 30 42:1746 uses the same card) and the map's Cluster sheet 18:321 (255 wide there, via [modifier]).
 */
@Composable
internal fun MemoryCard(
    memory: Memory,
    photo: (Memory) -> File?,
    backdrop: CoreBackdropHandle,
    onOpen: (Memory) -> Unit,
    modifier: Modifier = Modifier,
    /** UI17 E1: parts of the title a search matched, drawn bold in the warm colour. */
    titleHighlights: List<IntRange> = emptyList(),
    /** False in long lists over the calm background: [MoriStaticGlass] instead of the refraction (scrolling fix). */
    glass: Boolean = true,
) {
    val day = stringResource(R.string.timeline_card_date, formatTimelineDay(memory.createdAtMillis),
        formatCaptureTime(memory.createdAtMillis))
    // Card/Memory/Large subtitle (Figma "04 Thg 10 · Thủ Đức · cùng Minh"): the place name when known (UI10 D),
    // else the same rounded-coordinate fallback as Detail.
    val line = when {
        memory.location != null && memory.placeName != null -> stringResource(R.string.timeline_card_place, day,
            memory.placeName)
        memory.location != null -> stringResource(R.string.timeline_card_place, day,
            com.mori.memorymap.feature.memory.roundedMemoryLocation(memory.location))
        else -> day
    }
    val sleeping = memory.capsule != null && memory.capsule.openedAtMillis == null
    val title = if (sleeping) stringResource(R.string.capsule_card) else memory.title ?: stringResource(R.string.timeline_untitled)
    // UI12 C3 finding: the label is the card's own, so a card cut by the screen edge (its text off screen) is still
    // announced; the texts inside are not separate stops.
    val label = memoryCardLabel(title, line)
    val card: @Composable BoxScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box {
                // A memory asleep in a time capsule (Mori+) shows its capsule, never its photo.
                if (sleeping) com.mori.memorymap.feature.plus.CapsuleCardArt(memory, Modifier.fillMaxWidth().height(CardPhotoHeight)
                    .clip(RoundedCornerShape(MoriShapes.radius20)))
                else MemoryCardPhoto(memory, photo, Modifier.fillMaxWidth().height(CardPhotoHeight).moriSharedPhoto(memory.id)
                    .clip(RoundedCornerShape(MoriShapes.radius20)))
                // A video memory says so on its card: a play mark and the clip's length (owner request 2026-11-12).
                if (memory.videoFile != null) VideoBadge(memory.videoMillis, Modifier.align(Alignment.TopStart).padding(12.dp))
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val shown = if (titleHighlights.isEmpty()) androidx.compose.ui.text.AnnotatedString(title) else
                    androidx.compose.ui.text.buildAnnotatedString {
                        append(title)
                        for (range in titleHighlights) if (range.last < title.length) addStyle(
                            androidx.compose.ui.text.SpanStyle(color = MoriColorPrimitives.warm,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), range.first, range.last + 1)
                    }
                Text(shown, color = MoriColorPrimitives.globalText,
                    style = MoriTypography.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(line, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            }
        }
    }
    val shape = RoundedCornerShape(MoriShapes.radius20)
    val tap = Modifier.clickable(role = Role.Button) { onOpen(memory) }
        .clearAndSetSemantics {
            contentDescription = label
            role = Role.Button
            onClick { onOpen(memory); true }
        }
    if (!glass) MoriStaticGlass(MoriShapes.radius20, modifier.fillMaxWidth().then(tap), card)
    else MoriCoreGlassPanel(CoreSurface.Elevated, backdrop, MoriShapes.radius20, unavailable = {
        Box(Modifier.matchParentSize().background(CardFallback, shape))
        card()
    }, modifier.fillMaxWidth().clip(shape).then(tap), content = card)
}

/** Accessible name of Card/Memory/Large: its title, then its date / place line. */
internal fun memoryCardLabel(title: String, line: String): String = "$title, $line"


/**
 * S1 No memories 42:1954 content inside the Timeline frame (its own top bar is the Timeline title here): State
 * illustration (Selected glass, radius 32, 184 high, camera icon 64), H1, Secondary and Button/Primary "Mở camera".
 */
@Composable
private fun EmptyTimeline(backdrop: CoreBackdropHandle, navHeight: Dp, onCamera: () -> Unit) {
    // Scrolls so that "Mở camera" stays reachable above the bottom navigation at large font sizes.
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = navHeight + 20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)) {
        val art: @Composable BoxScope.() -> Unit = {
            Image(painterResource(R.drawable.timeline_empty_camera), null, Modifier.align(Alignment.Center).size(64.dp))
        }
        MoriCoreGlassPanel(CoreSurface.Selected, backdrop, MoriShapes.radius32, unavailable = { art() },
            Modifier.fillMaxWidth().height(184.dp), content = art)
        Text(stringResource(R.string.timeline_empty_title), Modifier.fillMaxWidth().semantics { heading() },
            color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
        Text(stringResource(R.string.timeline_empty_body), Modifier.fillMaxWidth(),
            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        val cta = stringResource(R.string.timeline_empty_cta)
        MoriCoreButton(cta, onCamera, backdrop, unavailable = {
            CoreUnavailableAction(cta, MoriColorPrimitives.warm, onCamera)
        }, modifier = Modifier.fillMaxWidth())
    }
}

/** "▶ 0:07" over a video memory's photo. Decorative: the card's label already names the memory. */
@Composable
private fun VideoBadge(millis: Long?, modifier: Modifier) {
    Row(modifier.background(Color.Black.copy(alpha = 0.45f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp)
        .clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        androidx.compose.foundation.Canvas(Modifier.size(10.dp)) {
            drawPath(androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, 0f); lineTo(size.width, size.height / 2f); lineTo(0f, size.height); close()
            }, Color.White)
        }
        if (millis != null) Text(com.mori.memorymap.feature.capture.clipLabel(millis), color = Color.White, style = MoriTypography.caption)
    }
}
