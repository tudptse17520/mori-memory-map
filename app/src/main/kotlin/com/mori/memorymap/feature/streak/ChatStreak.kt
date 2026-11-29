package com.mori.memorymap.feature.streak

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.R
import com.mori.memorymap.feature.friends.ChatFeed
import com.mori.memorymap.feature.friends.ChatMessage
import com.mori.memorymap.feature.friends.ChatRepository
import com.mori.memorymap.feature.friends.FriendsRepository
import com.mori.memorymap.feature.friends.FriendsResult
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** "Ba ngày liên tiếp mới mở huy hiệu" (450:524). */
const val CHAT_UNLOCK_DAYS = 3

/** The chat log stores days only; this is the placeholder where the photo log keeps a memory id. */
internal const val CHAT_DAY_MARK = "both"

/** Who has written on one day. A message counts once the server has it: a pending or failed one has no time yet. */
@Immutable
data class ChatDayActivity(val mine: Boolean, val theirs: Boolean) {
    val complete: Boolean get() = mine && theirs
}

/** Each day's activity from the messages at hand. Pure. */
fun chatActivity(messages: List<ChatMessage>): Map<LocalDate, ChatDayActivity> {
    val days = HashMap<LocalDate, ChatDayActivity>()
    for (message in messages) {
        val at = message.sentAtMillis?.takeIf { !message.pending } ?: continue
        val day = streakDay(at)
        val seen = days[day] ?: ChatDayActivity(mine = false, theirs = false)
        days[day] = if (message.fromMe) seen.copy(mine = true) else seen.copy(theirs = true)
    }
    return days
}

/** The chat frames: [Waiting] has one side of today and nothing running (448:4549). */
enum class ChatStreakPhase { Empty, Waiting, Completed, AtRisk, Ended }

@Immutable
data class ChatStreakSummary(val phase: ChatStreakPhase, val current: Int, val best: Int, val previous: Int, val goal: Int,
    val runs: List<StreakRun>, val today: ChatDayActivity) {
    val unlocked: Boolean get() = current >= CHAT_UNLOCK_DAYS
}

/** The first goal is unlocking, then the photo streak's milestones. Pure. */
fun chatStreakGoal(count: Int): Int = if (count <= CHAT_UNLOCK_DAYS) CHAT_UNLOCK_DAYS else streakGoal(count)

/** Pure: [days] are the complete days known; [activity] says how far today has got. */
fun chatStreakSummary(days: Collection<LocalDate>, activity: ChatDayActivity?, today: LocalDate): ChatStreakSummary {
    val todayActivity = activity ?: ChatDayActivity(mine = false, theirs = false)
    val all = if (todayActivity.complete) days + today else days
    val photo = photoStreakSummary(all, today)
    val oneSided = todayActivity.mine || todayActivity.theirs
    val phase = when (photo.phase) {
        StreakPhase.Completed -> ChatStreakPhase.Completed
        StreakPhase.AtRisk -> ChatStreakPhase.AtRisk
        StreakPhase.Empty -> if (oneSided) ChatStreakPhase.Waiting else ChatStreakPhase.Empty
        StreakPhase.Missed, StreakPhase.Ended -> if (oneSided) ChatStreakPhase.Waiting else ChatStreakPhase.Ended
    }
    return ChatStreakSummary(phase, photo.current, photo.best, photo.previous, chatStreakGoal(photo.current), photo.runs, todayActivity)
}

/** Where the chat home's main button goes. */
enum class ChatHomeAction { Conversation, Rules, Recovery }

@Immutable
data class ChatHomeCopy(
    @param:StringRes val headline: Int,
    @param:StringRes val note: Int,
    val noteArg: Int?,
    @param:StringRes val dailyTitle: Int,
    @param:StringRes val dailyBody: Int,
    @param:StringRes val primary: Int,
    val action: ChatHomeAction,
)

