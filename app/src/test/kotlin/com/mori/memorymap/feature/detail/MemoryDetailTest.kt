package com.mori.memorymap.feature.detail

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryDraft
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.MemorySaveResult
import com.mori.memorymap.navigation.AppNavigator
import com.mori.memorymap.navigation.AppRoute
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryDetailTest {
    private val memory = Memory("m-1", 1_793_145_600_000, "m-1.jpg", title = "Biển",
        location = MemoryLocation(10.850734, 106.771912, 4.6f))

    @Test
    fun theStateComesFromTheLocalStoreOnly() {
        assertEquals(MemoryDetailState.Unavailable, detailStateOf(null, "m-1"))
        assertEquals(MemoryDetailState.NotFound, detailStateOf(emptyList(), "m-1"))
        assertEquals(MemoryDetailState.NotFound, detailStateOf(listOf(memory), "unknown"))
        assertEquals(MemoryDetailState.Ready(memory), detailStateOf(listOf(memory), "m-1"))
    }

    @Test
    fun coordinatesAreShownRoundedWithTheReportedAccuracy() {
        assertEquals("10.851, 106.772 (±4 m)", formatRoundedLocation(memory.location!!))
        assertEquals("-33.869, 151.209", formatRoundedLocation(MemoryLocation(-33.86882, 151.20929, null)))
    }

    private class FakeRepository(list: List<Memory>?) : MemoryRepository {
        override val memories = MutableStateFlow(list)
        override val saved = MutableSharedFlow<Memory>()
        override suspend fun save(draft: MemoryDraft): MemorySaveResult = MemorySaveResult.NotAvailable
        var file: File? = null
        override fun photo(memory: Memory): File? = file
    }

    @Test
    fun aMemoryDeletedWhileOpenTurnsIntoNotFound() = runBlocking {
        val repository = FakeRepository(listOf(memory))
        val viewModel = MemoryDetailViewModel("m-1", repository, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        assertEquals(MemoryDetailState.Ready(memory), viewModel.state.value)
        repository.memories.value = emptyList()
        withTimeout(2_000) { while (viewModel.state.value != MemoryDetailState.NotFound) delay(5) }
    }

    @Test
    fun thePhotoIsLookedUpAgainWhenTheScreenComesBack() = runBlocking {
        val repository = FakeRepository(listOf(memory))
        val viewModel = MemoryDetailViewModel("m-1", repository, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        assertEquals("missing at first", null, viewModel.photo.value)
        val restored = File("m-1.jpg")
        repository.file = restored
        assertEquals("nothing re-reads it by itself", null, viewModel.photo.value)
        viewModel.recheckPhoto() // ON_RESUME
        withTimeout(2_000) { while (viewModel.photo.value != restored) delay(5) }
        repository.file = null
        viewModel.recheckPhoto()
        withTimeout(2_000) { while (viewModel.photo.value != null) delay(5) }
    }

    @Test
    fun detailAndSearchAreGuestRoutesThatSurviveRestoration() {
        val map = AppNavigator.navigate(AppNavigator.start(), AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
        val search = AppNavigator.navigate(map, AppRoute.MemoryMap, AppRoute.Search)
        val detail = AppNavigator.navigate(search, AppRoute.Search, AppRoute.MemoryDetail, argument = "m-1")
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Search, AppRoute.MemoryDetail), detail.stack.map { it.route })
        assertTrue(AppRoute.MemoryDetail.requiresSession && AppRoute.Search.requiresSession)
        // Rotation / process death with the signed-in session: same stack, same memory id.
        val restored = AppNavigator.decode(AppNavigator.encode(detail), sessionActive = true)
        assertEquals(detail.stack.map { it.route to it.argument }, restored.stack.map { it.route to it.argument })
        // A detail entry without its id is invalid: start over rather than show an empty detail.
        assertEquals(listOf(AppRoute.Onboarding), AppNavigator.decode(listOf("MemoryMap", "MemoryDetail"), sessionActive = true).stack.map { it.route })
        // Back: Detail → Search → Map. Share and More are the share sheet and the options sheet (UI12 G / UI19), no route.
        assertEquals(search.stack, AppNavigator.back(detail, AppRoute.MemoryDetail).stack)
    }
}
