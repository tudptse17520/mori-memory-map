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
import java.time.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Monday-first weeks, including empty leading/trailing cells; no prototype dates or fake markers. */
fun calendarCells(month: YearMonth): List<LocalDate?> {
    val leading = month.atDay(1).dayOfWeek.value - 1
    val count = ((leading + month.lengthOfMonth() + 6) / 7) * 7
    return List(count) { i -> (i - leading + 1).takeIf { it in 1..month.lengthOfMonth() }?.let(month::atDay) }
}
fun datedMemories(memories: List<Memory>, month: YearMonth, zone: ZoneId): Map<LocalDate, List<Memory>> =
    memories.sortedWith(compareByDescending<Memory> { it.createdAtMillis }.thenBy { it.id })
        .groupBy { Instant.ofEpochMilli(it.createdAtMillis).atZone(zone).toLocalDate() }
        .filterKeys { YearMonth.from(it) == month }

@Immutable
data class MemoryCalendarState(val month: YearMonth, val selected: LocalDate? = null,
    val days: Map<LocalDate, List<Memory>> = emptyMap(), val available: Boolean = true,
    /** Today in the calendar's zone, so the grid marks it without reading a clock itself. */
    val today: LocalDate? = null)

class MemoryCalendarViewModel(
    val repository: MemoryRepository, private val drafts: DraftStore,
    private val shared: SharedMemoryFilter = SharedMemoryFilter(),
    private val zone: ZoneId = ZoneId.systemDefault(), private val clock: Clock = Clock.systemUTC(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private fun today() = LocalDate.now(clock.withZone(zone))
    private val month = MutableStateFlow(runCatching { YearMonth.parse(drafts.get("month")) }.getOrNull() ?: YearMonth.from(today()))
    private val selected = MutableStateFlow(runCatching { LocalDate.parse(drafts.get("day")) }.getOrNull()?.takeIf { YearMonth.from(it) == month.value })
    val state: StateFlow<MemoryCalendarState> = combine(repository.memories, shared.applied, month, selected) { everything, filter, m, day ->
        val memories = everything?.awake()
        MemoryCalendarState(m, day, datedMemories(applyFilter(memories.orEmpty(), filter), m, zone), memories != null,
            today())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MemoryCalendarState(month.value, today = today()))

    fun shift(delta: Long) {
        val next = runCatching { month.value.plusMonths(delta) }.getOrNull() ?: return
        month.value = next; selected.value = null
        drafts.set("month", next.toString()); drafts.set("day", "")
    }
    fun day(date: LocalDate) {
        if (YearMonth.from(date) != month.value) return
        selected.value = date; drafts.set("day", date.toString())
    }
    fun showToday() {
        val now = today(); month.value = YearMonth.from(now); day(now)
        drafts.set("month", month.value.toString())
    }
}