/** Figma's text per state: 448:4503 … 449:614, 452:5443. Other counts read like Active. Pure. */
fun chatHomeCopy(summary: ChatStreakSummary): ChatHomeCopy {
    val count = summary.current
    val back = R.string.chat_streak_back_chat
    val details = R.string.streak_action_details
    val more = R.string.chat_streak_rules_details
    fun copy(head: Int, note: Int, arg: Int?, title: Int, body: Int, primary: Int, action: ChatHomeAction = ChatHomeAction.Rules) =
        ChatHomeCopy(head, note, arg, title, body, primary, action)
    val two = R.string.chat_streak_daily_done
    val extra = R.string.chat_streak_daily_extra
    return when (summary.phase) {
        ChatStreakPhase.Empty -> copy(R.string.chat_streak_head_empty, R.string.chat_streak_note_empty, null, R.string.chat_streak_daily_none,
            R.string.chat_streak_daily_none_body, back, ChatHomeAction.Conversation)
        ChatStreakPhase.Waiting -> copy(R.string.chat_streak_head_waiting, R.string.chat_streak_note_waiting, null, R.string.chat_streak_daily_waiting,
            if (summary.today.mine) R.string.chat_streak_daily_waiting_mine else R.string.chat_streak_daily_waiting_theirs, back, ChatHomeAction.Conversation)
        ChatStreakPhase.AtRisk -> copy(R.string.chat_streak_head_at_risk, R.string.streak_note_at_risk, null, R.string.chat_streak_daily_open,
            R.string.chat_streak_daily_open_body, back, ChatHomeAction.Conversation)
        ChatStreakPhase.Ended -> copy(R.string.chat_streak_head_ended, R.string.chat_streak_note_ended, null, R.string.chat_streak_daily_ended,
            R.string.chat_streak_daily_ended_body, R.string.streak_action_learn, ChatHomeAction.Recovery)
        ChatStreakPhase.Completed -> when {
            count == 1 -> copy(R.string.chat_streak_head_1, R.string.chat_streak_note_left, 2, two, R.string.chat_streak_daily_valid, more)
            count == 2 -> copy(R.string.chat_streak_head_2, R.string.chat_streak_note_left, 1, two, R.string.chat_streak_daily_once, more)
            count == 3 -> copy(R.string.chat_streak_head_3, R.string.chat_streak_note_3, null, R.string.chat_streak_daily_pair, R.string.chat_streak_daily_pair_body, details)
            count == 6 -> copy(R.string.chat_streak_head_6, R.string.streak_note_next, 7, two, extra, details)
            count == 7 -> copy(R.string.chat_streak_head_7, R.string.streak_note_reached, 7, R.string.chat_streak_daily_week, R.string.chat_streak_daily_week_body, details)
            count == 30 -> copy(R.string.chat_streak_head_30, R.string.streak_note_30, null, R.string.chat_streak_daily_month, R.string.chat_streak_daily_month_body, details)
            isMilestone(count) -> copy(R.string.chat_streak_head_active, R.string.streak_note_reached, count, R.string.chat_streak_daily_week, R.string.chat_streak_daily_week_body, details)
            else -> copy(R.string.chat_streak_head_active, R.string.streak_note_next, nextMilestone(count), two, extra, details)
        }
    }
}

/** What the chat streak pages read. [summary] is null while the days cannot be trusted. */
@Immutable
data class ChatStreakUiState(
    val loading: Boolean,
    val unavailable: Boolean,
    val friend: String?,
    val today: LocalDate,
    val summary: ChatStreakSummary?,
    val days: Set<LocalDate>,
    val month: YearMonth,
    val lightHome: Boolean,
    val celebrate: Boolean = false,
    /** Streak recovery for the two of us (owner 2026-11-16). */
    val recovery: StreakRecovery? = null,
) {
    val flames: List<Boolean> get() = recentFlames(days, today)
}

/**
 * The streak of one conversation, worked out from the messages both people can already read: no extra data in the
 * cloud, and message text never reaches these pages. Complete days are also kept on this device, so the streak survives
 * after older messages fall outside the window read here. A loading error is never a missed day (470:870).
 */
