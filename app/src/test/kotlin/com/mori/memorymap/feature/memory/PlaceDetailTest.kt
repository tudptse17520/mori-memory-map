package com.mori.memorymap.feature.memory

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Owner request 2026-11-09: the exact address near a photo, kept apart from the shareable area name. */
class PlaceDetailTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val areas = PlaceParts("Linh Chiểu", "Thủ Đức", null, "Hồ Chí Minh")

    @Test
    fun houseNumberAndStreetComeFirst() {
        assertEquals("123 Võ Văn Ngân, Linh Chiểu", placeDetailOf(AddressBits("123", "Võ Văn Ngân", "123"), areas))
        assertEquals("Võ Văn Ngân, Linh Chiểu", placeDetailOf(AddressBits(null, "Võ Văn Ngân"), areas))
    }

    @Test
    fun aNamedPlaceIsUsedWithoutAStreet() {
        assertEquals("Vincom Thủ Đức, Linh Chiểu", placeDetailOf(AddressBits(feature = "Vincom Thủ Đức"), areas))
    }

    @Test
    fun theAddressLineIsTheLastResort() {
        val line = "Hẻm 12 Hoàng Diệu 2, Linh Chiểu, Thủ Đức, Hồ Chí Minh, Việt Nam"
        assertEquals("Hẻm 12 Hoàng Diệu 2, Linh Chiểu", placeDetailOf(AddressBits(addressLine = line), areas))
    }

    @Test
    fun aCityAloneIsNotAnAddress() {
        val city = PlaceParts(adminArea = "Thành phố Hồ Chí Minh")
        assertNull(placeDetailOf(AddressBits(feature = "Thành phố Hồ Chí Minh"), city))
        assertNull("a plus code is not a name", placeDetailOf(AddressBits(feature = "7P2H+X4"), city))
        assertNull("a bare number is not a name", placeDetailOf(AddressBits(feature = "123"), city))
        assertNull(placeDetailOf(AddressBits(), city))
    }

    @Test
    fun theAreaIsNotRepeated() {
        assertEquals("Linh Chiểu Plaza, Thủ Đức", placeDetailOf(AddressBits(feature = "Linh Chiểu Plaza"), areas))
    }

    private fun repository() = LocalMemoryRepository(File(folder.root, "memories"), CaptureStore(File(folder.root, "capture")))

    private fun located(repo: LocalMemoryRepository): String = runBlocking {
        val capture = repo.run { File(folder.root, "capture").also { it.mkdirs() } }.let { File(it, "capture-1.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) } }
        val saved = repo.save(MemoryDraft(capture.name, 42L, location = MemoryLocation(10.0, 106.0, 5f)))
        (saved as MemorySaveResult.Saved).memory.id
    }

    @Test
    fun anAddressReachesAMemoryThatAlreadyHasItsAreaName() = runBlocking {
        val repo = repository().also { it.load() }
        val id = located(repo)
        assertTrue(repo.setPlaceName(id, "Linh Chiểu, Thủ Đức"))
        val before = repo.memories.value!!.single().updatedAtMillis
        assertTrue(repo.setPlace(id, PlaceFound("Khác", "123 Võ Văn Ngân, Linh Chiểu")))
        val memory = repo.memories.value!!.single()
        assertEquals("the area name is never replaced", "Linh Chiểu, Thủ Đức", memory.placeName)
        assertEquals("123 Võ Văn Ngân, Linh Chiểu", memory.placeDetail)
        assertEquals("not an edit to sync", before, memory.updatedAtMillis)
        assertEquals("123 Võ Văn Ngân, Linh Chiểu", repository().also { it.load() }.memories.value!!.single().placeDetail)
        assertFalse("nothing new", repo.setPlace(id, PlaceFound(null, "Khác")))
    }

    @Test
    fun aNewerCloudVersionKeepsTheAddress() = runBlocking {
        val repo = repository().also { it.load() }
        val id = located(repo)
        repo.setPlace(id, PlaceFound("Linh Chiểu", "123 Võ Văn Ngân, Linh Chiểu"))
        val remote = repo.memories.value!!.single().copy(title = "Mới", placeDetail = null)
        assertTrue(repo.applyRemote(listOf(remote)))
        assertEquals("123 Võ Văn Ngân, Linh Chiểu", repo.memories.value!!.single().placeDetail)
    }
}
