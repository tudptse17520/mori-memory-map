package com.mori.memorymap.feature.streak

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.core.app.NotificationManagerCompat
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.feature.memory.Memory
import java.io.File

/** Everything the streak needs from outside; the debug host replaces it with stores in its cache. */
class StreakServices(
    val photo: StreakDayStore,
    val reminders: ReminderStore,
    val scheduler: ReminderScheduler,
    val deviceAllows: () -> Boolean,
    /** The days counted for one conversation; separate per pair. */
    val chatLog: (pairId: String) -> StreakDayStore,
    /** Account deletion only. Signing out keeps them: a streak must survive it, and each log belongs to one pair. */
    val forgetChats: () -> Unit = {},
) {
    companion object {
        fun of(context: Context): StreakServices {
            val app = context.applicationContext
            return StreakServices(StreakDayStore.of(app), ReminderStore.of(app), AlarmReminderScheduler(app),
                { NotificationManagerCompat.from(app).areNotificationsEnabled() }, { pair -> StreakDayStore.forChat(app, pair) }, { StreakDayStore.forgetChats(app) })
        }
    }
}

/** How the streak leaves its own pages. */
internal class StreakExits(val back: () -> Unit, val capture: () -> Unit, val memory: (Memory) -> Unit, val map: () -> Unit,
    val permissions: () -> Unit)

/** "|"-joined page codes: small, and a plain String survives process death with no saver. */
private val retiredReminderPages = setOf(StreakPage.Reminders, StreakPage.ReminderSettings, StreakPage.ReminderTime,
    StreakPage.NotificationDenied, StreakPage.NotificationsQuiet)
private fun decodeStack(text: String): List<StreakPage> = if (text.isEmpty()) emptyList() else text.split('|').mapNotNull(StreakPage::decode).filterNot { it in retiredReminderPages }
private fun encodeStack(stack: List<StreakPage>): String = stack.joinToString("|") { it.encode() }

/**
 * Photo Streak and its pages as one app route with its own small stack: pages open one another freely (calendar →
 * day → memories), which the root navigator, one entry per route, is not meant for. Opening a page already open returns
 * to it. [start] null is the home (447:…).
 */
@Composable
internal fun PhotoStreakRoute(start: StreakPage?, vm: PhotoStreakViewModel, exits: StreakExits) {
    var saved by rememberSaveable { mutableStateOf("") }
    val stack = decodeStack(saved)
    val open = { page: StreakPage ->
        val at = stack.indexOf(page)
        saved = encodeStack(if (at >= 0) stack.take(at + 1) else stack + page)
    }
    val back = { if (stack.isEmpty()) exits.back() else saved = encodeStack(stack.dropLast(1)) }
    BackHandler(stack.isNotEmpty()) { saved = encodeStack(stack.dropLast(1)) }
    val state by vm.state.collectAsState()
    AnimatedContent(stack, transitionSpec = {
        val page = tween<IntOffset>(MoriMotion.PAGE_MILLIS, easing = MoriMotion.EmphasizedDecelerate)
        val fade = tween<Float>(MoriMotion.PAGE_MILLIS, easing = MoriMotion.EmphasizedDecelerate)
        if (targetState.size >= initialState.size) (slideInHorizontally(page) { it / 3 } + fadeIn(fade)) togetherWith
            (slideOutHorizontally(page) { -it / 8 } + fadeOut(fade))
        else (slideInHorizontally(page) { -it / 8 } + fadeIn(fade)) togetherWith (slideOutHorizontally(page) { it / 3 } + fadeOut(fade))
    }, label = "streakPages") { pages ->
        StreakPageContent(pages.lastOrNull() ?: start?.takeUnless { it in retiredReminderPages }, state, vm, exits, open, back)
    }
}

@Composable
private fun StreakPageContent(page: StreakPage?, state: PhotoStreakUiState, vm: PhotoStreakViewModel,
    exits: StreakExits, open: (StreakPage) -> Unit, back: () -> Unit) {
    val calendar = { open(StreakPage.Calendar) }
    val go = StreakHistoryActions(open, exits.memory, exits.capture, exits.map, calendar, back)
    val photo: (Memory) -> File? = vm::photo
    when (page) {
        StreakPage.Rules -> StreakRulesPage(back, calendar) { open(StreakPage.NotCounted) }
        StreakPage.NotCounted -> StreakNotCountedPage(back, calendar, exits.capture)
        StreakPage.Recovery -> StreakRecoveryPage(back, exits.capture, state.recovery, vm::recover)
        is StreakPage.Reached -> StreakReachedPage(page.days, go)
        else -> {
            // These pages read the counted days: while those are unknown no number or empty state may be drawn.
            val summary = state.summary
            when {
                summary == null -> StreakDataUnready(state.unavailable, back, vm::retry)
                page == null -> {
                    PhotoStreakHome(state, summary, back, StreakHomeActions(exits.capture, open), vm::homeLit)
                    if (state.celebrate) StreakCelebration(summary.current, photoCelebrationWords(summary.current), vm::celebrated) {
                        vm.celebrated()
                        open(StreakPage.Reached(summary.current))
                    }
                }
                page is StreakPage.Day -> StreakDayPage(state, page.date, go, photo)
                summary.runs.isEmpty() -> StreakEmptyPage(go)
                page == StreakPage.Calendar -> StreakCalendarPage(state, summary, back, vm::shift, open)
                page == StreakPage.History -> StreakHistoryPage(state, summary, go)
                page == StreakPage.Memories -> StreakMemoriesPage(state, summary, go, photo)
                page == StreakPage.Milestones -> StreakMilestonesPage(summary, go)
            }
        }
    }
}

/** The celebration's words for a photo milestone. */
@Composable
internal fun photoCelebrationWords(days: Int) = CelebrationWords(
    stringResource(R.string.streak_celebrate_title, days),
    stringResource(R.string.streak_reached_1_body),
    stringResource(R.string.streak_celebrate_view))