class ChatStreakViewModel(
    private val log: StreakDayStore,
    private val feed: Flow<ChatFeed>,
    friend: suspend () -> String?,
    private val today: () -> LocalDate = { streakDay(System.currentTimeMillis()) },
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    /** Days restored by either of us, kept with the conversation (owner 2026-11-16). */
    recovered: Flow<Set<String>> = kotlinx.coroutines.flow.emptyFlow(),
    /** Restores a day for both of us; true when the server took it. */
    private val restore: suspend (LocalDate) -> Boolean = { false },
) : ViewModel(scope) {
    private val month = MutableStateFlow(YearMonth.from(today()))
    private val name = MutableStateFlow<String?>(null)
    private val current = MutableStateFlow<ChatFeed>(ChatFeed.Loading)

    init {
        viewModelScope.launch { name.value = friend() }
        viewModelScope.launch {
            recovered.collect { days -> days.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.forEach(log::recover) }
        }
        viewModelScope.launch {
            feed.collect { next ->
                current.value = next
                if (next is ChatFeed.Ready) chatActivity(next.messages).filterValues { it.complete }.keys.forEach { log.record(it, CHAT_DAY_MARK) }
            }
        }
    }

    val state: StateFlow<ChatStreakUiState> = combine(log.flow, current, name, month) { data, feedNow, friendName, shown ->
        val day = today()
        val ready = data as? StreakData.Ready
        val messages = feedNow as? ChatFeed.Ready
        val summary = if (ready == null || messages == null) null else chatStreakSummary(ready.days.keys, chatActivity(messages.messages)[day], day)
        ChatStreakUiState(
            loading = feedNow is ChatFeed.Loading || data is StreakData.Loading,
            unavailable = feedNow is ChatFeed.Failed || data is StreakData.Unavailable,
            friend = friendName,
            today = day,
            summary = summary,
            days = ready?.days?.keys.orEmpty(),
            month = shown,
            lightHome = ready != null && day in ready.days && ready.lit[FlameSurface.Home] != day,
            celebrate = ready != null && shouldCelebrate(ready, day),
            recovery = ready?.let { r -> streakRecovery(r.days.keys, r.days.filterValues { RECOVERED_MARK in it }.keys, day) },
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ChatStreakUiState(true, false, null, today(), null, emptySet(), month.value, false))

    /** Either of us restores yesterday, no asking the other (owner 2026-11-16); it shows on both phones. */
    fun recover() {
        val recovery = state.value.recovery ?: return
        val day = recovery.missedDay ?: return
        if (!recovery.canRecover) return
        viewModelScope.launch { if (restore(day)) log.recover(day) }
    }

    fun shift(delta: Int) {
        val next = month.value.plusMonths(delta.toLong())
        if (!next.isAfter(YearMonth.from(today()))) month.value = next
    }

    fun homeLit() = log.markLit(FlameSurface.Home, today())

    fun celebrated() = log.markLit(FlameSurface.Celebration, today())

    companion object {
        /** The friend's name from the accepted friends list; null leaves the words without a name. */
        suspend fun friendName(friends: FriendsRepository, pairId: String): String? =
            (friends.overview() as? FriendsResult.Ok)?.value?.friends?.firstOrNull { it.pairId == pairId }?.name

        fun feed(chat: ChatRepository, pairId: String): Flow<ChatFeed> = chat.messages(pairId, CHAT_STREAK_WINDOW)
    }
}

/** Enough messages to see today and the recent days; older complete days come from this device's log. */
private const val CHAT_STREAK_WINDOW = 300L

/** The Chat screen's badge; null until the days are known. Pure. */
fun chatBadgeWords(summary: ChatStreakSummary): String = when {
    summary.phase == ChatStreakPhase.AtRisk && summary.unlocked -> "!"
    summary.unlocked -> summary.current.toString()
    else -> "${summary.current}/$CHAT_UNLOCK_DAYS"
}

/** Flame for a chat state: as the photo streak, with one side of today shown as a low flame only if a run is going. Pure. */
fun chatFlameMode(summary: ChatStreakSummary) = flameMode(when (summary.phase) {
    ChatStreakPhase.Completed -> StreakPhase.Completed
    ChatStreakPhase.AtRisk -> StreakPhase.AtRisk
    else -> StreakPhase.Ended
}, summary.current)
