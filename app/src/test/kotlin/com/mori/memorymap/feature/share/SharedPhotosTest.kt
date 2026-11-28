package com.mori.memorymap.feature.share

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI12 G: one temporary copy at a time, inside cache/shared only, and a text without location or account data. */
class SharedPhotosTest {
    private val cache = Files.createTempDirectory("mori-share").toFile().apply { deleteOnExit() }
    private fun photo(name: String, bytes: ByteArray) = File(cache.parentFile, name).apply { writeBytes(bytes); deleteOnExit() }

    @Test
    fun aShareCopiesThePhotoIntoTheSharedFolderUnderATimeName() {
        val source = photo("4b1c-memory-id.jpg", byteArrayOf(1, 2, 3))
        val copy = SharedPhotos.prepare(cache, source, 1_700_000_000_000)
        assertEquals(SharedPhotos.directory(cache), copy.parentFile)
        assertEquals("mori-1700000000000.jpg", copy.name) // no memory id in the name
        assertArrayEquals(byteArrayOf(1, 2, 3), copy.readBytes())
        assertTrue(source.exists()) // the memory's own photo is untouched
        assertEquals("image/jpeg", SharedPhotos.mimeOf(copy))
    }

    @Test
    fun theFolderHoldsOnlyTheLatestShareAndClearEmptiesIt() {
        SharedPhotos.prepare(cache, photo("a.png", byteArrayOf(9)), 1)
        val second = SharedPhotos.prepare(cache, photo("b.jpg", byteArrayOf(8)), 2)
        assertEquals(listOf(second.name), SharedPhotos.directory(cache).list()!!.toList())
        SharedPhotos.clear(cache)
        assertEquals(0, SharedPhotos.directory(cache).list()!!.size)
        SharedPhotos.clear(File(cache, "missing")) // nothing to clear: no error
    }

    @Test
    fun anUnknownExtensionIsSharedAsJpegAndAMissingPhotoFails() {
        val copy = SharedPhotos.prepare(cache, photo("c.HEIC-like", byteArrayOf(7)), 3)
        assertEquals("mori-3.jpg", copy.name)
        assertEquals("image/png", SharedPhotos.mimeOf(File("x.PNG")))
        val failed = runCatching { SharedPhotos.prepare(cache, File(cache, "gone.jpg"), 4) }
        assertTrue(failed.isFailure)
        assertFalse(File(SharedPhotos.directory(cache), "mori-4.jpg").exists())
    }

    @Test
    fun theTextIsTheTitleAndThePlaceOnlyWhenAskedNeverCoordinates() {
        val memory = Memory("id", 0, "p.jpg", title = "  Biển buổi sáng ", note = "riêng tư",
            location = MemoryLocation(10.85, 106.77, 5f), placeName = "Thủ Đức, Hồ Chí Minh")
        assertEquals("Biển buổi sáng", shareTextOf(memory))
        assertEquals("Biển buổi sáng · Thủ Đức, Hồ Chí Minh", shareTextOf(memory, includePlace = true))
        assertNull(shareTextOf(memory.copy(title = " ")))
        val text = shareTextOf(memory, includePlace = true)!!
        assertFalse(text.contains("10.85") || text.contains("106.77") || text.contains("riêng tư"))
    }

    @Test
    fun theProviderExposesOnlyOutgoingPhotosCameraCapturesAndInviteCardsAndIsNotExported() {
        val module = File(System.getProperty("user.dir"))
        val paths = File(module, "src/main/res/xml/share_paths.xml").readText()
        val entries = Regex("""<([\w-]+-path)\s+name="([^"]+)"\s+path="([^"]*)"""").findAll(paths)
            .map { it.groupValues.drop(1) }.toList()
        assertEquals(listOf(listOf("cache-path", "shared", "shared/"), listOf("cache-path", "chat_camera", "chat-camera/"),
            listOf("cache-path", "invite_qr", "invite-qr/")), entries)
        val manifest = File(module, "src/main/AndroidManifest.xml").readText()
        val provider = Regex("""<provider[\s\S]*?</provider>""").find(manifest)!!.value
        assertTrue(provider.contains("android:exported=\"false\""))
        assertTrue(provider.contains("android:grantUriPermissions=\"true\""))
        assertEquals(1, Regex("<provider").findAll(manifest).count())
    }
}
