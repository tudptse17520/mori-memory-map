package com.mori.memorymap.feature.streak

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.FlameMode
import com.mori.memorymap.designsystem.flamePalette
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriFlame
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.common.MoriInfoCard
import com.mori.memorymap.feature.common.MoriInfoPage
import com.mori.memorymap.feature.common.MoriPageAction
import com.mori.memorymap.feature.common.MoriPageCaption
import com.mori.memorymap.feature.common.MoriPageChip
import com.mori.memorymap.feature.common.MoriPageHeading
import java.time.LocalDate

private fun decode(text: String) = if (text.isEmpty()) emptyList() else text.split('|').mapNotNull(StreakPage::decode)
private fun encode(stack: List<StreakPage>) = stack.joinToString("|") { it.encode() }

/** Chat Streak 448:4503…470:5531: one app route with its own small stack, like the photo streak. */
@Composable
internal fun ChatStreakRoute(vm: ChatStreakViewModel, onBack: () -> Unit) {
    var saved by rememberSaveable { mutableStateOf("") }
    val stack = decode(saved)
    val open = { page: StreakPage ->
        val at = stack.indexOf(page)
        saved = encode(if (at >= 0) stack.take(at + 1) else stack + page)
    }
    val back = { if (stack.isEmpty()) onBack() else saved = encode(stack.dropLast(1)) }
    BackHandler(stack.isNotEmpty()) { saved = encode(stack.dropLast(1)) }
    val state by vm.state.collectAsState()
    val friend = state.friend ?: stringResource(R.string.chat_streak_friend)
    val summary = state.summary
    val page = stack.lastOrNull()
    val title = stringResource(R.string.chat_streak_title)
    val caption = stringResource(R.string.chat_streak_caption, friend.uppercase())
    val detailCaption = stringResource(R.string.chat_streak_caption_rules, friend.uppercase())
    val historyTitle = stringResource(R.string.streak_history_title)
    val historyCaption = stringResource(R.string.chat_streak_caption_private, friend.uppercase())
    val toChat = MoriPageAction(stringResource(R.string.chat_streak_back_chat), onBack)
    val toStreak = MoriPageAction(stringResource(R.string.streak_action_back), back)
    val toCalendar = MoriPageAction(stringResource(R.string.streak_action_to_calendar)) { open(StreakPage.Calendar) }
    val calendar = { open(StreakPage.Calendar) }
    when (page) {
        StreakPage.Rules -> MoriInfoPage(title, back, onCalendar = calendar,
            primary = MoriPageAction(stringResource(R.string.streak_rules_why)) { open(StreakPage.NotCounted) }, secondary = toStreak) { backdrop ->
            MoriPageCaption(detailCaption)
            MoriPageHeading(stringResource(R.string.chat_streak_rules_heading))
            MoriInfoCard(R.string.chat_streak_rules_1, R.string.chat_streak_rules_1_body, backdrop)
            MoriInfoCard(R.string.chat_streak_rules_2, R.string.chat_streak_rules_2_body, backdrop)
            MoriInfoCard(R.string.chat_streak_rules_3, R.string.chat_streak_rules_3_body, backdrop)
        }
        StreakPage.NotCounted -> MoriInfoPage(title, back, onCalendar = calendar, primary = toChat,
            secondary = MoriPageAction(stringResource(R.string.streak_action_rules), back)) { backdrop ->
            MoriPageCaption(detailCaption)
            MoriPageHeading(stringResource(R.string.chat_streak_not_heading))
            MoriInfoCard(R.string.chat_streak_not_1, R.string.chat_streak_not_1_body, backdrop)
            MoriInfoCard(R.string.chat_streak_not_2, R.string.chat_streak_not_2_body, backdrop)
            MoriInfoCard(R.string.chat_streak_not_3, R.string.chat_streak_not_3_body, backdrop)
        }
        StreakPage.Recovery -> {
            // Owner 2026-11-16: either of the two restores yesterday, today only, with one recovery per milestone.
            val recovery = state.recovery
            val missed = recovery?.missedDay
            MoriInfoPage(title, back, primary = if (recovery?.canRecover == true && missed != null)
                MoriPageAction(stringResource(R.string.streak_recover_day, missed.dayOfMonth, missed.monthValue), vm::recover) else toChat,
                secondary = toStreak) { backdrop ->
                MoriPageCaption(detailCaption)
                MoriPageHeading(stringResource(R.string.chat_streak_recovery_heading))
                MoriInfoCard(stringResource(R.string.streak_recovery_count_title, recovery?.available ?: 0),
                    stringResource(R.string.streak_recovery_count_body, recovery?.earned ?: 0, recovery?.used ?: 0), backdrop)
                MoriInfoCard(stringResource(R.string.streak_recovery_rule_title), stringResource(when {
                    recovery?.canRecover == true -> R.string.chat_streak_recovery_now
                    missed != null -> R.string.streak_recovery_none_left
                    else -> R.string.streak_recovery_nothing
                }), backdrop)
            }
        }
        is StreakPage.Reached -> MoriInfoPage(stringResource(R.string.chat_streak_reached_title), back,
            primary = MoriPageAction(stringResource(R.string.streak_reached_history)) { open(StreakPage.History) }, secondary = toCalendar) { backdrop ->
            MoriPageCaption(stringResource(R.string.chat_streak_reached_caption))
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                MoriFlame(FlameMode.Blazing, 140.dp, ignite = true, seed = page.days.toFloat(), palette = flamePalette(page.days))
            }
            MoriPageHeading(stringResource(R.string.streak_reached_heading, page.days))
            MoriInfoCard(stringResource(R.string.chat_streak_reached_1), stringResource(R.string.chat_streak_reached_1_body, friend), backdrop)
            MoriInfoCard(R.string.streak_reached_2, R.string.streak_reached_2_body, backdrop)
        }
        else -> when {
            summary == null -> if (state.unavailable) MoriInfoPage(historyTitle, back, secondary = toChat) { backdrop ->
                MoriPageCaption(historyCaption)
                MoriPageHeading(stringResource(R.string.chat_streak_failed_heading))
                MoriInfoCard(R.string.chat_streak_failed_1, R.string.chat_streak_failed_1_body, backdrop)
                MoriInfoCard(R.string.chat_streak_failed_2, R.string.chat_streak_failed_2_body, backdrop)
            } else MoriInfoPage(historyTitle, back, primary = MoriPageAction(stringResource(R.string.streak_action_cancel_load), back), secondary = toChat) { backdrop ->
                MoriPageCaption(historyCaption)
                MoriPageHeading(stringResource(R.string.chat_streak_loading_heading))
                MoriInfoCard(R.string.streak_loading_1, R.string.chat_streak_loading_1_body, backdrop)
            }
            page == null -> {
                ChatHome(state, summary, friend, caption, onBack, open, vm::homeLit)
                if (state.celebrate) StreakCelebration(summary.current, chatCelebrationWords(state.friend, summary.current), vm::celebrated) {
                    vm.celebrated()
                    open(StreakPage.Reached(summary.current))
                }
            }
            page is StreakPage.Day -> {
                val date = page.date
                val counted = date in state.days
                MoriInfoPage(historyTitle, back, primary = toChat, secondary = toCalendar) { backdrop ->
                    MoriPageCaption(historyCaption)
                    MoriPageCaption(date.format(StreakLongDate))
                    MoriPageHeading(stringResource(if (counted) R.string.chat_streak_day_heading else R.string.chat_streak_day_none_heading))
                    if (counted) {
                        MoriInfoCard(R.string.chat_streak_day_1, R.string.chat_streak_day_1_body, backdrop)
                        MoriInfoCard(stringResource(R.string.chat_streak_day_2), stringResource(R.string.chat_streak_day_2_body, friend), backdrop)
                    } else {
                        MoriInfoCard(R.string.chat_streak_day_none_1, R.string.chat_streak_day_none_1_body, backdrop)
                        MoriInfoCard(R.string.chat_streak_day_none_2, R.string.chat_streak_day_none_2_body, backdrop)
                    }
                }
            }
            summary.runs.isEmpty() -> MoriInfoPage(historyTitle, back, primary = toChat,
                secondary = MoriPageAction(stringResource(R.string.streak_action_how)) { open(StreakPage.Rules) }) { backdrop ->
                MoriPageCaption(historyCaption)
                MoriPageHeading(stringResource(R.string.chat_streak_empty_heading))
                MoriInfoCard(R.string.chat_streak_empty_1, R.string.chat_streak_empty_1_body, backdrop)
                MoriInfoCard(R.string.chat_streak_empty_2, R.string.chat_streak_empty_2_body, backdrop)
            }
            page == StreakPage.History -> ChatHistory(state, summary, friend, historyCaption, back, toChat, open)
            else -> MoriInfoPage(stringResource(R.string.chat_streak_calendar_title), back,
                primary = MoriPageAction(stringResource(R.string.streak_calendar_to_history)) { open(StreakPage.History) }, secondary = toChat) { backdrop ->
                MoriPageCaption(caption)
                Text(pluralStringResource(R.plurals.streak_calendar_totals, summary.best, summary.current, summary.best), color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                StreakMonthCard(state.month, state.days, state.today, backdrop, vm::shift) { open(StreakPage.Day(it)) }
                Text(stringResource(R.string.streak_calendar_legend), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
            }
        }
    }
}

@Composable
private fun ChatHome(state: ChatStreakUiState, summary: ChatStreakSummary, friend: String, caption: String, onBack: () -> Unit,
    open: (StreakPage) -> Unit, onLit: () -> Unit) {
    val copy = chatHomeCopy(summary)
    val ended = summary.phase == ChatStreakPhase.Ended
    val body = when {
        copy.dailyBody == R.string.chat_streak_daily_waiting_mine || copy.dailyBody == R.string.chat_streak_daily_waiting_theirs ||
            copy.dailyBody == R.string.chat_streak_daily_pair_body || copy.dailyBody == R.string.chat_streak_daily_month_body -> stringResource(copy.dailyBody, friend)
        else -> stringResource(copy.dailyBody)
    }
    val pill = StreakPillModel(stringResource(R.string.chat_streak_badge, chatBadgeWords(summary)), pluralStringResource(R.plurals.chat_streak_badge_label, summary.current, summary.current))
    val model = StreakHomeModel(stringResource(R.string.chat_streak_title), caption, pill, summary.current, chatFlameMode(summary), state.lightHome,
        stringResource(copy.headline),
        if (ended) pluralStringResource(R.plurals.streak_previous, summary.previous, summary.previous) else stringResource(R.string.streak_progress, summary.current, summary.goal),
        if (ended) null else summary.current.toFloat() / summary.goal,
        if (copy.noteArg != null) stringResource(copy.note, copy.noteArg) else stringResource(copy.note),
        stringResource(copy.dailyTitle), body,
        streakFlameDays(summary.runs.firstOrNull().takeIf { summary.current > 0 || ended }, state.today),
        stringResource(R.string.streak_rules_link))
    StreakHomeLayout(model, onBack, { open(StreakPage.Calendar) }, MoriPageAction(stringResource(copy.primary)) {
        when (copy.action) {
            ChatHomeAction.Conversation -> onBack()
            ChatHomeAction.Rules -> open(StreakPage.Rules)
            ChatHomeAction.Recovery -> open(StreakPage.Recovery)
        }
    }, null, { open(StreakPage.Rules) }, onLit) { count ->
        if (count >= CHAT_UNLOCK_DAYS) pluralStringResource(R.plurals.streak_days, count, count)
        else stringResource(R.string.streak_progress, count, CHAT_UNLOCK_DAYS)
    }
}

/** History 470:750: the current and best counts, the milestones, and what comes next. Never any message text. */
@Composable
private fun ChatHistory(state: ChatStreakUiState, summary: ChatStreakSummary, friend: String, caption: String, back: () -> Unit, toChat: MoriPageAction,
    open: (StreakPage) -> Unit) {
    val latest = summary.runs.first()
    val reached = milestonesOf(summary.runs.maxBy { it.days })
    val next = nextMilestone(summary.current)
    val latestMilestone = reached.lastOrNull()
    val today = state.today.format(StreakShortDate)
    MoriInfoPage(stringResource(R.string.streak_history_title), back,
        primary = latestMilestone?.let { MoriPageAction(stringResource(R.string.chat_streak_view_milestone)) { open(StreakPage.Reached(it.days)) } }, secondary = toChat) { backdrop ->
        MoriPageCaption(caption)
        MoriPageHeading(stringResource(R.string.chat_streak_history_heading))
        MoriInfoCard(pluralStringResource(R.plurals.chat_streak_history_totals, summary.current, summary.current, summary.best),
            stringResource(if (LocalDate.now(StreakZone) in latest) R.string.chat_streak_history_run_today else R.string.chat_streak_history_run_open,
                latest.start.format(StreakShortDate), latest.end.format(StreakShortDate), today), backdrop)
        MoriInfoCard(stringResource(R.string.chat_streak_history_recent),
            if (reached.isEmpty()) stringResource(R.string.streak_history_none)
            else reached.map { stringResource(R.string.streak_milestones_line, it.days, it.reachedOn.format(StreakShortDate)) }.joinToString("   |   "), backdrop)
        MoriInfoCard(stringResource(R.string.chat_streak_history_next, next), stringResource(R.string.chat_streak_history_next_body, summary.current, next, friend), backdrop)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoriPageChip(stringResource(R.string.streak_history_recovery), { open(StreakPage.Recovery) })
            for (milestone in reached) MoriPageChip(stringResource(R.string.streak_milestones_chip, milestone.days), { open(StreakPage.Reached(milestone.days)) })
        }
    }
}

/** Streak / Chat Badge 446:1040 in the Chat header (x 273): opens the streak; nothing until the days are known. */
@Composable
internal fun ChatStreakBadge(vm: ChatStreakViewModel, onClick: () -> Unit) {
    val state by vm.state.collectAsState()
    val summary = state.summary ?: return
    StreakPill(StreakPillModel(stringResource(R.string.chat_streak_badge, chatBadgeWords(summary)), pluralStringResource(R.plurals.chat_streak_badge_label, summary.current, summary.current)),
        chatFlameMode(summary), ignite = false, onClick = onClick, palette = flamePalette(summary.current))
    if (state.celebrate) StreakCelebration(summary.current, chatCelebrationWords(state.friend, summary.current), vm::celebrated) {
        vm.celebrated()
        onClick()
    }
}

/** The celebration's words for a conversation's milestone. */
@Composable
private fun chatCelebrationWords(friend: String?, days: Int) = CelebrationWords(
    stringResource(R.string.chat_streak_celebrate_title, days),
    stringResource(R.string.chat_streak_reached_1_body, friend ?: stringResource(R.string.chat_streak_friend)),
    stringResource(R.string.chat_streak_celebrate_view))
