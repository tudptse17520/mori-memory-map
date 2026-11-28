package com.mori.memorymap.feature.passport

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProvincesTest {
    private fun at(lat: Double, lon: Double, place: String? = null, time: Long = 1L, id: String = "m") =
        Memory(id, time, "$id.jpg", location = MemoryLocation(lat, lon, 5f), placeName = place)

    @Test
    fun `there are 34 provinces and every former one maps into them`() {
        assertEquals(34, Provinces34.size)
        assertEquals(emptySet<String>(), FormerProvinces.map { it.now }.toSet() - Provinces34.toSet())
        assertEquals(Provinces34.toSet(), FormerProvinces.map { it.now }.toSet())
    }

    @Test
    fun `a name in the place name wins, also a former province's`() {
        assertEquals("TP. Hồ Chí Minh", provinceOf(at(0.0, 0.0, "Phường Bến Nghé, Thành phố Hồ Chí Minh")))
        assertEquals("Lâm Đồng", provinceOf(at(0.0, 0.0, "Phan Thiết, Tỉnh Bình Thuận")))
        assertEquals("Huế", provinceOf(at(0.0, 0.0, "Phú Hội, Thừa Thiên Huế")))
    }

    @Test
    fun `without a name, the nearest former centre decides`() {
        assertEquals("Lâm Đồng", provinceOf(at(11.9416, 108.4419, "Phường 1, Thành phố Đà Lạt")))
        assertEquals("TP. Hồ Chí Minh", provinceOf(at(10.8700, 106.8030, "Phường Linh Trung, Thành phố Thủ Đức")))
        assertEquals("Hà Nội", provinceOf(at(21.0285, 105.8542)))
    }

    @Test
    fun `abroad and nowhere`() {
        assertEquals(ABROAD, provinceOf(at(35.6762, 139.6503)))
        assertNull(provinceOf(Memory("x", 1L, "x.jpg")))
    }

    @Test
    fun `stamps in the order first reached, counted, newest memory as cover`() {
        val stamps = passportStamps(listOf(
            at(11.94, 108.44, time = 30, id = "dl2"),
            at(21.03, 105.85, time = 20, id = "hn"),
            at(11.95, 108.45, time = 10, id = "dl1"),
        ))
        assertEquals(listOf("Lâm Đồng", "Hà Nội"), stamps.map { it.province })
        assertEquals(2, stamps.first().count)
        assertEquals("dl2", stamps.first().cover.id)
        assertEquals(10L, stamps.first().firstMillis)
    }
}
