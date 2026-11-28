package com.mori.memorymap.feature.map

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryDraft
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.MemorySaveResult
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI12 F: Filters 42:1418 (Năm, Địa điểm; location logic) over the memories on this device. */
class MemoryFilterTest {
    private fun at(year: Int, month: Int = 6) =
        LocalDate.of(year, month, 15).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val here = MemoryLocation(10.77, 106.70, 5f)
    private val memories = listOf(
        Memory("q1", at(2026, 9), "q1.jpg", location = here, placeName = "Quận 1, Hồ Chí Minh"),
        Memory("td", at(2026, 3), "td.jpg", location = here, placeName = "Thủ Đức, Ho Chi Minh"),
        Memory("hn", at(2025), "hn.jpg", location = here, placeName = "Hoàn Kiếm, Hà Nội"),
        Memory("old", at(2025, 2), "old.jpg", location = here),
        Memory("none", at(2026, 1), "none.jpg"),
        // A place name without a location is meaningless and never groups.
        Memory("stray", at(2024), "stray.jpg", placeName = "Đà Lạt"),
    )

    private fun ids(list: List<Memory>) = list.map { it.id }.toSet()

    @Test
    fun theDefaultFilterKeepsEverything() {
        assertTrue(MemoryFilter().isDefault)
        assertEquals(ids(memories), ids(applyFilter(memories, MemoryFilter())))
    }

    @Test
    fun yearsAreTheYearsWithMemoriesNewestFirst() {
        assertEquals(listOf(2026, 2025, 2024), filterYears(memories))
        assertEquals(emptyList<Int>(), filterYears(emptyList()))
    }

    @Test
    fun placesGroupByCityWithoutDiacriticsLikeSearch() {
        val places = filterPlaces(memories)
        assertEquals(listOf("Hồ Chí Minh", "Hà Nội"), places.map { it.label }) // 2 before 1; newest spelling wins
        assertEquals(placeGroupKey("Ho Chi Minh"), places.first().key)
        assertEquals(2, places.first().count)
        val hcm = applyFilter(memories, MemoryFilter(place = placeGroupKey("ho chi minh")))
        assertEquals(setOf("q1", "td"), ids(hcm))
    }

    @Test
    fun conditionsCombine() {
        val filter = MemoryFilter(year = 2026, place = placeGroupKey("Hồ Chí Minh"))
        assertEquals(setOf("q1", "td"), ids(applyFilter(memories, filter)))
        assertEquals(emptySet<String>(), ids(applyFilter(memories, filter.copy(year = 2025))))
        assertEquals(setOf("none"), ids(applyFilter(memories, MemoryFilter(2026, location = LocationFilter.WithoutLocation))))
        assertEquals(setOf("q1", "td", "hn", "old"), ids(applyFilter(memories, MemoryFilter(location = LocationFilter.WithLocation))))
    }

    @Test
    fun noMemoryGivesNothingAndNoOptions() {
        assertEquals(emptyList<Memory>(), applyFilter(emptyList(), MemoryFilter(year = 2026)))
        assertEquals(emptyList<PlaceOption>(), filterPlaces(emptyList()))
    }

    private class Repository(list: List<Memory>) : MemoryRepository {
        override val memories = MutableStateFlow<List<Memory>?>(list)
        override val saved = MutableSharedFlow<Memory>()
        override suspend fun save(draft: MemoryDraft): MemorySaveResult = MemorySaveResult.NotAvailable
        override fun photo(memory: Memory): File? = null
    }

    @Test
    fun theSheetAppliesOnlyOnApplyAndCloseKeepsTheAppliedFilter() {
        val viewModel = MemoryMapViewModel(Repository(memories), 2026,
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        assertEquals(4, viewModel.state.value.canvas.pins.size)
        viewModel.openFilters()
        val sheet = viewModel.state.value.filterSheet!!
        assertEquals(listOf(2026, 2025, 2024), sheet.years)
        viewModel.filterYear(2026)
        viewModel.filterPlace(sheet.places.first())
        assertEquals(2, viewModel.state.value.filterSheet!!.matches)
        assertEquals(4, viewModel.state.value.canvas.pins.size) // not applied yet
        viewModel.applyFilters()
        assertNull(viewModel.state.value.filterSheet)
        assertEquals(setOf("q1", "td"), viewModel.state.value.canvas.pins.map { it.memoryId }.toSet())
        assertEquals("Hồ Chí Minh", viewModel.state.value.filter.placeLabel)

        viewModel.openFilters()
        viewModel.filterYear(2024)
        assertEquals(0, viewModel.state.value.filterSheet!!.matches)
        viewModel.applyFilters() // nothing would match: refused, the sheet stays open
        assertEquals(2024, viewModel.state.value.filterSheet!!.draft.year)
        viewModel.closeFilters()
        assertEquals(2026, viewModel.state.value.filter.year) // the applied one is untouched

        viewModel.openFilters()
        viewModel.filterPlace(viewModel.state.value.filterSheet!!.places.first()) // choosing it again clears it
        assertNull(viewModel.state.value.filterSheet!!.draft.place)
        viewModel.resetFilters()
        viewModel.applyFilters()
        assertTrue(viewModel.state.value.filter.isDefault)
        assertEquals(4, viewModel.state.value.canvas.pins.size)
    }
}
