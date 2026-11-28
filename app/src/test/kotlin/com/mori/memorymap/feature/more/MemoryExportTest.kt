package com.mori.memorymap.feature.more

import com.mori.memorymap.feature.memory.*
import java.io.*
import java.nio.file.Files
import java.util.zip.ZipFile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class MemoryExportTest {
    private class Memories(items: List<Memory>?, private val files: List<File> = emptyList()) : MemoryRepository {
        override val memories = MutableStateFlow(items)
        override val saved = MutableSharedFlow<Memory>()
        override suspend fun save(draft: MemoryDraft): MemorySaveResult = error("must be read only")
        override fun photo(memory: Memory) = files.firstOrNull { it.name == memory.photoFile }
        override fun photos(memory: Memory) = files
    }
    @Test fun exportsActualMetadataAndEveryPhotoWithoutChangingTheOriginals() = runBlocking {
        val root = Files.createTempDirectory("mori-export-test").toFile()
        try {
            val a = File(root, "a.jpg").also { it.writeBytes(byteArrayOf(1, 2, 3)) }
            val b = File(root, "b.jpg").also { it.writeBytes(byteArrayOf(4, 5, 6)) }
            val memory = Memory("test", 1L, "a.jpg", title = "Test \"title\"", note = "line\nnext", extraPhotos = listOf("b.jpg"))
            val archive = MemoryExportRepository(Memories(listOf(memory), listOf(a, b)), File(root, "cache"), Dispatchers.Unconfined).prepare()
            ZipFile(archive.file).use { zip ->
                assertEquals(listOf(memory), MemoryIndexCodec.decode(zip.getInputStream(zip.getEntry("memories.json")).reader().readText()))
                assertArrayEquals(a.readBytes(), zip.getInputStream(zip.getEntry("photos/test/a.jpg")).readBytes())
                assertArrayEquals(b.readBytes(), zip.getInputStream(zip.getEntry("photos/test/b.jpg")).readBytes())
            }
            assertEquals(2, archive.photos); assertEquals(0, archive.missing); assertTrue(a.isFile && b.isFile)
        } finally { root.deleteRecursively() }
    }
    @Test fun missingPhotosAreCountedRatherThanPretendingTheArchiveIsComplete() = runBlocking {
        val root = Files.createTempDirectory("mori-export-test").toFile()
        try {
            val archive = MemoryExportRepository(Memories(listOf(Memory("test", 1, "missing.jpg"))), root, Dispatchers.Unconfined).prepare()
            assertEquals(1, archive.missing); assertEquals(0, archive.photos)
            ZipFile(archive.file).use { assertEquals(1, it.size()) }
        } finally { root.deleteRecursively() }
    }
    @Test fun unsafePathsAbortAndRemoveOnlyThePartialOwnedArchive() = runBlocking {
        val root = Files.createTempDirectory("mori-export-test").toFile()
        try {
            val marker = File(root, "keep.txt").also { it.writeText("keep") }
            val repository = MemoryExportRepository(Memories(listOf(Memory("../escape", 1, "a.jpg"))), root, Dispatchers.Unconfined)
            try { repository.prepare(); fail("unsafe ID accepted") } catch (_: IOException) { }
            assertEquals(listOf("keep.txt"), root.listFiles()!!.map { it.name }); assertTrue(marker.isFile)
        } finally { root.deleteRecursively() }
    }
    @Test fun aFailedDestinationWriteKeepsThePreparedArchiveForRetry() = runBlocking {
        val root = Files.createTempDirectory("mori-export-test").toFile()
        try {
            val repository = MemoryExportRepository(Memories(emptyList()), root, Dispatchers.Unconfined)
            val archive = repository.prepare()
            assertFalse(repository.save(archive) { object : OutputStream() { override fun write(b: Int) { throw IOException() } } })
            assertTrue(archive.file.isFile)
            val output = ByteArrayOutputStream()
            assertTrue(repository.save(archive) { output }); assertArrayEquals(archive.file.readBytes(), output.toByteArray())
        } finally { root.deleteRecursively() }
    }
}
