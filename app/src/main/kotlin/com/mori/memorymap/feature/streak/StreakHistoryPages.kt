package com.mori.memorymap.feature.streak

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.feature.common.MoriInfoCard
import com.mori.memorymap.feature.common.MoriInfoPage
import com.mori.memorymap.feature.common.MoriPageAction
import com.mori.memorymap.feature.common.MoriPageCaption
import com.mori.memorymap.feature.common.MoriPageChip
import com.mori.memorymap.feature.common.MoriPageHeading
import com.mori.memorymap.designsystem.FlameMode
import com.mori.memorymap.designsystem.flamePalette
import com.mori.memorymap.designsystem.MoriFlame
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.timeline.MemoryCard
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Where the history pages can go. */
internal class StreakHistoryActions(val page: (StreakPage) -> Unit, val memory: (Memory) -> Unit, val capture: () -> Unit,
    val map: () -> Unit, val calendar: () -> Unit, val back: () -> Unit)

private fun range(run: StreakRun) = run.start.format(StreakShortDate) to run.end.format(StreakShortDate)

/** Photo Streak / History 469:4273: the longest run, the latest counted day, its milestones. */
@Composable
internal fun StreakHistoryPage(state: PhotoStreakUiState, summary: PhotoStreakSummary, go: StreakHistoryActions) {
    val best = summary.runs.maxBy { it.days }
    val latest = summary.runs.first()
    val latestDay = latest.end
    val memory = state.memoriesOf(latestDay).firstOrNull()
    val (from, to) = range(best)
    val running = best == latest && summary.current > 0
    MoriInfoPage(stringResource(R.string.streak_history_title), go.back,
        primary = MoriPageAction(stringResource(R.string.streak_history_view_day, latestDay.format(StreakShortDate))) { go.page(StreakPage.Day(latestDay)) },
        secondary = MoriPageAction(stringResource(R.string.streak_history_view_milestones)) { go.page(StreakPage.Milestones) }) { backdrop ->
        MoriPageCaption(stringResource(R.string.streak_only_you))
        MoriPageHeading(stringResource(R.string.streak_history_heading))
        MoriInfoCard(stringResource(R.string.streak_history_range, from, to, best.days),
            if (running) stringResource(R.string.streak_history_best_running)
            else stringResource(R.string.streak_history_best_ended, best.end.plusDays(1).format(StreakShortDate)), backdrop)
        MoriInfoCard(stringResource(R.string.streak_history_latest, latestDay.format(StreakShortDate)),
            memory?.title?.let { stringResource(R.string.streak_history_latest_body, it) } ?: stringResource(R.string.streak_history_latest_plain), backdrop)
        val reached = milestonesOf(best)
        MoriInfoCard(stringResource(R.string.streak_history_milestones),
            if (reached.isEmpty()) stringResource(R.string.streak_history_none)
            else reached.map { stringResource(R.string.streak_milestones_line, it.days, it.reachedOn.format(StreakShortDate)) }.joinToString("   |   "), backdrop)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoriPageChip(stringResource(R.string.streak_history_recovery), { go.page(StreakPage.Recovery) })
        }
    }
}

/**
 * One calendar day: 469:4300 with its memory, 469:4324 counted but the memory is gone, 469:4348 not counted. Which
 * memories appear comes only from what the user still has, never from the day having been counted.
 */
