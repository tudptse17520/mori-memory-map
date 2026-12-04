package com.mori.memorymap.feature.timeline

import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.mori.memorymap.feature.onboarding.guideAnchor
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import com.mori.memorymap.feature.capture.rememberMemoryThumbnail
import com.mori.memorymap.feature.map.*
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.settings.SettingsTopNavigation
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Figma 159:149/342/531/559; local month/day selection. The shared app filter stays in force. */
@Composable
internal fun MemoryCalendarScreen(vm: MemoryCalendarViewModel, onBack: () -> Unit,
    onOpen: (Memory) -> Unit, onTab: (MainTab) -> Unit) {
    val s by vm.state.collectAsState()
    val applied by vm.filter.collectAsState()
    val backdrop = rememberCoreBackdrop()
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("LLLL, yyyy", locale) }
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale) }
    val monthLabel = remember(s.month, formatter, locale) { monthTitle(s.month, formatter, locale) }
    val previousLabel = stringResource(R.string.calendar_previous)
    val nextLabel = stringResource(R.string.calendar_next)
    val weekdaysText = stringResource(R.string.calendar_weekdays)
    val weekdays = remember(weekdaysText) { weekdaysText.split('|') }
    var archiveOpen by rememberSaveable { mutableStateOf(false) }
    var coverPhoto by rememberSaveable { mutableStateOf(true) } // owner 2026-12-03: memories play on the cover by default
    var resumed by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val animateCover by remember(list) {
        derivedStateOf { !list.isScrollInProgress && list.layoutInfo.visibleItemsInfo.any { it.key == "heading" } }
    }
    val context = LocalContext.current
    LifecycleResumeEffect(vm, context) {
        resumed = ValueAnimator.areAnimatorsEnabled()
        vm.refreshToday()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) = vm.refreshToday()
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        onPauseOrDispose {
            resumed = false
            context.unregisterReceiver(receiver)
        }
    }
    val dock = fullMainBottomNavHeight()
    val selectedOccasions = s.selected?.let { s.occasions[it].orEmpty() }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            SettingsTopNavigation(stringResource(R.string.calendar_title), onBack)
            ActiveFilterLine(applied, vm::clearFilter, Modifier.padding(horizontal = 20.dp))
            PrefetchCardPhotos(list, s.records, vm.repository::photo)
            LazyColumn(Modifier.weight(1f).padding(bottom = dock), list, contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item(key = "heading", contentType = "heading") {
                    CalendarCover(s.month, monthLabel, remember(s.days) { coverMemories(s.days) },
                        coverPhoto, vm.repository::photo, animateCover && resumed, onOpen) { coverPhoto = !coverPhoto }
                }
                item(key = "calendar", contentType = "calendar") {
                    MoriStaticGlass(26.dp, Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                MoriSheetIcon(previousLabel, SheetGlyph.Left, { vm.shift(-1) },
                                    Modifier.size(48.dp).guideAnchor(previousLabel))
                                AnimatedContent(monthLabel, Modifier.weight(1f), transitionSpec = {
                                    fadeIn(MoriMotion.smartAnimate()).togetherWith(fadeOut(MoriMotion.smartAnimate()))
                                }, label = "calendarMonthLabel") { label ->
                                    Text(label, Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                                        color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                                }
                                MoriSheetIcon(nextLabel, SheetGlyph.Right, { vm.shift(1) },
                                    Modifier.size(48.dp).guideAnchor(nextLabel))
                            }
                            Row(Modifier.fillMaxWidth()) {
                                for (day in weekdays) Text(day, Modifier.weight(1f).clearAndSetSemantics { },
                                    color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption,
                                    textAlign = TextAlign.Center)
                            }
                            AnimatedContent(s.month, transitionSpec = {
                                val forward = targetState > initialState
                                (slideInHorizontally(MoriMotion.smartAnimate()) { if (forward) it / 4 else -it / 4 } +
                                    fadeIn(MoriMotion.smartAnimate()))
                                    .togetherWith(slideOutHorizontally(MoriMotion.smartAnimate()) {
                                        if (forward) -it / 4 else it / 4
                                    } + fadeOut(tween(MoriMotion.QUICK_MILLIS)))
                                    .using(SizeTransform(clip = true))
                            }, label = "calendarMonth") { month ->
                                val weeks = remember(month) { calendarCells(month).chunked(7) }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for (week in weeks) Row(Modifier.fillMaxWidth()) {
                                        for (day in week) DayCell(day, s, vm, dateFormat, Modifier.weight(1f))
                                    }
                                }
                            }
                            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MoriSheetButton(stringResource(R.string.calendar_today), vm::showToday, prominent = true)
                                if (s.available) MoriSheetButton(stringResource(R.string.calendar_browse_months),
                                    { archiveOpen = true }, glyph = SheetGlyph.Right)
                            }
                        }
                    }
                }
                item(key = "summary", contentType = "summary") {
                    val day = s.selected
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(day?.format(dateFormat) ?: pluralStringResource(R.plurals.calendar_day_count, s.days.size, s.days.size),
                            Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                        if (!s.available) Text(stringResource(R.string.timeline_unavailable), color = MoriColorPrimitives.globalSecondaryText)
                        else if (s.records.isEmpty()) Text(stringResource(if (day == null) R.string.calendar_month_empty
                            else R.string.calendar_selected_empty), color = MoriColorPrimitives.globalSecondaryText)
                        else if (day != null) Text(stringResource(R.string.calendar_selected_count, s.records.size),
                            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                    }
                }
                if (!selectedOccasions.isNullOrEmpty()) {
                    item(key = "day-occasions", contentType = "occasions") {
                        CalendarOccasionList(mapOf(checkNotNull(s.selected) to selectedOccasions), locale, dated = false)
                    }
                }
                // Owner 2026-12-03: the calendar's memory cards take the editorial look of the Timeline.
                itemsIndexed(s.records, key = { _, m -> m.id }, contentType = { _, _ -> "memory" }) { index, memory ->
                    TimelinePhotoCard(memory, vm.repository::photo, { onOpen(it) }, Modifier.animateItem(), hero = index == 0)
                }
                if (s.selected == null && s.occasions.isNotEmpty()) {
                    item(key = "month-occasions", contentType = "occasions") {
                        CalendarOccasionList(s.occasions, locale, dated = true)
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter)) { MainBottomNav(MainTab.Timeline, onTab) }
    }
    if (archiveOpen) CalendarArchive(s.archiveMonths, s.month, formatter, locale, onSelect = { month ->
        vm.showMonth(month)
        archiveOpen = false
    }, close = { archiveOpen = false })
}

