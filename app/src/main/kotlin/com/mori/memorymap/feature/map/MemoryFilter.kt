package com.mori.memorymap.feature.map

import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryGroup
import com.mori.memorymap.feature.memory.yearOf
import com.mori.memorymap.feature.search.foldForSearch

/** Whether a memory has a location the user attached. Logic only: Figma 42:1418 has no row for it (UI12 F). */
enum class LocationFilter { Any, WithLocation, WithoutLocation }

/**
 * Filters 42:1418 over the memories on this device (UI12 F). [year]: one calendar year, null = "Tất cả". [place]: the
 * folded key of a place group ([placeGroupKey]), null = every place. Conditions combine with AND. Pure.
 */
@Immutable
data class MemoryFilter(
    val year: Int? = null,
    val place: String? = null,
    val location: LocationFilter = LocationFilter.Any,
    /** How the sheet labelled [place] (for the Filters row description); not part of the match. */
    val placeLabel: String? = null,
    val group: MemoryGroup? = null,
) {
    val isDefault: Boolean get() = this == MemoryFilter()
}

/** One "Địa điểm" chip: [label] as first written by the newest memory of the group, [key] its folded form. */
@Immutable
data class PlaceOption(val key: String, val label: String, val count: Int)

/**
 * The place group of a memory: the last part of its place name ("Thủ Đức, Hồ Chí Minh" → "Hồ Chí Minh"), the
 * city/province level of Figma's "TP.HCM / Đà Lạt / Nha Trang" chips. Null without a location or a place name.
 */
fun placeGroupOf(memory: Memory): String? =
    memory.placeName?.takeIf { memory.location != null }?.substringAfterLast(',')?.trim()?.takeIf { it.isNotEmpty() }

/** Folded like Search, so "Hồ Chí Minh" and "Ho Chi Minh" are one group. */
fun placeGroupKey(label: String): String = foldForSearch(label)

/** Years that have memories, newest first. */
fun filterYears(memories: List<Memory>): List<Int> = memories.map { yearOf(it.createdAtMillis) }.distinct().sortedDescending()

/** Place groups, most memories first, then by label; the label of each is taken from its newest memory. */
fun filterPlaces(memories: List<Memory>): List<PlaceOption> =
    memories.sortedWith(compareByDescending<Memory> { it.createdAtMillis }.thenBy { it.id })
        .mapNotNull { memory -> placeGroupOf(memory)?.let { placeGroupKey(it) to it } }
        .groupBy({ it.first }, { it.second })
        .map { (key, labels) -> PlaceOption(key, labels.first(), labels.size) }
        .sortedWith(compareByDescending<PlaceOption> { it.count }.thenBy { it.label })

fun applyFilter(memories: List<Memory>, filter: MemoryFilter): List<Memory> = memories.filter { memory ->
    (filter.group == null || filter.group in memory.groups) &&
    (filter.year == null || yearOf(memory.createdAtMillis) == filter.year) &&
        (filter.place == null || placeGroupOf(memory)?.let(::placeGroupKey) == filter.place) &&
        when (filter.location) {
            LocationFilter.Any -> true
            LocationFilter.WithLocation -> memory.location != null
            LocationFilter.WithoutLocation -> memory.location == null
        }
}
