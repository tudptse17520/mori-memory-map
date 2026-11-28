package com.mori.memorymap.feature.map

import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.detail.canSharePlace
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryGroup
import com.mori.memorymap.feature.memory.MemoryDraft
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.MemorySaveResult
import com.mori.memorymap.feature.search.SearchOutcome
import com.mori.memorymap.feature.search.SearchViewModel
import com.mori.memorymap.feature.share.shareTextOf
import com.mori.memorymap.feature.timeline.TimelineContent
import com.mori.memorymap.feature.timeline.TimelineViewModel
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI17 E2/E3: one filter for Map, Timeline and Search; the location row; Share's place-name switch. */
class SharedFilterTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun at(y: Int, m: Int) = LocalDateTime.of(y, m, 1, 12, 0).atZone(zone).toInstant().toEpochMilli()
    private val hanoi = Memory("hn", at(2026, 3), "hn.jpg", title = "Hồ Gươm", location = MemoryLocation(21.0, 105.8, 5f),
        placeName = "Hoàn Kiếm, Hà Nội")
    private val noPlace = Memory("np", at(2025, 5), "np.jpg", title = "Ở nhà")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    private class Repo(list: List<Memory>) : MemoryRepository {
        override val memories: StateFlow<List<Memory>?> = MutableStateFlow(list)
        override val saved: SharedFlow<Memory> = MutableSharedFlow()
        override suspend fun save(draft: MemoryDraft) = MemorySaveResult.NotAvailable
        override fun photo(memory: Memory): File? = null
    }

    private class Drafts : DraftStore {
        val map = mutableMapOf<String, String>()
        override fun get(field: String) = map[field]
        override fun set(field: String, value: String) { map[field] = value }
    }

    @Test
    fun theLocationRowKeepsOnlyMemoriesWithOrWithoutALocation() {
        val all = listOf(hanoi, noPlace)
        assertEquals(listOf(hanoi), applyFilter(all, MemoryFilter(location = LocationFilter.WithLocation)))
        assertEquals(listOf(noPlace), applyFilter(all, MemoryFilter(location = LocationFilter.WithoutLocation)))
        assertEquals(listOf("2026", "Hà Nội", "Có vị trí"), filterParts(MemoryFilter(2026, "ha noi",
            LocationFilter.WithLocation, "Hà Nội"), "Có vị trí", "Không có vị trí"))
    }

    @Test
    fun oneFilterIsSharedByTimelineSearchAndTheSheetModel() {
        val shared = SharedMemoryFilter()
        val repo = Repo(listOf(hanoi, noPlace))
        val timeline = TimelineViewModel(repo, Drafts(), zone, scope, shared)
        val search = SearchViewModel(repo, zone, scope, compute = Dispatchers.Unconfined, shared = shared)
        val sheet = FilterSheetModel(shared) { repo.memories.value.orEmpty() }
        sheet.open()
        sheet.location(LocationFilter.WithoutLocation)
        assertEquals(1, sheet.sheet.value!!.matches)
        sheet.apply()
        assertNull(sheet.sheet.value)
        assertEquals(LocationFilter.WithoutLocation, timeline.filter.value.location)
        val ready = timeline.state.value as TimelineContent.Ready
        assertEquals(listOf("np"), ready.months.flatMap { it.memories }.map { it.id })
        search.use("ho guom")
        assertEquals(SearchOutcome.Results(emptyList()), search.ui.value.outcome) // filtered out, and the line says so
        // A filter that leaves nothing is not "no memories yet".
        shared.apply(MemoryFilter(year = 2026, location = LocationFilter.WithoutLocation))
        assertEquals(TimelineContent.NoMatch, timeline.state.value)
        timeline.clearFilter()
        assertTrue(shared.applied.value.isDefault)
        assertEquals(SearchOutcome.Results(listOf(hanoi)), search.ui.value.outcome)
        // Nothing would match: "Áp dụng" is refused, the applied filter stays.
        sheet.open(); sheet.year(2026); sheet.location(LocationFilter.WithoutLocation); sheet.apply()
        assertTrue(shared.applied.value.isDefault)
    }

    @Test
    fun aQuickGroupFilterUpdatesTimelineAndSearchAndClearingRestoresUngroupedMemories() {
        val shared = SharedMemoryFilter()
        val grouped = hanoi.copy(groups = setOf(MemoryGroup.Trips))
        val repo = Repo(listOf(grouped, noPlace))
        val map = MemoryMapViewModel(repo, 2026, scope, shared = shared)
        val timeline = TimelineViewModel(repo, Drafts(), zone, scope, shared)
        val search = SearchViewModel(repo, zone, scope, compute = Dispatchers.Unconfined, shared = shared)
        search.use("ho guom")
        map.selectGroup(MemoryGroup.Food)
        assertEquals(TimelineContent.NoMatch, timeline.state.value)
        assertEquals(SearchOutcome.Results(emptyList()), search.ui.value.outcome)
        map.selectGroup(MemoryGroup.Trips)
        assertEquals(listOf("hn"), (timeline.state.value as TimelineContent.Ready).months.flatMap { it.memories }.map { it.id })
        assertEquals(SearchOutcome.Results(listOf(grouped)), search.ui.value.outcome)
        map.clearFilters()
        assertEquals(listOf(2026, 2025), (timeline.state.value as TimelineContent.Ready).years)
        timeline.selectYear(2025)
        assertEquals(listOf("np"), (timeline.state.value as TimelineContent.Ready).months.flatMap { it.memories }.map { it.id })
    }

    @Test
    fun sharingSendsThePlaceNameOnlyWhenTurnedOn() {
        assertEquals("Hồ Gươm", shareTextOf(hanoi))
        assertEquals("Hồ Gươm · Hoàn Kiếm, Hà Nội", shareTextOf(hanoi, includePlace = true))
        assertTrue(canSharePlace(hanoi))
        assertFalse(canSharePlace(noPlace))
        assertEquals("Ở nhà", shareTextOf(noPlace, includePlace = true))
    }
}
