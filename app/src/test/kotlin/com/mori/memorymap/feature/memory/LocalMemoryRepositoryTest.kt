package com.mori.memorymap.feature.memory

import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import com.mori.memorymap.feature.timeline.TimelineContent
import com.mori.memorymap.feature.timeline.datedMemories
import com.mori.memorymap.feature.timeline.timelineOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalMemoryRepositoryTest {
    private val dir: File = Files.createTempDirectory("mori-memories").toFile()
    private val root = File(dir, "memories")
    private val captures = CaptureStore(File(dir, "capture"))
    private var ids = 0

    private fun repository() = LocalMemoryRepository(root, captures, newId = { "m${++ids}" }, io = Dispatchers.Unconfined)

    private fun pending(bytes: String = "jpeg"): String = captures.newFile().also { it.writeText(bytes) }.name

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun aSavedMemorySurvivesARestartWithItsPhotoAndFields() = runBlocking {
        val first = repository().also { it.load() }
        assertEquals(emptyList<Memory>(), first.memories.value)
        val capture = pending("photo-bytes")
        val result = first.save(MemoryDraft(capture, 1_700_000_000_000, title = "  Tối nay ", note = "",
            location = MemoryLocation(10.85, 106.77, 12f)))
        val saved = (result as MemorySaveResult.Saved).memory
        assertEquals("Tối nay", saved.title)
        assertNull(saved.note)
        assertNull("the pending capture is consumed", captures.existing(capture))
        val restarted = repository().also { it.load() }
        assertEquals(listOf(saved), restarted.memories.value)
        assertEquals("photo-bytes", restarted.photo(saved)!!.readText())
    }

    @Test
    fun newestFirstAndCountsComeFromWhatIsStored() = runBlocking {
        val repository = repository().also { it.load() }
        repository.save(MemoryDraft(pending(), 1_000))
        repository.save(MemoryDraft(pending(), 3_000))
        assertEquals(listOf(3_000L, 1_000L), repository.memories.value!!.map { it.createdAtMillis })
    }

    @Test
    fun savingAcrossMonthAndYearChangesKeepsOlderMemoriesAndPhotosReachable() = runBlocking {
        val zone = ZoneId.of("Asia/Ho_Chi_Minh")
        val dates = listOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1))
        val original = repository().also { it.load() }
        dates.forEach { date ->
            val timestamp = date.atStartOfDay(zone).toInstant().toEpochMilli()
            assertTrue(original.save(MemoryDraft(pending(date.toString()), timestamp)) is MemorySaveResult.Saved)
        }
        val restarted = repository().also { it.load() }
        val records = checkNotNull(restarted.memories.value)
        val timeline = timelineOf(records, requestedYear = null, zone) as TimelineContent.Ready
        assertEquals(listOf(2027 to 1, 2026 to 12, 2026 to 11), timeline.months.map { it.year to it.month })
        dates.forEach { date ->
            val memory = datedMemories(records, YearMonth.from(date), zone).getValue(date).single()
            assertEquals(date.toString(), restarted.photo(memory)?.readText())
        }
    }

    @Test
    fun orphanPhotosAndPartialFilesAreRemovedButNeverOnADamagedIndex() = runBlocking {
        val repository = repository().also { it.load() }
        val kept = (repository.save(MemoryDraft(pending(), 1)) as MemorySaveResult.Saved).memory
        val photos = File(root, "photos")
        File(photos, "orphan.jpg").writeText("x") // a crash after the photo move, before the index
        File(photos, "m9.jpg.part").writeText("x")
        repository().load()
        assertEquals(setOf(kept.photoFile), photos.list()!!.toSet())
        // A damaged index with no usable copy: nothing is deleted, the list is unavailable (not empty).
        File(root, "index.backup.json").delete()
        File(root, "index.json").writeText("{\"version\":1,\"memories\":[{\"id\":")
        File(photos, "orphan.jpg").writeText("x")
        val damaged = repository().also { it.load() }
        assertNull(damaged.memories.value)
        assertTrue(File(photos, "orphan.jpg").exists())
        assertEquals(MemorySaveResult.StorageFailed, damaged.save(MemoryDraft(pending(), 2)))
    }

    @Test
    fun aMissingCaptureSavesNothing() = runBlocking {
        val repository = repository().also { it.load() }
        assertEquals(MemorySaveResult.CaptureMissing, repository.save(MemoryDraft("capture-gone.jpg", 1)))
        assertEquals(MemorySaveResult.CaptureMissing, repository.save(MemoryDraft("../index.json", 1)))
        assertEquals(emptyList<Memory>(), repository.memories.value)
        assertFalse(File(root, "index.json").exists())
    }

    @Test
    fun pendingCapturesAreCleanedExceptTheOnesStillShown() {
        val shown = pending()
        val stale = pending()
        captures.cleanup(keep = setOf(shown))
        assertNotNull(captures.existing(shown))
        assertNull(captures.existing(stale))
    }

    /** UI20 9: a damaged or vanished index comes back from its copy; no memory or photo is lost. */
    @Test
    fun aDamagedOrMissingIndexIsRestoredFromItsCopy() = runBlocking {
        val first = repository().also { it.load() }
        assertTrue(first.save(MemoryDraft(pending(), 42L)) is MemorySaveResult.Saved)
        val id = first.memories.value!!.single().id
        val indexFile = File(root, "index.json")
        indexFile.writeText("{ damaged")
        val restored = repository().also { it.load() }
        assertEquals(id, restored.memories.value!!.single().id)
        assertTrue(File(root, "photos/$id.jpg").isFile)
        assertTrue("the index is whole again", indexFile.readText().contains(id))
        indexFile.delete()
        assertEquals(id, repository().also { it.load() }.memories.value!!.single().id)
    }

    /** A damaged index whose copy is damaged too stays unavailable and deletes nothing. */
    @Test
    fun aDamagedCopyNeverBecomesAnEmptyStore() = runBlocking {
        val first = repository().also { it.load() }
        first.save(MemoryDraft(pending(), 42L))
        val id = first.memories.value!!.single().id
        File(root, "index.json").writeText("{ damaged")
        File(root, "index.backup.json").writeText("[ damaged")
        assertNull(repository().also { it.load() }.memories.value)
        assertTrue(File(root, "photos/$id.jpg").isFile)
    }
}