@Composable
internal fun StreakDayPage(state: PhotoStreakUiState, date: LocalDate, go: StreakHistoryActions, photo: (Memory) -> java.io.File?) {
    val counted = date in state.days
    val memories = state.memoriesOf(date)
    val first = memories.firstOrNull()
    val title = stringResource(R.string.streak_history_title)
    val long = date.format(DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy", Locale.getDefault())).replaceFirstChar { it.titlecase(Locale.getDefault()) }
    when {
        !counted -> MoriInfoPage(title, go.back,
            primary = MoriPageAction(stringResource(R.string.streak_action_to_calendar), go.back),
            secondary = MoriPageAction(stringResource(R.string.streak_action_capture), go.capture)) { backdrop ->
            MoriPageCaption(stringResource(R.string.streak_only_you))
            MoriPageCaption(date.format(StreakLongDate))
            MoriPageHeading(stringResource(R.string.streak_day_none_heading))
            MoriInfoCard(R.string.streak_day_none_1, R.string.streak_day_none_1_body, backdrop)
            MoriInfoCard(R.string.streak_day_none_2, R.string.streak_day_none_2_body, backdrop)
        }
        first == null -> MoriInfoPage(title, go.back,
            primary = MoriPageAction(stringResource(R.string.streak_action_to_calendar), go.back),
            secondary = MoriPageAction(stringResource(R.string.streak_action_how)) { go.page(StreakPage.Rules) }) { backdrop ->
            MoriPageCaption(stringResource(R.string.streak_only_you))
            MoriPageCaption(date.format(StreakLongDate))
            MoriPageHeading(stringResource(R.string.streak_day_done_heading))
            MoriInfoCard(R.string.streak_day_done_1, R.string.streak_day_done_1_body, backdrop)
            MoriInfoCard(R.string.streak_day_gone, R.string.streak_day_gone_body, backdrop)
        }
        else -> MoriInfoPage(title, go.back,
            primary = MoriPageAction(first.title?.let { stringResource(R.string.streak_day_open, it) } ?: stringResource(R.string.streak_day_open_plain)) { go.memory(first) },
            secondary = MoriPageAction(stringResource(R.string.streak_day_all), go.calendar)) { backdrop ->
            MoriPageCaption(stringResource(R.string.streak_only_you))
            MoriPageHeading(long)
            MoriInfoCard(R.string.streak_day_counted, R.string.streak_day_counted_body, backdrop)
            memories.forEach { MemoryCard(it, photo, backdrop, go.memory, glass = false) }
        }
    }
}

/** Your streak memories 469:4441: the latest run's memories the user can still see. */
@Composable
internal fun StreakMemoriesPage(state: PhotoStreakUiState, summary: PhotoStreakSummary, go: StreakHistoryActions, photo: (Memory) -> java.io.File?) {
    val run = summary.runs.first()
    val memories = state.memoriesOf(run)
    val first = memories.firstOrNull()
    val (from, to) = range(run)
    MoriInfoPage(stringResource(R.string.streak_history_title), go.back,
        primary = first?.let { memory ->
            MoriPageAction(memory.title?.let { stringResource(R.string.streak_memories_view, it) } ?: stringResource(R.string.streak_memories_view_plain)) { go.memory(memory) }
        },
        secondary = MoriPageAction(stringResource(R.string.streak_memories_map), go.map)) { backdrop ->
        MoriPageCaption(stringResource(R.string.streak_only_you))
        MoriPageHeading(stringResource(R.string.streak_memories_heading))
        MoriInfoCard(stringResource(R.string.streak_history_range, from, to, run.days), stringResource(R.string.streak_memories_note), backdrop)
        memories.forEach { MemoryCard(it, photo, backdrop, go.memory, glass = false) }
    }
}

/** Milestone history 469:4465. */
@Composable
internal fun StreakMilestonesPage(summary: PhotoStreakSummary, go: StreakHistoryActions) {
    val reached = milestonesOf(summary.runs.maxBy { it.days })
    val ahead = upcomingMilestones(reached.lastOrNull()?.days ?: 0)
    val latest = reached.lastOrNull()
    MoriInfoPage(stringResource(R.string.streak_history_title), go.back,
        primary = latest?.let { MoriPageAction(stringResource(R.string.streak_milestones_view, it.days)) { go.page(StreakPage.Reached(it.days)) } },
        secondary = MoriPageAction(stringResource(R.string.streak_action_to_calendar), go.calendar)) { backdrop ->
        MoriPageCaption(stringResource(R.string.streak_only_you))
        MoriPageHeading(stringResource(R.string.streak_milestones_heading))
        MoriInfoCard(stringResource(R.string.streak_milestones_reached),
            if (reached.isEmpty()) stringResource(R.string.streak_milestones_none)
            else reached.map { stringResource(R.string.streak_milestones_line, it.days, it.reachedOn.format(StreakLongDate)) }.joinToString("\n"), backdrop)
        MoriInfoCard(stringResource(R.string.streak_milestones_ahead),
            stringResource(R.string.streak_milestones_ahead_body, ahead.joinToString(" · ")), backdrop)
        if (reached.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (milestone in reached) MoriPageChip(stringResource(R.string.streak_milestones_chip, milestone.days), { go.page(StreakPage.Reached(milestone.days)) })
        }
    }
}

/** Milestone 3…365 (470:5195–5291): the same words at each mark, with the flame at its brightest. */
@Composable
internal fun StreakReachedPage(days: Int, go: StreakHistoryActions) {
    MoriInfoPage(stringResource(R.string.streak_reached_title), go.back,
        primary = MoriPageAction(stringResource(R.string.streak_reached_history)) { go.page(StreakPage.History) },
        secondary = MoriPageAction(stringResource(R.string.streak_reached_calendar), go.calendar)) { backdrop ->
        MoriPageCaption(stringResource(R.string.streak_reached_caption))
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            MoriFlame(FlameMode.Blazing, 140.dp, ignite = true, seed = days.toFloat(), palette = flamePalette(days))
        }
        MoriPageHeading(stringResource(R.string.streak_reached_heading, days))
        MoriInfoCard(R.string.streak_reached_1, R.string.streak_reached_1_body, backdrop)
        MoriInfoCard(R.string.streak_reached_2, R.string.streak_reached_2_body, backdrop)
    }
}

