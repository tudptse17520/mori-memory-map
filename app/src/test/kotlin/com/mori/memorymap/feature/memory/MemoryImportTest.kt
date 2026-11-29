package com.mori.memorymap.feature.memory

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI14 B: index schema version 2 (several photos per memory), its migration, and importing chosen photos. */
class MemoryImportTest {
    private val dir: File = Files.createTempDirectory("mori-import").toFile()
    private val root = File(dir, "memories")
    private val captures = CaptureStore(File(dir, "capture"))
    private var ids = 0
    private var failIndexWrite = false
    private val sanitized = mutableListOf<String>()

    private fun repository() = LocalMemoryRepository(root, captures, newId = { "m${++ids}" }, io = Dispatchers.Unconfined,
        sanitize = { sanitized += it.name },
        replace = { part, target ->
            if (failIndexWrite && target.name == "index.json") throw IOException("disk full")
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        })

    private fun source(key: String, bytes: String, extension: String = "jpg") =
        ImportSource(key, extension) { ByteArrayInputStream(bytes.toByteArray()) }

    private fun unreadable(key: String) = ImportSource(key) { null }

    private fun photoNames() = File(root, "photos").list().orEmpty().filterNot { it.endsWith(".part") }.toSet()

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun version2RoundTripsSeveralPhotosAndSinglePhotoEntriesStayVersion1Shaped() {
        val many = Memory("a", 1, "a.jpg", extraPhotos = listOf("a-1.png", "a-2.jpg"))
        val single = Memory("b", 2, "b.jpg")
        val json = MemoryIndexCodec.encode(listOf(many, single))
        assertTrue(json.startsWith("{\"version\":2,"))
        assertTrue(json.contains("\"photos\":[\"a.jpg\",\"a-1.png\",\"a-2.jpg\"]"))
        assertEquals(1, Regex("\"photos\"").findAll(json).count()) // only the memory with several photos
        assertEquals(listOf(many, single), MemoryIndexCodec.decode(json))
        assertEquals(listOf("a.jpg", "a-1.png", "a-2.jpg"), many.photoFiles)
    }

    @Test
    fun aPhotoListMustStartWithTheCoverAndHoldDistinctPlainNames() {
        val base = "{\"version\":2,\"memories\":[{\"id\":\"a\",\"createdAt\":1,\"photo\":\"a.jpg\",\"audience\":\"Private\","
        for (photos in listOf("[\"x.jpg\",\"a.jpg\"]", "[\"a.jpg\",\"a.jpg\"]", "[\"a.jpg\",\"../b.jpg\"]", "[\"a.jpg\",3]")) {
            assertThrows(IllegalArgumentException::class.java) { MemoryIndexCodec.decode("$base\"photos\":$photos}]}") }
        }
        assertEquals(2, MemoryIndexCodec.versionOf("{\"version\":2,\"memories\":[]}"))
        assertEquals(null, MemoryIndexCodec.versionOf("not json"))
    }

    @Test
    fun aVersion1IndexIsMigratedOnLoadWithEveryFieldKept() = runBlocking {
        root.mkdirs(); File(root, "photos").mkdirs(); File(root, "photos/m1.jpg").writeText("p")
        val old = """{"version":1,"memories":[{"id":"m1","createdAt":5,"photo":"m1.jpg","title":"Biển","note":null,"audience":"Private","latitude":10.85,"longitude":106.77,"accuracy":5.0,"placeName":"Thủ Đức"}]}"""
        File(root, "index.json").writeText(old)
        val repository = repository().also { it.load() }
        val memory = repository.memories.value!!.single()
        assertEquals(Memory("m1", 5, "m1.jpg", "Biển", null, MemoryLocation(10.85, 106.77, 5f), placeName = "Thủ Đức"), memory)
        val migrated = File(root, "index.json").readText()
        assertEquals(old.replace("\"version\":1", "\"version\":2"), migrated)
        assertEquals(setOf("m1.jpg"), photoNames()) // the photo is still referenced
    }

