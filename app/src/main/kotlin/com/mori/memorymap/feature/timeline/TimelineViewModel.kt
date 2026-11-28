package com.mori.memorymap.feature.timeline

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** One "THÁNG n" section of the selected year: its memories, newest first. */
@Immutable
data class TimelineMonth(val year: Int, val month: Int, val memories: List<Memory>)

/** What Support 27 Main Timeline 42:1639 shows, from the memories saved on this device only. */
@Immutable
sealed interface TimelineContent {
    /** The store cannot be read (not loaded, damaged index, no store): no list and no empty claim. */
    data object Unavailable : TimelineContent

    /** No memory saved yet: S1 No memories 42:1954. */
    data object Empty : TimelineContent

    /** UI17 E2: memories exist but none matches the applied filter (not the "no memories yet" screen). */
    data object NoMatch : TimelineContent

    /** Year chips (years that have memories, newest first), the selected one, and its months (newest first). */
    data class Ready(val years: List<Int>, val selectedYear: Int, val months: List<TimelineMonth>) : TimelineContent
}

/** [timelineOf] after the applied filter; a filter that leaves nothing is [TimelineContent.NoMatch]. Pure. */
internal fun filteredTimeline(memories: List<Memory>?, filter: com.mori.memorymap.feature.map.MemoryFilter,
    requestedYear: Int?, zone: ZoneId): TimelineContent {
    if (memories == null || filter.isDefault) return timelineOf(memories, requestedYear, zone)
    val kept = com.mori.memorymap.feature.map.applyFilter(memories, filter)
    return if (memories.isNotEmpty() && kept.isEmpty()) TimelineContent.NoMatch else timelineOf(kept, requestedYear, zone)
}

/**
 * Groups [memories] by calendar year and month in [zone]. The selected year is [requestedYear] when it still has
 * memories, otherwise the newest year. Within a month the newest memory comes first (equal times: by id, stable).
 */
internal fun timelineOf(memories: List<Memory>?, requestedYear: Int?, zone: ZoneId): TimelineContent {
    if (memories == null) return TimelineContent.Unavailable
    if (memories.isEmpty()) return TimelineContent.Empty
    val dated = memories.map { it to Instant.ofEpochMilli(it.createdAtMillis).atZone(zone) }
    val years = dated.map { it.second.year }.distinct().sortedDescending()
    val year = requestedYear?.takeIf { it in years } ?: years.first()
    val months = dated.filter { it.second.year == year }
        .sortedWith(compareByDescending<Pair<Memory, ZonedDateTime>> { it.first.createdAtMillis }.thenBy { it.first.id })
        .groupBy { it.second.monthValue }
        .map { (month, entries) -> TimelineMonth(year, month, entries.map { it.first }) }
    return TimelineContent.Ready(years, year, months)
}

/**
 * Main Timeline state. Reads the local memory store only (no server, no sample data); the selected year chip is kept
 * in [drafts] so it survives process death (a year, not personal data).
 */
class TimelineViewModel(
    private val repository: MemoryRepository,
    private val drafts: DraftStore,
    private val zone: ZoneId = ZoneId.systemDefault(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    /** UI17 E2: the filter shared with Memory Map and Search. */
    private val shared: com.mori.memorymap.feature.map.SharedMemoryFilter = com.mori.memorymap.feature.map.SharedMemoryFilter(),
) : ViewModel(scope) {
    private val year = MutableStateFlow(drafts.get(KEY_YEAR)?.toIntOrNull())

    val filter: StateFlow<com.mori.memorymap.feature.map.MemoryFilter> = shared.applied

    /** UI17 E2 (inferred entry, owner to approve): Filters 42:1418 opened from the Timeline. */
    val filters = com.mori.memorymap.feature.map.FilterSheetModel(shared) { repository.memories.value.orEmpty() }

    val state: StateFlow<TimelineContent> = combine(repository.memories, year, shared.applied) { memories, selected, applied ->
        filteredTimeline(memories, applied, selected, zone)
    }.stateIn(viewModelScope, SharingStarted.Eagerly,
        filteredTimeline(repository.memories.value, shared.applied.value, year.value, zone))

    fun clearFilter() = shared.clear()

    fun selectYear(selected: Int) {
        year.value = selected
        drafts.set(KEY_YEAR, selected.toString())
    }

    /** The memory's photo in the app's private store, or null when it is missing. */
    fun photo(memory: Memory): File? = repository.photo(memory)

    private companion object {
        const val KEY_YEAR = "year"
    }
}
