package com.mori.memorymap.feature.memory

import com.mori.memorymap.feature.cloud.toCloud
import com.mori.memorymap.feature.cloud.toFields
import com.mori.memorymap.feature.cloud.toLocal
import com.mori.memorymap.feature.map.FilterSheetModel
import com.mori.memorymap.feature.map.LocationFilter
import com.mori.memorymap.feature.map.MemoryFilter
import com.mori.memorymap.feature.map.MemoryMapViewModel
import com.mori.memorymap.feature.map.SharedMemoryFilter
import com.mori.memorymap.feature.map.applyFilter
import com.mori.memorymap.feature.map.placeGroupKey
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MemoryGroupTest {
    @get:Rule val folder = TemporaryFolder()
    private val point = MemoryLocation(10.77, 106.7, 5f)
    private fun at(year: Int) = LocalDate.of(year, 6, 1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val memories = listOf(
        Memory("meal", at(2026), "meal.jpg", location = point, placeName = "Thủ Đức, Hồ Chí Minh",
            groups = setOf(MemoryGroup.Food, MemoryGroup.Friends)),
        Memory("trip", at(2025), "trip.jpg", location = point, placeName = "Hoàn Kiếm, Hà Nội",
            groups = setOf(MemoryGroup.Trips, MemoryGroup.Friends)),
        Memory("old", at(2026), "old.jpg", title = "Bạn bè, chuyến đi, đồ ăn"),
    )

    @Test fun legacyMemoriesStayUngroupedAndLabelsNeverInferMembership() {
        val legacy = MemoryIndexCodec.encode(listOf(memories.last()))
        assertFalse(legacy.contains("\"groups\""))
        val restored = MemoryIndexCodec.decode(legacy)
        assertTrue(restored.single().groups.isEmpty())
        assertEquals(restored, applyFilter(restored, MemoryFilter()))
        for (group in MemoryGroup.entries) assertTrue(applyFilter(restored, MemoryFilter(group = group)).isEmpty())
    }

    @Test fun severalGroupsRoundTripWithoutChangingOtherFields() {
        val memory = memories.first().copy(extraPhotos = listOf("second.jpg"), updatedAtMillis = 99)
        assertEquals(listOf(memory), MemoryIndexCodec.decode(MemoryIndexCodec.encode(listOf(memory))))
        assertEquals(MemoryIndexCodec.encode(listOf(memory)),
            MemoryIndexCodec.encode(listOf(memory.copy(groups = memory.groups.reversed().toSet()))))
    }

    @Test fun groupsMatchExactlyAndCombineWithOtherConditions() {
        fun ids(filter: MemoryFilter) = applyFilter(memories, filter).map { it.id }
        assertEquals(listOf("meal", "trip"), ids(MemoryFilter(group = MemoryGroup.Friends)))
        assertEquals(listOf("meal"), ids(MemoryFilter(group = MemoryGroup.Food)))
        assertEquals(listOf("trip"), ids(MemoryFilter(group = MemoryGroup.Trips)))
        assertTrue(ids(MemoryFilter(group = MemoryGroup.Events)).isEmpty())
        val filter = MemoryFilter(year = 2026, place = placeGroupKey("Hồ Chí Minh"),
            location = LocationFilter.WithLocation, group = MemoryGroup.Friends)
        assertEquals(listOf("meal"), ids(filter))
        assertTrue(ids(filter.copy(year = 2025)).isEmpty())
        assertTrue(ids(filter.copy(location = LocationFilter.WithoutLocation)).isEmpty())
    }

    private class Repository(list: List<Memory>) : MemoryRepository {
        override val memories = MutableStateFlow<List<Memory>?>(list)
        override val saved = MutableSharedFlow<Memory>()
        override suspend fun save(draft: MemoryDraft) = MemorySaveResult.NotAvailable
        override fun photo(memory: Memory): File? = null
    }

    @Test fun quickChipsApplyIndependentlyAndAllClearsTheSharedFilter() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val shared = SharedMemoryFilter()
            val vm = MemoryMapViewModel(Repository(memories), 2026, scope, shared = shared)
            vm.selectGroup(MemoryGroup.Friends)
            assertEquals(listOf("meal", "trip"), vm.state.value.canvas.pins.map { it.memoryId })
            assertNull(vm.state.value.filterSheet)
            vm.selectYear()
            assertEquals(listOf("meal"), vm.state.value.canvas.pins.map { it.memoryId })
            vm.selectGroup(MemoryGroup.Trips)
            assertTrue(vm.state.value.canvas.pins.isEmpty())
            assertEquals(MemoryGroup.Trips, shared.applied.value.group)
            vm.selectYear()
            assertEquals(listOf("trip"), vm.state.value.canvas.pins.map { it.memoryId })
            vm.selectGroup(MemoryGroup.Events)
            assertTrue(vm.state.value.canvas.pins.isEmpty())
            vm.clearFilters()
            assertTrue(shared.applied.value.isDefault)
            assertEquals(2, vm.state.value.canvas.pins.size)
        } finally { scope.cancel() }
    }

    @Test fun groupEditsRefreshPinsAndFilterSheetCancelKeepsTheAppliedGroup() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repo = Repository(memories)
            val shared = SharedMemoryFilter()
            val vm = MemoryMapViewModel(repo, 2026, scope, shared = shared)
            vm.selectGroup(MemoryGroup.Food)
            repo.memories.value = memories.map { it.copy(groups = emptySet()) }
            assertTrue(vm.state.value.canvas.pins.isEmpty())
            repo.memories.value = memories
            assertEquals(listOf("meal"), vm.state.value.canvas.pins.map { it.memoryId })
            vm.openFilters(); vm.filterGroup(MemoryGroup.Trips); vm.closeFilters()
            assertEquals(MemoryGroup.Food, vm.state.value.filter.group)
            vm.openFilters(); vm.filterGroup(MemoryGroup.Trips); vm.applyFilters()
            assertEquals(MemoryGroup.Trips, shared.applied.value.group)
            val timelineSheet = FilterSheetModel(shared) { memories }
            timelineSheet.open(); timelineSheet.group(MemoryGroup.Friends)
            assertEquals(2, timelineSheet.sheet.value!!.matches)
            timelineSheet.close()
            assertEquals(MemoryGroup.Trips, shared.applied.value.group)
            timelineSheet.open(); timelineSheet.group(MemoryGroup.Friends); timelineSheet.apply()
            assertEquals(MemoryGroup.Friends, vm.state.value.filter.group)
        } finally { scope.cancel() }
    }

    @Test fun assignedAndRemovedGroupsSurviveRestartWithoutChangingPhotosOrCloudVersion() = runBlocking {
        val root = folder.newFolder("memories")
        val captures = CaptureStore(folder.newFolder("captures"))
        val first = LocalMemoryRepository(root, captures, io = Dispatchers.Unconfined).also { it.load() }
        val capture = captures.newFile().also { it.writeText("synthetic photo") }
        val saved = (first.save(MemoryDraft(capture.name, at(2026))) as MemorySaveResult.Saved).memory
        val groups = setOf(MemoryGroup.Food, MemoryGroup.Trips)
        assertTrue(first.setGroups(saved.id, groups))
        val restarted = LocalMemoryRepository(root, captures, io = Dispatchers.Unconfined).also { it.load() }
        assertEquals(saved.copy(groups = groups), restarted.memories.value!!.single())
        assertEquals(saved.toCloud(), restarted.memories.value!!.single().toCloud())
        assertEquals("synthetic photo", restarted.photo(saved)!!.readText())
        assertTrue(restarted.setGroups(saved.id, emptySet()))
        val third = LocalMemoryRepository(root, captures, io = Dispatchers.Unconfined).also { it.load() }
        assertEquals(listOf(saved), third.memories.value)
        assertFalse(third.setGroups("missing", groups))
    }

    @Test fun failedGroupWriteKeepsTheOldIndexAndObservableState() = runBlocking {
        val root = folder.newFolder("memories")
        val captures = CaptureStore(folder.newFolder("captures"))
        var fail = false
        val repo = LocalMemoryRepository(root, captures, io = Dispatchers.Unconfined, replace = { part, target ->
            if (fail) throw IOException("test write failure")
            java.nio.file.Files.move(part.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }).also { it.load() }
        val capture = captures.newFile().also { it.writeText("synthetic photo") }
        val saved = (repo.save(MemoryDraft(capture.name, 1)) as MemorySaveResult.Saved).memory
        val before = File(root, "index.json").readText()
        fail = true
        assertFalse(repo.setGroups(saved.id, setOf(MemoryGroup.Friends)))
        assertEquals(before, File(root, "index.json").readText())
        assertEquals(listOf(saved), repo.memories.value)
        assertFalse(File(root, "index.json.part").exists())
    }

    @Test fun remoteMetadataPreservesTheLatestLocalGroupsEvenIfSyncPlannedBeforeTheEdit() = runBlocking {
        val root = folder.newFolder("memories")
        val captures = CaptureStore(folder.newFolder("captures"))
        val repo = LocalMemoryRepository(root, captures, io = Dispatchers.Unconfined).also { it.load() }
        val capture = captures.newFile().also { it.writeText("synthetic photo") }
        val saved = (repo.save(MemoryDraft(capture.name, 1)) as MemorySaveResult.Saved).memory
        val incoming = saved.copy(title = "remote update", updatedAtMillis = 20)
        assertTrue(repo.setGroups(saved.id, setOf(MemoryGroup.Events)))
        assertTrue(repo.applyRemote(listOf(incoming)))
        assertEquals(incoming.copy(groups = setOf(MemoryGroup.Events)), repo.memories.value!!.single())
        assertEquals(setOf(MemoryGroup.Events), incoming.toCloud().toLocal(repo.memories.value!!.single()).groups)
        assertFalse(incoming.toCloud().toFields().containsKey("groups"))
    }

    @Test fun malformedGroupsNeverTurnADamagedIndexIntoAnEmptyStore() = runBlocking {
        val root = folder.newFolder("memories")
        val captures = CaptureStore(folder.newFolder("captures"))
        val photos = File(root, "photos").also { it.mkdir() }
        val photo = File(photos, "old.jpg").also { it.writeText("keep") }
        val valid = MemoryIndexCodec.encode(listOf(memories.last().copy(groups = setOf(MemoryGroup.Food))))
        File(root, "index.json").writeText(valid.replace("\"Food\"", "\"unknown\""))
        val repo = LocalMemoryRepository(root, captures, io = Dispatchers.Unconfined).also { it.load() }
        assertNull(repo.memories.value)
        assertEquals("keep", photo.readText())
    }
}
