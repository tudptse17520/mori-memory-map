package com.mori.memorymap.feature.streak

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Everything the streak pages read. [summary] is null while [data] is loading or unavailable. */
@Immutable
data class PhotoStreakUiState(
    val loading: Boolean,
    val unavailable: Boolean,
    val today: LocalDate,
    val summary: PhotoStreakSummary?,
    val days: Map<LocalDate, Set<String>>,
    val month: YearMonth,
    val memories: List<Memory>,
    val lightHome: Boolean,
    /** Today reached a milestone that has not been celebrated yet (owner request 2026-11-11). */
    val celebrate: Boolean = false,
    /** Streak recovery: how many, and whether yesterday can be restored now. Null until the days are read. */
    val recovery: StreakRecovery? = null,
) {
    val calendar: List<StreakCalendarDay> get() = streakCalendar(month, days.keys, today)
    val flames: List<Boolean> get() = recentFlames(days.keys, today)

    /** Memories the user still has that earned [day], newest first: nothing is inferred from the day itself. */
    fun memoriesOf(day: LocalDate): List<Memory> = days[day].orEmpty().let { ids -> memories.filter { it.id in ids } }

    /** Memories still here from the [run], newest first. */
    fun memoriesOf(run: StreakRun): List<Memory> = run.let { r ->
        val ids = days.filterKeys { it in r }.values.flatten().toSet()
        memories.filter { it.id in ids }
    }
}

/** The whole Photo Streak graph shares one of these per entry; the pure rules live in PhotoStreak.kt. */
class PhotoStreakViewModel(
    private val store: StreakDayStore,
    private val repository: MemoryRepository,
    private val today: () -> LocalDate = { streakDay(System.currentTimeMillis()) },
) : ViewModel() {
    private val month = MutableStateFlow(YearMonth.from(today()))

    val state: StateFlow<PhotoStreakUiState> = combine(store.flow, repository.memories, month) { data, memories, shown ->
        val day = today()
        val ready = data as? StreakData.Ready
        PhotoStreakUiState(
            loading = data is StreakData.Loading,
            unavailable = data is StreakData.Unavailable,
            today = day,
            summary = ready?.let { photoStreakSummary(it.days.keys, day) },
            days = ready?.days.orEmpty(),
            month = shown,
            memories = memories.orEmpty().sortedByDescending { it.createdAtMillis },
            lightHome = ready != null && day in ready.days && ready.lit[FlameSurface.Home] != day,
            celebrate = ready != null && shouldCelebrate(ready, day),
            recovery = ready?.let { r -> streakRecovery(r.days.keys, r.days.filterValues { RECOVERED_MARK in it }.keys, day) },
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, PhotoStreakUiState(true, false, today(), null, emptyMap(), month.value, emptyList(), false))

    /** Restores yesterday with one recovery, when allowed (owner 2026-11-16). */
    fun recover() {
        val recovery = state.value.recovery ?: return
        if (recovery.canRecover) store.recover(recovery.missedDay!!)
    }

    fun retry() = store.load()

    /** Never past the current month: there is nothing to see there yet. */
    fun shift(delta: Int) {
        val next = month.value.plusMonths(delta.toLong())
        if (!next.isAfter(YearMonth.from(today()))) month.value = next
    }

    fun homeLit() = store.markLit(FlameSurface.Home, today())

    fun celebrated() = store.markLit(FlameSurface.Celebration, today())

    fun photo(memory: Memory): File? = repository.photo(memory)
}

/** The Memory Map badge's state. */
@Immutable
data class StreakBadgeState(val count: Int, val phase: StreakPhase, val ignite: Boolean, val celebrate: Boolean = false)

/** Today's run has just reached a milestone and nothing has celebrated it yet. Pure. */
fun shouldCelebrate(ready: StreakData.Ready, today: java.time.LocalDate): Boolean {
    if (today !in ready.days || ready.lit[FlameSurface.Celebration] == today) return false
    return isMilestone(photoStreakSummary(ready.days.keys, today).current)
}

/** Pure; null while the data cannot be trusted (no badge rather than a wrong "0"). */
fun streakBadge(data: StreakData, today: LocalDate): StreakBadgeState? {
    val ready = data as? StreakData.Ready ?: return null
    val summary = photoStreakSummary(ready.days.keys, today)
    return StreakBadgeState(summary.current, summary.phase, summary.completedToday && ready.lit[FlameSurface.Badge] != today,
        shouldCelebrate(ready, today))
}