private fun monthTitle(month: YearMonth, formatter: DateTimeFormatter, locale: Locale) =
    month.format(formatter).replaceFirstChar { it.titlecase(locale) }

@Composable
private fun CalendarArchive(months: List<YearMonth>, selected: YearMonth, formatter: DateTimeFormatter, locale: Locale,
    onSelect: (YearMonth) -> Unit, close: () -> Unit) {
    MoriBottomSheet(close) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.calendar_browse_months), Modifier.weight(1f).semantics { heading() },
                style = MoriTypography.title, color = MoriColorPrimitives.globalText)
            MoriSheetIcon(stringResource(R.string.detail_back), SheetGlyph.Close, close)
        }
        if (months.isEmpty()) Text(stringResource(R.string.calendar_browse_empty), Modifier.padding(16.dp),
            style = MoriTypography.secondary, color = MoriColorPrimitives.globalSecondaryText)
        else LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(months, key = { it.toString() }) { month ->
                MoriSheetButton(monthTitle(month, formatter, locale), { onSelect(month) }, Modifier.fillMaxWidth(),
                    prominent = month == selected, glyph = if (month == selected) SheetGlyph.Check else SheetGlyph.Right)
            }
        }
    }
}

@Composable
private fun DayCell(day: LocalDate?, s: MemoryCalendarState, vm: MemoryCalendarViewModel,
    dateFormat: DateTimeFormatter, modifier: Modifier) {
    if (day == null) {
        Spacer(modifier.height(62.dp))
        return
    }
    val records = s.days[day].orEmpty()
    val occasions = s.occasions[day].orEmpty()
    val formatted = remember(day, dateFormat) { day.format(dateFormat) }
    val label = if (occasions.isEmpty()) stringResource(R.string.calendar_day_label, formatted, records.size)
        else stringResource(R.string.calendar_day_marker, formatted, records.size, occasions.size)
    val chosen = day == s.selected
    val today = day == s.today
    // Owner 2026-12-03 redesign: a day with a memory is its photo, the number in white over it; today is a filled disc;
    // the chosen day has a warm gradient ring.
    val fill by animateColorAsState(if (chosen) MoriColorPrimitives.softWarm else MoriColorPrimitives.surface.copy(alpha = .7f),
        MoriMotion.stiff(), label = "dayFill")
    val shape = RoundedCornerShape(14.dp)
    val photo = records.firstOrNull()?.let { rememberMemoryThumbnail(it, vm.repository::photo, 144).bitmap }
    val interaction = remember { MutableInteractionSource() }
    Box(modifier.padding(2.dp).height(62.dp).moriPress(interaction).clip(shape).background(fill)
        .then(if (chosen) Modifier.border(2.dp, Brush.linearGradient(listOf(MoriColorPrimitives.orange, MoriColorPrimitives.pink)), shape)
            else Modifier.border(1.dp, MoriColorPrimitives.globalSecondaryText.copy(alpha = .10f), shape))
        .clickable(interaction, indication = null, role = Role.Button) { vm.day(day) }
        .semantics(mergeDescendants = true) { contentDescription = label; selected = chosen }) {
        if (photo != null) {
            Image(photo.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .05f), Color.Black.copy(alpha = .5f)))))
        } else if (records.isNotEmpty()) Box(Modifier.matchParentSize().background(MoriColorPrimitives.softWarm))
        val onPhoto = photo != null
        Box(Modifier.align(if (onPhoto) Alignment.BottomStart else Alignment.Center).padding(if (onPhoto) 5.dp else 0.dp)
            .then(if (today) Modifier.size(26.dp).background(MoriColorPrimitives.deepWarm, CircleShape) else Modifier),
            contentAlignment = Alignment.Center) {
            Text(day.dayOfMonth.toString(), Modifier.clearAndSetSemantics { },
                color = when { today -> Color.White; onPhoto -> Color.White; else -> MoriColorPrimitives.globalText },
                style = if (today || chosen || onPhoto) MoriTypography.button else MoriTypography.caption, maxLines = 1)
        }
        if (records.size > 1) Text("+${records.size - 1}", Modifier.align(Alignment.TopEnd).padding(4.dp)
            .background(Color.Black.copy(alpha = .38f), CircleShape).padding(horizontal = 5.dp, vertical = 1.dp).clearAndSetSemantics { },
            color = Color.White, style = MoriTypography.caption)
        val marker = occasions.firstOrNull()?.kind
        if (marker != null) Box(Modifier.align(Alignment.TopStart).padding(5.dp).size(7.dp)
            .background(occasionColor(marker), CircleShape).border(1.dp, MoriColorPrimitives.surface, CircleShape))
    }
}

