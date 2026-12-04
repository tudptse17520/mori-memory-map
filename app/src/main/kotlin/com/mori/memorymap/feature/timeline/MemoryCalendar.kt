package com.mori.memorymap.feature.timeline

import com.mori.memorymap.feature.memory.awake
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.map.SharedMemoryFilter
import com.mori.memorymap.feature.map.applyFilter
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.control.AppControlStore
import com.mori.memorymap.feature.settings.IcuLunarCalendarSource
import java.time.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Monday-first weeks, including empty leading/trailing cells; no prototype dates or fake markers. */
fun calendarCells(month: YearMonth): List<LocalDate?> {
    val leading = month.atDay(1).dayOfWeek.value - 1
    val count = ((leading + month.lengthOfMonth() + 6) / 7) * 7
    return List(count) { i -> (i - leading + 1).takeIf { it in 1..month.lengthOfMonth() }?.let(month::atDay) }
}
private fun calendarIndex(memories: List<Memory>, zone: ZoneId): Map<YearMonth, Map<LocalDate, List<Memory>>> =
    memories.sortedWith(compareByDescending<Memory> { it.createdAtMillis }.thenBy { it.id })
        .groupBy { Instant.ofEpochMilli(it.createdAtMillis).atZone(zone).toLocalDate() }
        .entries.groupBy { YearMonth.from(it.key) }
        .mapValues { (_, days) -> days.associate { it.key to it.value } }

fun datedMemories(memories: List<Memory>, month: YearMonth, zone: ZoneId): Map<LocalDate, List<Memory>> =
    calendarIndex(memories, zone)[month].orEmpty()

@Immutable
data class MemoryCalendarState(val month: YearMonth, val selected: LocalDate? = null,
    val days: Map<LocalDate, List<Memory>> = emptyMap(), val available: Boolean = true,
    /** Today in the calendar's zone, so the grid marks it without reading a clock itself. */
    val today: LocalDate? = null, val archiveMonths: List<YearMonth> = emptyList(),
    val records: List<Memory> = emptyList(),
    val occasions: Map<LocalDate, List<CalendarOccasion>> = emptyMap())

class MemoryCalendarViewModel(
    val repository: MemoryRepository, private val drafts: DraftStore,
    private val shared: SharedMemoryFilter = SharedMemoryFilter(),
    private val zone: ZoneId = ZoneId.systemDefault(), private val clock: Clock = Clock.systemUTC(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private fun today() = LocalDate.now(clock.withZone(zone))
    private data class DateSelection(val month: YearMonth, val day: LocalDate? = null)
    private val initialMonth = runCatching { YearMonth.parse(drafts.get("month")) }.getOrNull() ?: YearMonth.from(today())
    private val selection = MutableStateFlow(DateSelection(initialMonth,
        runCatching { LocalDate.parse(drafts.get("day")) }.getOrNull()?.takeIf { YearMonth.from(it) == initialMonth }))
    private val currentDate = MutableStateFlow(today())
    private val occasions = combine(
        selection.map { it.month }.distinctUntilChanged(),
        AppControlStore.state.map { it.calendarOccasions }.distinctUntilChanged(),
    ) { month, updates -> month to calendarOccasions(month, IcuLunarCalendarSource(), updates) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val index = combine(repository.memories, shared.applied) { memories, filter ->
        memories?.let { calendarIndex(applyFilter(it.awake(), filter), zone) }
    }.flowOn(Dispatchers.Default)
    val filter = shared.applied
    val state: StateFlow<MemoryCalendarState> = combine(index, selection, currentDate, occasions) { months, picked, now, events ->
        val days = months?.get(picked.month).orEmpty()
        MemoryCalendarState(picked.month, picked.day, days, months != null, now, months?.keys?.toList().orEmpty(),
            picked.day?.let { days[it].orEmpty() } ?: days.values.flatten(), events?.takeIf { it.first == picked.month }?.second.orEmpty())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MemoryCalendarState(initialMonth, today = today()))

    fun shift(delta: Long) {
        val next = runCatching { selection.value.month.plusMonths(delta) }.getOrNull() ?: return
        showMonth(next)
    }

    fun showMonth(month: YearMonth) = choose(DateSelection(month))

    fun clearFilter() = shared.clear()

    fun refreshToday() {
        val now = today()
        val previous = currentDate.value
        currentDate.value = now
        if (selection.value == DateSelection(YearMonth.from(previous)) && YearMonth.from(now) != YearMonth.from(previous)) {
            showMonth(YearMonth.from(now))
        }
    }

    fun day(date: LocalDate) {
        val month = selection.value.month
        if (YearMonth.from(date) == month) choose(DateSelection(month, date))
    }
    fun showToday() {
        val now = today()
        choose(DateSelection(YearMonth.from(now), now))
    }

    private fun choose(next: DateSelection) {
        selection.value = next
        drafts.set("month", next.month.toString())
        drafts.set("day", next.day?.toString().orEmpty())
    }
}
