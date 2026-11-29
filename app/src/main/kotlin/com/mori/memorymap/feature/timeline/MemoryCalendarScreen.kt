package com.mori.memorymap.feature.timeline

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import com.mori.memorymap.feature.capture.rememberMemoryThumbnail
import com.mori.memorymap.feature.map.*
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.settings.SettingsTopNavigation
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Figma 159:149/342/531/559; local month/day selection. The shared app filter stays in force. */
@Composable
internal fun MemoryCalendarScreen(vm: MemoryCalendarViewModel, onBack: () -> Unit,
    onOpen: (Memory) -> Unit, onTab: (MainTab) -> Unit) {
    val s by vm.state.collectAsState()
    val backdrop = rememberCoreBackdrop()
    val monthLabel = s.month.format(DateTimeFormatter.ofPattern("LLLL, yyyy", Locale.getDefault()))
    val previousLabel = stringResource(R.string.calendar_previous)
    val nextLabel = stringResource(R.string.calendar_next)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            SettingsTopNavigation(stringResource(R.string.calendar_title), onBack)
            val records = s.selected?.let { s.days[it].orEmpty() } ?: s.days.values.flatten()
            val list = rememberLazyListState()
            PrefetchCardPhotos(list, records, vm.repository::photo)
            LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item(key = "heading", contentType = "heading") {
                    Text(stringResource(R.string.calendar_heading), Modifier.semantics { heading() },
                        color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
                    Text(stringResource(R.string.calendar_body), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                }
                item(key = "calendar", contentType = "calendar") {
                    // The card takes the window's width: seven equal columns (48 dp from a 344 dp window up), never a
                    // sideways scroll. A month change slides the grid the way the arrows point.
                    CalendarGlassCard(backdrop, Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().graphicsLayer().padding(horizontal = 4.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                AnimatedContent(monthLabel, Modifier.weight(1f), transitionSpec = {
                                    fadeIn(MoriMotion.smartAnimate()).togetherWith(fadeOut(MoriMotion.smartAnimate()))
                                }, label = "calendarMonthLabel") { label ->
                                    Text(label.replaceFirstChar { it.titlecase(Locale.getDefault()) },
                                        color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                                }
                                MonthArrow(previousLabel, flipped = false) { vm.shift(-1) }
                                MonthArrow(nextLabel, flipped = true) { vm.shift(1) }
                            }
                            val weekdays = stringResource(R.string.calendar_weekdays).split('|')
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
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for (week in calendarCells(month).chunked(7)) Row(Modifier.fillMaxWidth()) {
                                        for (day in week) DayCell(day, s, vm, Modifier.weight(1f))
                                    }
                                }
                            }
                            TextButton(onClick = vm::showToday, Modifier.padding(start = 4.dp).heightIn(min = 48.dp)) {
                                Text(stringResource(R.string.calendar_today), color = MoriColorPrimitives.warm,
                                    style = MoriTypography.button)
                            }
                        }
                    }
                }
                item(key = "summary", contentType = "summary") {
                    Text(pluralStringResource(R.plurals.calendar_day_count, s.days.size, s.days.size), color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                    if (!s.available) Text(stringResource(R.string.timeline_unavailable), color = MoriColorPrimitives.globalSecondaryText)
                    else if (s.days.isEmpty() || s.selected != null && s.days[s.selected].isNullOrEmpty())
                        Text(stringResource(R.string.calendar_empty), color = MoriColorPrimitives.globalSecondaryText)
                }
                items(records, key = { it.id }, contentType = { "memory" }) { memory ->
                    MemoryCard(memory, vm.repository::photo, backdrop, { onOpen(memory) }, glass = false)
                }
            }
            Spacer(Modifier.height(com.mori.memorymap.feature.map.mainBottomNavHeight()))
        }
        Box(Modifier.align(Alignment.BottomCenter)) { MainBottomNav(MainTab.Timeline, backdrop, onTab) }
    }
}

/**
 * One day: its number; with memories, the newest photo fills the cell under a soft scrim and the number turns white.
 * The selection is a warm ring (it still reads on a photo); today is a warm number with a dot.
 */
@Composable
private fun DayCell(day: LocalDate?, s: MemoryCalendarState, vm: MemoryCalendarViewModel, modifier: Modifier) {
    if (day == null) {
        Spacer(modifier.height(48.dp))
        return
    }
    val records = s.days[day].orEmpty()
    val label = stringResource(R.string.calendar_day_label, day.toString(), records.size)
    val chosen = day == s.selected
    val today = day == s.today
    val ring by animateColorAsState(if (chosen) MoriColorPrimitives.warm else Color.Transparent, MoriMotion.stiff(),
        label = "dayRing")
    val shape = RoundedCornerShape(14.dp)
    val photo = records.firstOrNull()?.let { rememberMemoryThumbnail(it, vm.repository::photo, 144).bitmap }
    Box(modifier.padding(2.dp).heightIn(min = 48.dp).aspectRatio(1f).clip(shape)
        .background(if (records.isNotEmpty()) MoriColorPrimitives.softWarm else Color.Transparent)
        .border(2.dp, ring, shape)
        .clickable(role = Role.Button) { vm.day(day) }
        .semantics(mergeDescendants = true) { contentDescription = label; selected = chosen },
        contentAlignment = Alignment.Center) {
        if (photo != null) {
            Image(photo.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(MoriColorPrimitives.shadow.copy(alpha = 0.32f)))
        }
        Text(day.dayOfMonth.toString(), color = when {
            photo != null -> MoriColorPrimitives.white
            today -> MoriColorPrimitives.warm
            else -> MoriColorPrimitives.globalText
        }, style = if (today || records.isNotEmpty()) MoriTypography.button else MoriTypography.secondary)
        if (today && photo == null) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(4.dp)
            .background(MoriColorPrimitives.warm, CircleShape))
    }
}

/** Previous / next month: the back chevron (turned for next), warm, on a 48 dp target. */
@Composable
private fun MonthArrow(label: String, flipped: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).guideAnchor(label).semantics { contentDescription = label }) {
        Image(painterResource(R.drawable.detail_icon_back), null,
            Modifier.size(20.dp).graphicsLayer { if (flipped) rotationZ = 180f },
            colorFilter = ColorFilter.tint(MoriColorPrimitives.warm))
    }
}

@Composable
private fun CalendarGlassCard(backdrop: CoreBackdropHandle, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    MoriCoreGlassPanel(CoreSurface.Elevated, backdrop, MoriShapes.radius20, unavailable = {
        Box(Modifier.matchParentSize().background(MoriColorPrimitives.softWarm, RoundedCornerShape(20.dp)))
        content()
    }, modifier = modifier, content = content)
}