private fun occasionColor(kind: CalendarOccasionKind): Color = when (kind) {
    CalendarOccasionKind.Holiday -> Color(0xFFCE3E66)
    CalendarOccasionKind.PublicSchedule -> Color(0xFFBD6C2D)
    CalendarOccasionKind.Vietnam -> Color(0xFFA35FC8)
    CalendarOccasionKind.World -> Color(0xFF318070)
}

@Composable
private fun CalendarOccasionList(days: Map<LocalDate, List<CalendarOccasion>>, locale: Locale, dated: Boolean) {
    MoriStaticGlass(22.dp, Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            if (dated) Text(stringResource(R.string.calendar_occasions), Modifier.semantics { heading() },
                style = MoriTypography.title, color = MoriColorPrimitives.globalText)
            days.forEach { (date, occasions) ->
                Row(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.Top) {
                    if (dated) Box(Modifier.widthIn(min = 34.dp).background(MoriColorPrimitives.softWarm, RoundedCornerShape(10.dp))
                        .padding(horizontal = 7.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                        Text(date.dayOfMonth.toString(), color = MoriColorPrimitives.deepWarm, style = MoriTypography.button)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        occasions.forEach { event ->
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Box(Modifier.padding(top = 6.dp).size(7.dp).background(occasionColor(event.kind), CircleShape))
                                Column {
                                    val published = event.published
                                    val title = if (published == null) stringResource(event.title)
                                        else if (locale.language == "vi") published.vi else published.en
                                    Text(title, style = MoriTypography.secondary, color = MoriColorPrimitives.globalText,
                                        overflow = TextOverflow.Visible)
                                    Text(stringResource(event.kind.label), style = MoriTypography.caption,
                                        color = MoriColorPrimitives.globalSecondaryText)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
