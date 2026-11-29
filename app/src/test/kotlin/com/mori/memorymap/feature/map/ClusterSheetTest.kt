package com.mori.memorymap.feature.map

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryDraft
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.MemorySaveResult
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** UI13 C: a cluster tap opens Cluster sheet 18:321 with exactly the cluster's memories. */
class ClusterSheetTest {
    private val here = MemoryLocation(10.85, 106.77, 5f)
    private fun memory(id: String, at: Long, place: String? = "Thủ Đức, Hồ Chí Minh") =
        Memory(id, at, "$id.jpg", title = id, location = here, placeName = place)

    private val memories = listOf(memory("a", 3), memory("b", 2), memory("c", 1, "Quận 1, Hồ Chí Minh"),
        memory("d", 0, null))

    @Test
    fun theSheetListsTheClusterInItsOrderOnceEach() {
        val sheet = clusterSheetOf(memories, listOf("a", "c", "a", "d"))!!
        assertEquals(listOf("a", "c", "d"), sheet.memories.map { it.id })
    }

    @Test
    fun theSheetMatchesTheClusterBuiltFromThePins() {
        val pins = memoryPinsOf(memories)
        val cluster = clusterPins(pins, 10.0).single() // all on one spot: one cluster
        val sheet = clusterSheetOf(memories, cluster.pins.map { it.memoryId })!!
        assertEquals(cluster.pins.size, sheet.memories.size) // none lost, none twice
        assertEquals(cluster.pins.map { it.memoryId }, sheet.memories.map { it.id })
    }

    @Test
    fun thePlaceIsTheOneNamedMostOftenOrNone() {
        assertEquals("Thủ Đức, Hồ Chí Minh", clusterSheetOf(memories, listOf("a", "b", "c"))!!.place)
        assertNull(clusterSheetOf(memories, listOf("d"))!!.place)
    }

    @Test
    fun goneMemoriesAreLeftOutAndNothingLeftOpensNothing() {
        assertEquals(listOf("b"), clusterSheetOf(memories, listOf("gone", "b"))!!.memories.map { it.id })
        assertNull(clusterSheetOf(memories, listOf("gone")))
        assertNull(clusterSheetOf(emptyList(), listOf("a")))
    }

    private class Repository(list: List<Memory>) : MemoryRepository {
        override val memories = MutableStateFlow<List<Memory>?>(list)
        override val saved = MutableSharedFlow<Memory>()
        override suspend fun save(draft: MemoryDraft): MemorySaveResult = MemorySaveResult.NotAvailable
        override fun photo(memory: Memory): File? = null
    }

    @Test
    fun theViewModelOpensFollowsTheStoreAndCloses() {
        val repository = Repository(memories)
        val viewModel = MemoryMapViewModel(repository, 2026, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        viewModel.openFilters()
        viewModel.openCluster(listOf("a", "b"))
        assertEquals(listOf("a", "b"), viewModel.state.value.clusterSheet!!.memories.map { it.id })
        assertNull(viewModel.state.value.filterSheet) // one sheet at a time
        repository.memories.value = memories.filter { it.id != "a" }
        assertEquals(listOf("b"), viewModel.state.value.clusterSheet!!.memories.map { it.id })
        viewModel.closeCluster()
        assertNull(viewModel.state.value.clusterSheet)
        viewModel.openCluster(listOf("gone"))
        assertNull(viewModel.state.value.clusterSheet)
    }
}
