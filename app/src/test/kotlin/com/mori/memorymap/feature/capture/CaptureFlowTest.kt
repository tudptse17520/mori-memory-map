package com.mori.memorymap.feature.capture

import androidx.compose.runtime.snapshots.Snapshot
import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.memory.CaptureStore
import com.mori.memorymap.feature.memory.LocalMemoryRepository
import com.mori.memorymap.feature.memory.MemoryComposerViewModel
import com.mori.memorymap.feature.memory.MemoryLocation
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Capture → pending file → preview/create → saved memory, without a camera (the camera writes through [store]). */
class CaptureFlowTest {
    private val dir: File = Files.createTempDirectory("mori-capture").toFile()
    private val captures = CaptureStore(File(dir, "capture"))
    private val repository = LocalMemoryRepository(File(dir, "memories"), captures, io = Dispatchers.Unconfined)
    private fun scope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private suspend fun until(condition: () -> Boolean) = withTimeout(2_000) { while (!condition()) delay(5) }

    private class MapDrafts(val values: MutableMap<String, String> = mutableMapOf()) : DraftStore {
        override fun get(field: String) = values[field]
        override fun set(field: String, value: String) { values[field] = value }
    }

    @Test
    fun cameraToolsKeepFreeModesAndRespectMembershipAndCaptureLock() {
        val camera = CaptureViewModel(repository, captures, scope(), io = Dispatchers.Unconfined)
        camera.setTools(CameraLook.Warm, 2f, BoothMode.Strip, true, false)
        assertEquals(1f, camera.state.value.strength, 0f)
        assertEquals(3, camera.state.value.booth.count)
        camera.setTools(CameraLook.Film, .6f, BoothMode.Grid, true, false)
        assertEquals(CameraLook.Film, camera.state.value.look)
        assertEquals(BoothMode.Grid, camera.state.value.booth)
        camera.setTools(CameraLook.Film, .6f, BoothMode.Grid, true, true)
        assertEquals(4, camera.state.value.booth.count)
        assertTrue(camera.startCapture())
        camera.setTools(CameraLook.Original, 0f, BoothMode.Single, false, true)
        assertEquals(CameraLook.Film, camera.state.value.look)
        for (look in CameraLook.entries) {
            assertTrue(CameraLook.Original.matrix(1f).contentEquals(look.matrix(0f)))
        }
    }

    @Test
    fun cancellingAnUnfinishedBoothDiscardsItsFileAndUnlocksTheShutter() = runBlocking {
        val camera = CaptureViewModel(repository, captures, scope(), io = Dispatchers.Unconfined)
        camera.startCapture()
        var pending: File? = null
        try {
            camera.storePending { file ->
                pending = file
                file.writeText("unfinished")
                throw kotlinx.coroutines.CancellationException()
            }
        } catch (_: kotlinx.coroutines.CancellationException) { }
        assertFalse(checkNotNull(pending).exists())
        assertFalse(camera.state.value.capturing)
        assertNull(camera.state.value.captured)
    }

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun oneCaptureAtATimeAndTheFileIsHandedOverOnce() = runBlocking {
        repository.load()
        val camera = CaptureViewModel(repository, captures, scope(), io = Dispatchers.Unconfined)
        assertTrue(camera.startCapture())
        assertFalse("a second shutter press while processing is ignored", camera.startCapture())
        camera.store { it.writeText("jpeg") }
        until { camera.state.value.captured != null }
        val name = camera.state.value.captured!!
        assertNotNull(captures.existing(name))
        assertFalse(camera.state.value.capturing)
        camera.capturedHandled(name)
        assertNull(camera.state.value.captured)
    }

    @Test
    fun aFailedWriteLeavesNoFileAndSaysSo() = runBlocking {
        repository.load()
        val camera = CaptureViewModel(repository, captures, scope(), io = Dispatchers.Unconfined)
        camera.startCapture()
        camera.store { file -> file.writeText("partial"); throw IOException("disk full") }
        until { camera.state.value.notice == CaptureNotice.CaptureFailed }
        assertEquals(emptyList<String>(), File(dir, "capture").list()!!.toList())
        assertTrue("the shutter is usable again", camera.startCapture())
    }

    @Test
    fun savingFromCreateMemoryKeepsTheDetailsAndOnlyAfterTheWrite() = runBlocking {
        repository.load()
        val capture = captures.newFile().also { it.writeText("jpeg") }.name
        val drafts = MapDrafts()
        // Unconfined: the draft mirror (snapshotFlow) starts inside the constructor, so it observes the edit below. On
        // Default it could register after the edit's apply notification and miss it (UI05 A3 flaky timeout).
        val composer = MemoryComposerViewModel(capture, captures, repository, drafts,
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        composer.title.edit { append("Buổi tối") }
        // Mirrored for process death (not a secret). The app's global snapshot manager delivers edits made outside
        // composition; a JVM test has none, so it sends the apply notification itself.
        Snapshot.sendApplyNotifications()
        until { drafts.values["title"] == "Buổi tối" }
        composer.locationResult(MemoryLocation(10.85, 106.77, 5f), null)
        composer.save(withDetails = true)
        until { composer.state.value.saved != null }
        val saved = composer.state.value.saved!!
        assertEquals("Buổi tối", saved.title)
        assertEquals(MemoryLocation(10.85, 106.77, 5f), saved.location)
        assertEquals(listOf(saved), repository.memories.value)
        assertNull("the pending capture became the memory photo", captures.existing(capture))
    }

    @Test
    fun saveFromPreviewIgnoresDetailsAndRetakeDiscardsTheCapture() = runBlocking {
        repository.load()
        val first = captures.newFile().also { it.writeText("jpeg") }.name
        val preview = MemoryComposerViewModel(first, captures, repository, MapDrafts(), scope())
        preview.locationResult(MemoryLocation(1.0, 2.0, null), null)
        preview.save(withDetails = false)
        until { preview.state.value.saved != null }
        assertEquals("the quick save keeps the photo's map location", MemoryLocation(1.0, 2.0, null),
            preview.state.value.saved!!.location)
        val second = captures.newFile().also { it.writeText("jpeg") }.name
        MemoryComposerViewModel(second, captures, repository, MapDrafts(), scope()).discard()
        assertNull(captures.existing(second))
        assertEquals(1, repository.memories.value!!.size)
    }

    @Test
    fun aCaptureThatIsGoneSendsTheUserBackInsteadOfAnEmptyPreview() {
        val gone = MemoryComposerViewModel("capture-gone.jpg", captures, repository, MapDrafts(), scope())
        assertNull(gone.state.value.capturedAtMillis)
    }
}
