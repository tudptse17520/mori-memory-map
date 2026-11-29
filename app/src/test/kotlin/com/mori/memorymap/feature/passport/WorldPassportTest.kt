package com.mori.memorymap.feature.passport

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldPassportTest {
    private fun m(id: String, day: Long, lat: Double, lon: Double) = Memory(id, day * 86_400_000L, "$id.jpg", location = MemoryLocation(lat, lon, 5f))

    private val hcm = m("hcm", 1, 10.7769, 106.7009)
    private val hue = m("hue", 2, 16.4637, 107.5909)
    private val tokyo = m("tokyo", 3, 35.6762, 139.6503)
    private val osaka = m("osaka", 4, 34.6937, 135.5023)
    private val paris = m("paris", 5, 48.8566, 2.3522)

    @Test
    fun `viet nam needs no lookup, places abroad wait for theirs`() {
        val todo = cellsToLookUp(listOf(hcm, hue, tokyo, paris), emptyMap())
        assertEquals(2, todo.size)
        val known = mapOf(worldCell(35.6762, 139.6503) to WorldPlace("JP", "Nhật Bản", "Tokyo"))
        assertEquals(listOf(48.8566 to 2.3522), cellsToLookUp(listOf(hcm, tokyo, paris), known))
    }

    @Test
    fun `a stamp per country, most visited first, with its cities`() {
        val known = mapOf(
            worldCell(35.6762, 139.6503) to WorldPlace("JP", "Nhật Bản", "Tokyo"),
            worldCell(34.6937, 135.5023) to WorldPlace("JP", "Nhật Bản", "Osaka"),
        )
        val stamps = worldStamps(listOf(hcm, hue, tokyo, osaka, paris), known)
        assertEquals(listOf("VN", "JP"), stamps.map { it.code }) // Paris waits for its lookup
        assertEquals(2, stamps[0].count)
        assertEquals(listOf("Tokyo", "Osaka"), stamps[1].cities)
        assertTrue(stamps[0].cities.containsAll(listOf("TP. Hồ Chí Minh", "Huế")))
    }

    @Test
    fun `flags come from the country code`() {
        assertEquals("🇯🇵", flagOf("JP"))
        assertEquals("🇻🇳", flagOf("VN"))
        assertEquals("🌍", flagOf("??"))
    }
}
