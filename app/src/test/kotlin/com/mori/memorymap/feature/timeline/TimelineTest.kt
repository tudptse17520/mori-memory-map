package com.mori.memorymap.feature.timeline

import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryDraft
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.MemorySaveResult
import com.mori.memorymap.feature.memory.formatTimelineDay
import com.mori.memorymap.navigation.AppNavigator
import com.mori.memorymap.navigation.AppRoute
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun at(year: Int, month: Int, day: Int, hour: Int = 12) =
        LocalDateTime.of(year, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()
    private fun memory(id: String, millis: Long) = Memory(id, millis, "$id.jpg")
    private fun ids(month: TimelineMonth) = month.memories.map { it.id }

    @Test
    fun noReadableStoreIsUnavailableAndNoMemoryIsTheEmptyState() {
        assertEquals(TimelineContent.Unavailable, timelineOf(null, null, zone))
        assertEquals(TimelineContent.Empty, timelineOf(emptyList(), 2026, zone))
    }

    @Test
    fun theNewestYearIsShownWithItsMonthsAndMemoriesNewestFirst() {
        val list = listOf(memory("sep", at(2026, 9, 22)), memory("oct-early", at(2026, 10, 1)),
            memory("old", at(2024, 3, 2)), memory("oct-late", at(2026, 10, 4)))
        val ready = timelineOf(list, null, zone) as TimelineContent.Ready
        assertEquals(listOf(2026, 2024), ready.years)
        assertEquals(2026, ready.selectedYear)
        assertEquals(listOf(10, 9), ready.months.map { it.month })
        assertEquals(listOf("oct-late", "oct-early"), ids(ready.months[0]))
        assertEquals(listOf("sep"), ids(ready.months[1]))
    }

    @Test
    fun aSelectedYearIsKeptOnlyWhileItHasMemories() {
        val list = listOf(memory("a", at(2026, 1, 5)), memory("b", at(2024, 12, 31)))
        assertEquals(2024, (timelineOf(list, 2024, zone) as TimelineContent.Ready).selectedYear)
        assertEquals(2026, (timelineOf(list, 2019, zone) as TimelineContent.Ready).selectedYear)
    }

    @Test
    fun monthsFollowTheDeviceZoneAndEqualTimesKeepAStableOrder() {
        val newYearEve = Instant.parse("2025-12-31T23:30:00Z").toEpochMilli()
        val memories = listOf(memory("z", newYearEve), memory("y", newYearEve))
        val utc = timelineOf(memories, null, ZoneId.of("UTC")) as TimelineContent.Ready
        val local = timelineOf(memories, null, zone) as TimelineContent.Ready

        assertEquals(listOf(2025), utc.years)
        assertEquals(12, utc.months.single().month)
        assertEquals(listOf(2026), local.years)
        assertEquals(1, local.months.single().month)
        assertEquals(listOf("y", "z"), ids(utc.months.single()))
        assertEquals(listOf("y", "z"), ids(local.months.single()))
        assertEquals("01 Thg 1", formatTimelineDay(newYearEve, zone, java.util.Locale.forLanguageTag("vi")))
    }

    private class FakeRepository(list: List<Memory>?) : MemoryRepository {
        override val memories = MutableStateFlow(list)
        override val saved = MutableSharedFlow<Memory>()
        override suspend fun save(draft: MemoryDraft): MemorySaveResult = MemorySaveResult.NotAvailable
        override fun photo(memory: Memory): File? = null
    }

    private class MapDrafts : DraftStore {
        val values = mutableMapOf<String, String>()
        override fun get(field: String) = values[field]
        override fun set(field: String, value: String) {
            values[field] = value
        }
    }

    @Test
    fun theViewModelFollowsTheStoreAndKeepsTheChosenYearForRestoration() = runBlocking {
        val repository = FakeRepository(emptyList())
        val drafts = MapDrafts()
        val viewModel = TimelineViewModel(repository, drafts, zone, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        assertEquals(TimelineContent.Empty, viewModel.state.value)
        repository.memories.value = listOf(memory("new", at(2026, 10, 4)), memory("old", at(2025, 5, 1)))
        withTimeout(2_000) { while (viewModel.state.value !is TimelineContent.Ready) delay(5) }
        viewModel.selectYear(2025)
        withTimeout(2_000) { while ((viewModel.state.value as TimelineContent.Ready).selectedYear != 2025) delay(5) }
        assertEquals("2025", drafts.values["year"])
        // A new ViewModel (process death) restores the chosen year from the saved drafts.
        val restored = TimelineViewModel(repository, drafts, zone, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        assertEquals(2025, (restored.state.value as TimelineContent.Ready).selectedYear)
    }

    @Test
    fun timelineIsATabAboveTheMapAndItsCardsOpenTheDetail() {
        val map = AppNavigator.navigate(AppNavigator.start(), AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
        val timeline = AppNavigator.navigate(map, AppRoute.MemoryMap, AppRoute.Timeline)
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Timeline), timeline.stack.map { it.route })
        assertNull(timeline.unavailable)
        // "Bản đồ" tab and Back both return to the Memory Map entry that was there (no duplicate).
        assertEquals(map.top, AppNavigator.navigate(timeline, AppRoute.Timeline, AppRoute.MemoryMap).top)
        assertEquals(map.top, AppNavigator.back(timeline, AppRoute.Timeline).top)
        // Card → D.3 Memory Detail for that memory (UI07); without an id the request is refused.
        assertEquals(timeline, AppNavigator.navigate(timeline, AppRoute.Timeline, AppRoute.MemoryDetail))
        val card = AppNavigator.navigate(timeline, AppRoute.Timeline, AppRoute.MemoryDetail, argument = "m-1")
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Timeline, AppRoute.MemoryDetail), card.stack.map { it.route })
        assertEquals("m-1", card.top.argument)
        assertEquals(timeline.stack, AppNavigator.back(card, AppRoute.MemoryDetail).stack)
        assertEquals(listOf(AppRoute.Onboarding),
            AppNavigator.decode(AppNavigator.encode(timeline)).stack.map { it.route })
    }
}
