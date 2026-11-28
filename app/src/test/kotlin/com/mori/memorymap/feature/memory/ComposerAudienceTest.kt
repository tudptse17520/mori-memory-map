package com.mori.memorymap.feature.memory

import com.mori.memorymap.feature.auth.DraftStore
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** Owner 2026-11-18: the audience chosen on the capture preview is the one the memory is saved with. */
class ComposerAudienceTest {
    private val root = Files.createTempDirectory("mori-composer-audience").toFile()
    private val captures = CaptureStore(File(root, "captures"))
    private val memories = LocalMemoryRepository(File(root, "memories"), captures, io = Dispatchers.Unconfined)
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val drafts = object : DraftStore {
        private val values = mutableMapOf<String, String>()
        override fun get(field: String) = values[field]
        override fun set(field: String, value: String) { values[field] = value }
    }

    @After
    fun cleanup() {
        work.cancel()
        root.deleteRecursively()
    }

    @Test
    fun theAudienceChosenBeforeSavingIsTheOneSaved() = runBlocking {
        memories.load()
        val photo = captures.newFile().apply { writeText("synthetic photo") }
        val vm = MemoryComposerViewModel(photo.name, captures, memories, drafts, work)
        assertEquals(Audience.Private, vm.state.value.audience)
        vm.setAudience(Audience.Friends)
        assertEquals(Audience.Friends, vm.state.value.audience)
        vm.save(withDetails = false)
        assertEquals(Audience.Friends, vm.state.value.saved?.audience)
        assertEquals(Audience.Friends, memories.memories.value!!.single().audience)
    }

    @Test
    fun anOldGroupDraftReopensAsPrivate() = runBlocking {
        memories.load()
        val photo = captures.newFile().apply { writeText("synthetic photo") }
        MemoryComposerViewModel(photo.name, captures, memories, drafts, work).setAudience(Audience.CloseFriends)
        // A draft saved by an earlier version must not restore automatic sharing.
        assertEquals(Audience.Private, MemoryComposerViewModel(photo.name, captures, memories, drafts, work).state.value.audience)
    }
}
