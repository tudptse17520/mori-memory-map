package com.mori.memorymap.feature.more

import com.mori.memorymap.feature.memory.awake
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Yearly Recap 1–5 (Figma 27:84 / 27:118 / 27:141 / 27:165 / 27:192), from memories on this device only: the year's
 * numbers ([stats]), the place named most often, up to four photos for the cover (favourites first, then the newest)
 * and the year's first and last memory. No server, no shared or friends' photos.
 */
@Immutable
data class YearRecap(
    val stats: YearStats,
    val topPlace: String?,
    val topPlaceCount: Int,
    val highlights: List<Memory>,
    val first: Memory?,
    val last: Memory?,
)

/** The recap of [year] in [zone]. Pure. */
fun yearRecap(memories: List<Memory>, year: Int, zone: ZoneId): YearRecap {
    val inYear = memories.filter { Instant.ofEpochMilli(it.createdAtMillis).atZone(zone).year == year }
        .sortedBy { it.createdAtMillis }
    val place = inYear.mapNotNull { it.placeName }.groupingBy { it }.eachCount()
        .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).firstOrNull()
    val highlights = (inYear.filter { it.favorite }.sortedByDescending { it.createdAtMillis } +
        inYear.filterNot { it.favorite }.sortedByDescending { it.createdAtMillis }).take(4)
    return YearRecap(yearStats(memories, year, zone), place?.key, place?.value ?: 0, highlights, inYear.firstOrNull(),
        inYear.lastOrNull())
}

/** The pages of the recap story; the photo pages only when there is something to show. Pure. */
enum class RecapPage { Cover, Months, Places, Favorites, Closing }

fun recapPages(recap: YearRecap): List<RecapPage> = buildList {
    add(RecapPage.Cover)
    if (recap.stats.memories > 0) {
        add(RecapPage.Months)
        if (recap.topPlace != null || recap.stats.places > 0) add(RecapPage.Places)
        if (recap.highlights.isNotEmpty()) add(RecapPage.Favorites)
    }
    add(RecapPage.Closing)
}

/** The recap of one year, kept up to date with the memories on this device. */
class YearRecapViewModel(
    val repository: MemoryRepository,
    val year: Int,
    zone: ZoneId = ZoneId.systemDefault(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    val recap: StateFlow<YearRecap> = repository.memories.map { yearRecap(it.orEmpty().awake(), year, zone) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, yearRecap(repository.memories.value.orEmpty().awake(), year, zone))
}
