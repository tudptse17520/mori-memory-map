package com.mori.memorymap.feature.detail

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryDraft
import com.mori.memorymap.feature.memory.MemoryGroup
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.MemorySaveResult
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

class MemoryGroupEditTest {
    private class Repository : MemoryRepository {
        override val memories = MutableStateFlow<List<Memory>?>(listOf(Memory("m", 1, "m.jpg")))
        override val saved = MutableSharedFlow<Memory>()
        override suspend fun save(draft: MemoryDraft) = MemorySaveResult.NotAvailable
        override fun photo(memory: Memory): File? = null
        var result = CompletableDeferred<Boolean>()
        var calls = 0
        override suspend fun setGroups(id: String, groups: Set<MemoryGroup>): Boolean {
            calls++
            val success = result.await()
            if (success) memories.value = memories.value!!.map { if (it.id == id) it.copy(groups = groups) else it }
            return success
        }
    }

    @Test fun groupSelectionWaitsForAcknowledgementAndCannotRaceDeletionOrASecondWrite() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repo = Repository()
            val vm = MemoryDetailViewModel("m", repo, scope)
            vm.toggleGroup(MemoryGroup.Food)
            assertEquals(GroupEditStep.Saving, vm.groupEdit.value)
            assertTrue((vm.state.value as MemoryDetailState.Ready).memory.groups.isEmpty())
            vm.toggleGroup(MemoryGroup.Trips); vm.askDelete()
            assertEquals(1, repo.calls)
            assertEquals(DeleteStep.Closed, vm.deletion.value)
            repo.result.complete(true)
            assertEquals(GroupEditStep.Idle, vm.groupEdit.value)
            assertEquals(setOf(MemoryGroup.Food), (vm.state.value as MemoryDetailState.Ready).memory.groups)
            vm.toggleGroup(MemoryGroup.Food)
            assertTrue((vm.state.value as MemoryDetailState.Ready).memory.groups.isEmpty())
            vm.askDelete(); vm.toggleGroup(MemoryGroup.Friends)
            assertEquals(2, repo.calls)
        } finally { scope.cancel() }
    }

    @Test fun failedAssignmentKeepsOldGroupsAndCanBeRetried() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repo = Repository()
            val vm = MemoryDetailViewModel("m", repo, scope)
            vm.toggleGroup(MemoryGroup.Friends)
            repo.result.complete(false)
            assertEquals(GroupEditStep.Failed, vm.groupEdit.value)
            assertTrue((vm.state.value as MemoryDetailState.Ready).memory.groups.isEmpty())
            repo.result = CompletableDeferred(true)
            vm.toggleGroup(MemoryGroup.Friends)
            assertEquals(GroupEditStep.Idle, vm.groupEdit.value)
            assertEquals(setOf(MemoryGroup.Friends), (vm.state.value as MemoryDetailState.Ready).memory.groups)
            repo.memories.value = emptyList()
            vm.toggleGroup(MemoryGroup.Food)
            assertEquals(2, repo.calls)
        } finally { scope.cancel() }
    }
}
