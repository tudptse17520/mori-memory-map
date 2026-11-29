package com.mori.memorymap.feature.map

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The filter applied across the app (UI17 E2): Memory Map, Timeline and Search show the same choice, so it stays when
 * switching tabs (one instance per process, [com.mori.memorymap.feature.memory.MemoryStores]; a new one in tests). It
 * lives in memory only: nothing about the user's choice is written anywhere.
 */
class SharedMemoryFilter {
    private val mutable = MutableStateFlow(MemoryFilter())
    val applied: StateFlow<MemoryFilter> = mutable.asStateFlow()

    fun apply(filter: MemoryFilter) {
        mutable.value = filter
    }

    fun clear() {
        mutable.value = MemoryFilter()
    }
}

/**
 * The Filters sheet's draft (42:1418) for a screen other than the map (UI17 E2: Timeline): open on the applied
 * filter, edit, "Áp dụng" writes it to [shared] (refused when nothing would match), Back keeps the applied one.
 */
class FilterSheetModel(private val shared: SharedMemoryFilter, private val memories: () -> List<Memory>) {
    private val mutable = MutableStateFlow<FilterSheetState?>(null)
    val sheet: StateFlow<FilterSheetState?> = mutable.asStateFlow()

    fun open() {
        mutable.value = sheetFor(shared.applied.value)
    }

    fun close() {
        mutable.value = null
    }

    fun year(year: Int?) = edit { it.copy(year = year) }

    fun group(group: MemoryGroup?) = edit { it.copy(group = group) }

    fun place(option: PlaceOption) = edit {
        if (it.place == option.key) it.copy(place = null, placeLabel = null) else it.copy(place = option.key, placeLabel = option.label)
    }

    fun location(location: LocationFilter) = edit { it.copy(location = location) }

    fun reset() = edit { MemoryFilter() }

    fun apply() {
        val current = mutable.value ?: return
        if (current.matches == 0) return
        shared.apply(current.draft)
        mutable.value = null
    }

    /** The store changed while the sheet is open: counts and options follow. */
    fun refresh() {
        mutable.value = mutable.value?.let { sheetFor(it.draft) }
    }

    private fun edit(change: (MemoryFilter) -> MemoryFilter) {
        mutable.value = mutable.value?.let { sheetFor(change(it.draft)) }
    }

    private fun sheetFor(draft: MemoryFilter): FilterSheetState {
        val list = memories()
        return FilterSheetState(draft, filterYears(list), filterPlaces(list), applyFilter(list, draft).size)
    }
}
