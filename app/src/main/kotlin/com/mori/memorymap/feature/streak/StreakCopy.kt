package com.mori.memorymap.feature.streak

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.FlameMode

/** What the home's main button does. */
enum class StreakHomeAction { Capture, Rules, Recovery }

/** The words of one home frame; [noteArg] fills [note] when it has a number. */
@Immutable
data class StreakHomeCopy(
    @param:StringRes val headline: Int,
    @param:StringRes val note: Int,
    val noteArg: Int?,
    @param:StringRes val dailyTitle: Int,
    @param:StringRes val dailyBody: Int,
    @param:StringRes val primary: Int,
    val action: StreakHomeAction,
)

/**
 * Figma's own text for each state: 447:3849 Empty, 447:3900/3951/3994 Days 1–3, 447:4037 Active, 452:4924 Day 6,
 * 448:3949 week, 448:3992 month, 448:4035 At risk, 448:4086 Missed, 448:4129 Ended. Counts without a frame of their own
 * (4, 8…) read like Active, and a later milestone like the weekly one. Pure.
 */
fun streakHomeCopy(summary: PhotoStreakSummary): StreakHomeCopy = when (summary.phase) {
    StreakPhase.Empty -> StreakHomeCopy(R.string.streak_head_empty, R.string.streak_note_empty, null, R.string.streak_daily_start,
        R.string.streak_daily_start_body, R.string.streak_action_capture, StreakHomeAction.Capture)
    StreakPhase.AtRisk -> StreakHomeCopy(R.string.streak_head_at_risk, R.string.streak_note_at_risk, null, R.string.streak_daily_open,
        R.string.streak_daily_open_body, R.string.streak_action_capture, StreakHomeAction.Capture)
    StreakPhase.Missed -> StreakHomeCopy(R.string.streak_head_missed, R.string.streak_note_missed, null, R.string.streak_daily_missed,
        R.string.streak_daily_missed_body, R.string.streak_action_learn, StreakHomeAction.Recovery)
    StreakPhase.Ended -> StreakHomeCopy(R.string.streak_head_ended, R.string.streak_note_ended, null, R.string.streak_daily_ended,
        R.string.streak_daily_ended_body, R.string.streak_action_restart, StreakHomeAction.Capture)
    StreakPhase.Completed -> completedCopy(summary.current)
}

private fun completedCopy(count: Int): StreakHomeCopy {
    val rules = R.string.streak_action_rules
    val details = R.string.streak_action_details
    val next = nextMilestone(count)
    fun copy(head: Int, note: Int, arg: Int?, title: Int, body: Int, primary: Int) =
        StreakHomeCopy(head, note, arg, title, body, primary, StreakHomeAction.Rules)
    val done = R.string.streak_daily_done
    return when {
        count == 1 -> copy(R.string.streak_head_1, R.string.streak_note_1, null, done, R.string.streak_daily_done_1, rules)
        count == 2 -> copy(R.string.streak_head_2, R.string.streak_note_2, null, done, R.string.streak_daily_done_2, rules)
        count == 3 -> copy(R.string.streak_head_3, R.string.streak_note_3, null, done, R.string.streak_daily_done_3, rules)
        count == 6 -> copy(R.string.streak_head_6, R.string.streak_note_next, 7, done, R.string.streak_daily_done_active, rules)
        count == 7 -> copy(R.string.streak_head_7, R.string.streak_note_reached, 7, R.string.streak_daily_week,
            R.string.streak_daily_week_body, details)
        count == 30 -> copy(R.string.streak_head_30, R.string.streak_note_30, null, R.string.streak_daily_month,
            R.string.streak_daily_month_body, details)
        isMilestone(count) -> copy(R.string.streak_head_active, R.string.streak_note_reached, count, R.string.streak_daily_week,
            R.string.streak_daily_week_body, details)
        else -> copy(R.string.streak_head_active, R.string.streak_note_next, next, done, R.string.streak_daily_done_active, rules)
    }
}

/** Lit once today is done, low while the run is still open, out otherwise; a milestone day blazes. Pure. */
fun flameMode(phase: StreakPhase, count: Int): FlameMode = when (phase) {
    StreakPhase.Completed -> if (isMilestone(count)) FlameMode.Blazing else FlameMode.Lit
    StreakPhase.AtRisk -> FlameMode.Low
    else -> FlameMode.Out
}