    @Test
    fun aFailedMigrationLeavesTheVersion1FileUntouchedAndStillReadable() = runBlocking {
        root.mkdirs()
        val old = """{"version":1,"memories":[{"id":"m1","createdAt":5,"photo":"m1.jpg","title":null,"note":null,"audience":"Private"}]}"""
        File(root, "index.json").writeText(old)
        failIndexWrite = true
        val repository = repository().also { it.load() }
        assertEquals(1, repository.memories.value!!.size)
        assertArrayEquals(old.toByteArray(), File(root, "index.json").readBytes())
        assertTrue(File(root, "index.json.part").let { !it.exists() })
        failIndexWrite = false
        repository().load() // next start: migrated
        assertEquals(2, MemoryIndexCodec.versionOf(File(root, "index.json").readText()))
    }

    @Test
    fun chosenPhotosBecomeOneMemoryOnceEachAndSurviveARestart() = runBlocking {
        val repository = repository().also { it.load() }
        val result = repository.import(ImportDraft(listOf(source("u1", "one"), source("u2", "two", "png"), source("u1", "one")),
            createdAtMillis = 100, title = " Đà Lạt ", location = MemoryLocation(11.94, 108.44, null), note = " sương "))
        result as ImportResult.Saved
        assertEquals(0, result.skipped)
        assertEquals("m1.jpg", result.memory.photoFile)
        assertEquals(listOf("m1-1.png"), result.memory.extraPhotos) // the duplicate u1 is imported once
        assertEquals("Đà Lạt", result.memory.title)
        assertEquals("sương", result.memory.note) // UI17 L: the C.4 note, trimmed
        assertEquals(listOf("one", "two"), repository.photos(result.memory).map { it.readText() })
        assertEquals(listOf("m1.jpg", "m1-1.png"), sanitized) // every copied photo, once
        val restarted = repository().also { it.load() }
        assertEquals(listOf(result.memory), restarted.memories.value)
        assertEquals(setOf("m1.jpg", "m1-1.png"), photoNames()) // cleanup keeps every photo of the memory
    }

    @Test
    fun theChosenAudienceIsKept() = runBlocking {
        // 2026-11-16: an import chosen for friends is not saved as "Chỉ mình tôi".
        val repository = repository().also { it.load() }
        val result = repository.import(ImportDraft(listOf(source("u1", "one")), createdAtMillis = 5, audience = Audience.Friends))
        result as ImportResult.Saved
        assertEquals(Audience.Friends, result.memory.audience)
        assertEquals(Audience.Friends, repository().also { it.load() }.memories.value!!.single().audience)
    }

    @Test
    fun unreadablePhotosAreLeftOutAndNoneReadableWritesNothing() = runBlocking {
        val repository = repository().also { it.load() }
        val broken = ImportSource("u3") { object : InputStream() { override fun read(): Int = throw IOException("bad") } }
        val result = repository.import(ImportDraft(listOf(unreadable("u0"), source("u1", "one"), broken), 1))
        result as ImportResult.Saved
        assertEquals(2, result.skipped)
        assertEquals(listOf("m1.jpg"), result.memory.photoFiles)
        assertEquals(ImportResult.NothingReadable, repository.import(ImportDraft(listOf(unreadable("x"), broken), 2)))
        assertEquals(setOf("m1.jpg"), photoNames())
        assertEquals(1, repository.memories.value!!.size)
    }

    @Test
    fun aFailedIndexWriteOrACancellationLeavesNoOrphanPhoto() = runBlocking {
        val repository = repository().also { it.load() }
        failIndexWrite = true
        assertEquals(ImportResult.StorageFailed, repository.import(ImportDraft(listOf(source("a", "1"), source("b", "2")), 1)))
        assertEquals(emptySet<String>(), photoNames())
        failIndexWrite = false
        val cancelling = ImportSource("c") { throw CancellationException("user left") }
        assertThrows(CancellationException::class.java) {
            runBlocking { repository.import(ImportDraft(listOf(source("a", "1"), cancelling, source("b", "2")), 1)) }
        }
        assertEquals(emptySet<String>(), photoNames())
        assertEquals(emptyList<Memory>(), repository.memories.value)
    }
}