/** Calendar loading 469:4396 / Data unavailable 469:4417. A failure never shows a number. */
@Composable
internal fun StreakDataUnready(unavailable: Boolean, onBack: () -> Unit, onRetry: () -> Unit) {
    val title = stringResource(R.string.streak_history_title)
    if (unavailable) MoriInfoPage(title, onBack,
        primary = MoriPageAction(stringResource(R.string.streak_action_retry), onRetry),
        secondary = MoriPageAction(stringResource(R.string.streak_action_back), onBack)) { backdrop ->
        MoriPageCaption(stringResource(R.string.streak_only_you))
        MoriPageHeading(stringResource(R.string.streak_failed_heading))
        MoriInfoCard(R.string.streak_failed_1, R.string.streak_failed_1_body, backdrop)
        MoriInfoCard(R.string.streak_failed_2, R.string.streak_failed_2_body, backdrop)
    } else MoriInfoPage(title, onBack,
        primary = MoriPageAction(stringResource(R.string.streak_action_cancel_load), onBack),
        secondary = MoriPageAction(stringResource(R.string.streak_action_back), onBack)) { backdrop ->
        MoriPageCaption(stringResource(R.string.streak_only_you))
        MoriPageHeading(stringResource(R.string.streak_loading_heading))
        MoriInfoCard(R.string.streak_loading_1, R.string.streak_loading_1_body, backdrop)
    }
}

/** Empty history 469:4372: nothing has been counted yet. */
@Composable
internal fun StreakEmptyPage(go: StreakHistoryActions) {
    MoriInfoPage(stringResource(R.string.streak_history_title), go.back,
        primary = MoriPageAction(stringResource(R.string.streak_action_capture), go.capture),
        secondary = MoriPageAction(stringResource(R.string.streak_action_how)) { go.page(StreakPage.Rules) }) { backdrop ->
        MoriPageCaption(stringResource(R.string.streak_only_you))
        MoriPageHeading(stringResource(R.string.streak_empty_heading))
        MoriInfoCard(R.string.streak_empty_1, R.string.streak_empty_1_body, backdrop)
        MoriInfoCard(R.string.streak_empty_2, R.string.streak_empty_2_body, backdrop)
    }
}
