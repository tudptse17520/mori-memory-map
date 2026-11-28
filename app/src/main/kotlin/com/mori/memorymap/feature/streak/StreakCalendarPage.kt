package com.mori.memorymap.feature.streak

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.feature.common.MoriInfoPage
import com.mori.memorymap.feature.common.MoriPageAction
import com.mori.memorymap.feature.common.MoriPageCaption
import com.mori.memorymap.feature.common.MoriPageCard
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.FlameMode
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriFlame
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.timeline.calendarCells
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val StreakShortDate: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM")
internal val StreakLongDate: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/** Streak calendar (466:4132, 466:4274). A counted or missed day opens that day; nothing else moves the stack. */
@Composable
internal fun StreakCalendarPage(state: PhotoStreakUiState, summary: PhotoStreakSummary, onBack: () -> Unit, onShift: (Int) -> Unit,
    open: (StreakPage) -> Unit) {
    MoriInfoPage(stringResource(R.string.streak_calendar_title), onBack,
        primary = MoriPageAction(stringResource(R.string.streak_calendar_to_history)) { open(StreakPage.History) },
        secondary = MoriPageAction(stringResource(R.string.streak_calendar_to_memories)) { open(StreakPage.Memories) }) { backdrop ->
        MoriPageCaption(stringResource(R.string.streak_calendar_caption))
        Text(pluralStringResource(R.plurals.streak_calendar_totals, summary.best, summary.current, summary.best), color = MoriColorPrimitives.globalText,
            style = MoriTypography.title)
        StreakMonthCard(state.month, state.days.keys, state.today, backdrop, onShift) { open(StreakPage.Day(it)) }
        Text(stringResource(R.string.streak_calendar_legend), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
        Text(calendarNote(state, summary), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
    }
}

/** The month card shared by the photo and chat calendars. A counted or missed day opens that day. */
@Composable
internal fun StreakMonthCard(shown: YearMonth, days: Collection<LocalDate>, today: LocalDate, backdrop: CoreBackdropHandle, onShift: (Int) -> Unit,
    onDay: (LocalDate) -> Unit) {
    val monthLabel = shown.format(DateTimeFormatter.ofPattern("LLLL, yyyy", Locale.getDefault()))
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
    MoriPageCard(backdrop, radius = MoriShapes.radius20) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonthArrow(stringResource(R.string.calendar_previous), false) { onShift(-1) }
                Text(monthLabel, Modifier.weight(1f), color = MoriColorPrimitives.globalText, style = MoriTypography.title,
                    textAlign = TextAlign.Center)
                MonthArrow(stringResource(R.string.calendar_next), true) { onShift(1) }
            }
            val weekdays = stringResource(R.string.calendar_weekdays).split('|')
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
                for (day in weekdays) Text(day, Modifier.weight(1f), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.caption, textAlign = TextAlign.Center)
            }
            AnimatedContent(shown, transitionSpec = {
                val forward = targetState > initialState
                (slideInHorizontally(MoriMotion.smartAnimate()) { if (forward) it / 4 else -it / 4 } + fadeIn(MoriMotion.smartAnimate()))
                    .togetherWith(slideOutHorizontally(MoriMotion.smartAnimate()) { if (forward) -it / 4 else it / 4 } +
                        fadeOut(tween(MoriMotion.QUICK_MILLIS)))
                    .using(SizeTransform(clip = true))
            }, label = "streakMonth") { month ->
                val cells = streakCalendar(month, days, today).associateBy { it.date }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (week in calendarCells(month).chunked(7)) Row(Modifier.fillMaxWidth()) {
                        for (day in week) DayCell(day?.let(cells::get), Modifier.weight(1f), onDay)
                    }
                }
            }
        }
    }
}

@Composable
private fun calendarNote(state: PhotoStreakUiState, summary: PhotoStreakSummary): String {
    val today = state.today.format(StreakShortDate)
    val first = stringResource(if (summary.completedToday) R.string.streak_calendar_today_done else R.string.streak_calendar_today_open, today)
    val ended = summary.runs.firstOrNull()?.takeIf { summary.previous > 0 }?.end?.format(StreakShortDate)
        ?.let { stringResource(R.string.streak_calendar_old_ended, it) }.orEmpty()
    val reached = summary.runs.firstOrNull()?.let(::milestonesOf).orEmpty().map {
        stringResource(R.string.streak_calendar_milestone, it.reachedOn.format(StreakShortDate), it.days)
    }.joinToString(" · ")
    return if (reached.isEmpty()) first + ended else first + ended + "\n" + reached
}

@Composable
private fun DayCell(cell: StreakCalendarDay?, modifier: Modifier, onOpen: (LocalDate) -> Unit) {
    if (cell == null) {
        Spacer(modifier.height(48.dp))
        return
    }
    val done = cell.kind == StreakDayKind.Completed
    val missed = cell.kind == StreakDayKind.Missed
    val shape = RoundedCornerShape(12.dp)
    val state = stringResource(when {
        done -> R.string.streak_cell_done
        missed -> R.string.streak_cell_missed
        else -> R.string.streak_cell_open
    })
    val label = stringResource(R.string.streak_calendar_cell, cell.date.format(StreakLongDate), state)
    val fill = when {
        cell.today -> MoriColorPrimitives.softWarm
        done || missed -> MoriColorPrimitives.softWarm.copy(alpha = 0.45f)
        else -> MoriColorPrimitives.softWarm.copy(alpha = 0.16f)
    }
    val clickable = done || missed
    Box(modifier.padding(2.dp).heightIn(min = 48.dp).aspectRatio(1f).clip(shape).background(fill)
        .border(if (cell.milestone) 1.5.dp else 1.dp, MoriColorPrimitives.warm.copy(alpha = if (cell.milestone) 0.9f else 0.16f), shape)
        .then(if (clickable) Modifier.clickable(role = Role.Button) { onOpen(cell.date) } else Modifier)
        .semantics(mergeDescendants = true) { contentDescription = label }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (done && cell.today) MoriFlame(FlameMode.Lit, 16.dp)
            else Text(when {
                done -> "✓"
                missed -> "–"
                else -> "·"
            }, color = if (done) MoriColorPrimitives.deepWarm else MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
            Text(cell.date.dayOfMonth.toString(), color = if (done || missed || cell.today) MoriColorPrimitives.globalText
                else MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
        }
    }
}

@Composable
private fun MonthArrow(label: String, flipped: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).semantics { contentDescription = label }) {
        Image(painterResource(R.drawable.detail_icon_back), null, Modifier.size(20.dp).graphicsLayer { if (flipped) rotationZ = 180f },
            colorFilter = ColorFilter.tint(MoriColorPrimitives.warm))
    }
}
