package com.mori.memorymap.feature.map

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryDraft
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.MemorySaveResult
import com.mori.memorymap.feature.memory.UnconfiguredMemoryRepository
import java.io.File
import java.time.LocalDate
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
import org.junit.Test

class MemoryMapViewModelTest {
    private fun scope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private suspend fun until(condition: () -> Boolean) = withTimeout(2_000) { while (!condition()) delay(5) }

    private class FakeRepository(list: List<Memory>?) : MemoryRepository {
        override val memories = MutableStateFlow(list)
        override val saved = MutableSharedFlow<Memory>(extraBufferCapacity = 4)
        override suspend fun save(draft: MemoryDraft): MemorySaveResult = MemorySaveResult.NotAvailable
        override fun photo(memory: Memory): File? = null
    }

    private fun at(year: Int, month: Int = 6) =
        LocalDate.of(year, month, 15).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun withoutAMemorySourceTheMapShowsTheEmptyStateNotASampleCount() {
        val state = MemoryMapViewModel(UnconfiguredMemoryRepository, 2026, scope()).state.value
        assertEquals(2026, state.year)
        assertEquals(YearSummary.Empty, state.summary)
    }

    @Test
    fun theSummaryCountsTheStoredMemoriesOfTheYearAndFollowsNewOnes() = runBlocking {
        val repository = FakeRepository(listOf(Memory("a", at(2026), "a.jpg"), Memory("b", at(2025), "b.jpg")))
        val viewModel = MemoryMapViewModel(repository, 2026, scope())
        assertEquals(YearSummary.Count(2026, 1), viewModel.state.value.summary)
        repository.memories.value = listOf(Memory("c", at(2026, 9), "c.jpg")) + repository.memories.value!!
        until { viewModel.state.value.summary == YearSummary.Count(2026, 2) }
        repository.memories.value = listOf(Memory("b", at(2025), "b.jpg"))
        until { viewModel.state.value.summary == YearSummary.Empty }
    }

    @Test
    fun theSummaryLeavesOutSealedCapsulesLikeThePinsDo() {
        val sealed = Memory("s", at(2026), "s.jpg", capsule = com.mori.memorymap.feature.memory.Capsule(1, Long.MAX_VALUE))
        val repository = FakeRepository(listOf(Memory("a", at(2026), "a.jpg"), sealed))
        assertEquals(YearSummary.Count(2026, 1), MemoryMapViewModel(repository, 2026, scope()).state.value.summary)
    }

    @Test
    fun aDurableSaveShowsTheSavedFeedbackOnceAndAStaleAcknowledgementKeepsTheNewerOne() = runBlocking {
        val repository = FakeRepository(emptyList())
        val viewModel = MemoryMapViewModel(repository, 2026, scope())
        until { repository.saved.subscriptionCount.value > 0 }
        repository.saved.emit(Memory("a", at(2026), "a.jpg"))
        until { viewModel.state.value.savedFeedback != 0 }
        val first = viewModel.state.value.savedFeedback
        repository.saved.emit(Memory("b", at(2026), "b.jpg"))
        until { viewModel.state.value.savedFeedback != first }
        viewModel.savedFeedbackShown(first)
        assertEquals(true, viewModel.state.value.savedFeedback != 0)
        viewModel.savedFeedbackShown(viewModel.state.value.savedFeedback)
        assertEquals(0, viewModel.state.value.savedFeedback)
    }

    @Test
    fun theSavedToastFollowsTheStoredAudienceOnceAShareIsAcknowledged() = runBlocking {
        // A capture sent to friends is saved private first and becomes Friends only after the share succeeds:
        // the toast must not keep saying "only you can see it" (owner 2026-12-05).
        val private = Memory("a", at(2026), "a.jpg")
        val repository = FakeRepository(listOf(private))
        val viewModel = MemoryMapViewModel(repository, 2026, scope())
        until { repository.saved.subscriptionCount.value > 0 }
        repository.saved.emit(private)
        until { viewModel.state.value.savedFeedback != 0 }
        assertEquals(com.mori.memorymap.feature.memory.Audience.Private, viewModel.state.value.savedAudience)
        repository.memories.value = listOf(private.copy(audience = com.mori.memorymap.feature.memory.Audience.Friends))
        until { viewModel.state.value.savedAudience == com.mori.memorymap.feature.memory.Audience.Friends }
        // Another memory changing does not touch the toast of this one.
        repository.memories.value = listOf(private.copy(audience = com.mori.memorymap.feature.memory.Audience.Friends),
            Memory("b", at(2026), "b.jpg", audience = com.mori.memorymap.feature.memory.Audience.CloseFriends))
        delay(50)
        assertEquals(com.mori.memorymap.feature.memory.Audience.Friends, viewModel.state.value.savedAudience)
    }

    @Test
    fun locateGivesANoticeEachTimeAndAStaleAcknowledgementKeepsTheNewerOne() {
        val viewModel = MemoryMapViewModel(UnconfiguredMemoryRepository, 2026, scope())
        assertEquals(0, viewModel.state.value.locateNotice)
        viewModel.locate()
        val first = viewModel.state.value.locateNotice
        viewModel.locate()
        val second = viewModel.state.value.locateNotice
        assertEquals(true, second != first && second != 0)
        viewModel.locateNoticeShown(first)
        assertEquals(second, viewModel.state.value.locateNotice)
        viewModel.locateNoticeShown(second)
        assertEquals(0, viewModel.state.value.locateNotice)
    }
}
