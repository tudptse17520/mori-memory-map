package com.mori.memorymap.feature.capture

import com.mori.memorymap.feature.memory.CaptureStore
import com.mori.memorymap.feature.memory.LocalMemoryRepository
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryDraft
import com.mori.memorymap.feature.memory.MemoryIndexCodec
import com.mori.memorymap.feature.memory.MemorySaveResult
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

/** Owner request 2026-11-11: holding the shutter records a clip that is saved as a video memory. */
class VideoCaptureTest {
    private val dir: File = Files.createTempDirectory("mori-video").toFile()
    private val captures = CaptureStore(File(dir, "capture"))
    private val repository = LocalMemoryRepository(File(dir, "memories"), captures, io = Dispatchers.Unconfined)
    private fun scope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private suspend fun until(condition: () -> Boolean) = withTimeout(2_000) { while (!condition()) delay(5) }

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun aClipAndItsPosterArePairedAndCleanedTogether() {
        val clip = captures.newVideoFile().apply { writeText("mp4") }
        val poster = captures.posterFor(clip).apply { writeText("jpeg") }
        assertEquals(clip, captures.videoFor(poster.name))
        assertNull(captures.videoFor("capture-other.jpg"))
        val stray = captures.newFile().apply { writeText("old") }
        captures.cleanup(setOf(poster.name))
        assertTrue("the kept capture keeps its clip", clip.isFile && poster.isFile)
        assertFalse(stray.isFile)
        captures.delete(poster.name)
        assertFalse(clip.isFile || poster.isFile)
    }

    @Test
    fun aHeldShutterHandsOverThePosterWithTheClipBesideIt() = runBlocking {
        repository.load()
        val camera = CaptureViewModel(repository, captures, scope(), io = Dispatchers.Unconfined)
        val clip = camera.startVideo()!!
        assertNull("one recording at a time", camera.startVideo())
        assertTrue(camera.state.value.recording)
        assertFalse("no photo while recording", camera.startCapture())
        clip.writeText("mp4")
        camera.videoFinished(clip, ok = true, millis = 4_200) { _, poster -> poster.writeText("first frame") }
        until { camera.state.value.captured != null }
        val name = camera.state.value.captured!!
        assertEquals(clip, captures.videoFor(name))
        assertFalse(camera.state.value.recording || camera.state.value.capturing)
    }

    @Test
    fun aSlipOfTheFingerOrAFailureLeavesNothing() = runBlocking {
        repository.load()
        val camera = CaptureViewModel(repository, captures, scope(), io = Dispatchers.Unconfined)
        val short = camera.startVideo()!!.apply { writeText("mp4") }
        camera.videoFinished(short, ok = true, millis = 200) { _, _ -> error("no poster for a slip") }
        assertEquals(CaptureNotice.VideoTooShort, camera.state.value.notice)
        assertFalse(short.isFile)
        val broken = camera.startVideo()!!.apply { writeText("mp4") }
        camera.videoFinished(broken, ok = true, millis = 3_000) { _, _ -> throw IOException("no frame") }
        until { camera.state.value.notice == CaptureNotice.VideoFailed }
        assertEquals(emptyList<String>(), File(dir, "capture").list()!!.toList())
        assertTrue("the shutter is usable again", camera.startVideo() != null)
    }

    @Test
    fun aVideoMemoryKeepsItsClipAndLosesItWhenDeleted() = runBlocking {
        repository.load()
        val clip = captures.newVideoFile().apply { writeText("mp4 bytes") }
        val poster = captures.posterFor(clip).apply { writeText("jpeg") }
        val saved = repository.save(MemoryDraft(poster.name, 1_000L, videoFile = clip.name, videoMillis = 4_200))
        val memory = (saved as MemorySaveResult.Saved).memory
        assertEquals("${memory.id}.mp4", memory.videoFile)
        assertEquals(4_200L, memory.videoMillis)
        assertEquals("mp4 bytes", repository.video(memory)!!.readText())
        assertFalse("the pending clip moved into the store", clip.isFile || poster.isFile)
        // Survives a reload (the index keeps it; cleanup does not treat the clip as an orphan).
        val again = LocalMemoryRepository(File(dir, "memories"), captures, io = Dispatchers.Unconfined).apply { load() }
        assertNotNull(again.video(again.memories.value!!.single()))
        assertTrue(again.delete(memory.id))
        assertFalse(File(dir, "memories/photos/${memory.id}.mp4").exists())
    }

    @Test
    fun aMissingClipDoesNotSaveAPhotoInItsPlace() = runBlocking {
        repository.load()
        val poster = captures.newFile().apply { writeText("jpeg") }
        assertEquals(MemorySaveResult.CaptureMissing,
            repository.save(MemoryDraft(poster.name, 1_000L, videoFile = "capture-gone.mp4")))
    }

    @Test
    fun theIndexRoundTripsAVideoAndRejectsAPathForIt() {
        val memory = Memory("a", 1L, "a.jpg", videoFile = "a.mp4", videoMillis = 7_000)
        assertEquals(memory, MemoryIndexCodec.decode(MemoryIndexCodec.encode(listOf(memory))).single())
        val photoOnly = Memory("b", 1L, "b.jpg")
        assertFalse("a photo memory's index has no video key", MemoryIndexCodec.encode(listOf(photoOnly)).contains("video"))
        val bad = MemoryIndexCodec.encode(listOf(memory)).replace("\"a.mp4\"", "\"../x.mp4\"")
        assertTrue(runCatching { MemoryIndexCodec.decode(bad) }.isFailure)
    }

    @Test
    fun labels() {
        assertEquals("0:07", clipLabel(6_600))
        assertEquals("1:00", clipLabel(60_000))
        assertEquals("00:12", recordingLabel(12))
        assertEquals("01:00", recordingLabel(60))
    }
}
