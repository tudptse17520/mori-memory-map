package com.mori.memorymap.feature.plus

import com.mori.memorymap.feature.memory.Capsule
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConstellationTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun at(day: LocalDate, id: String, lat: Double? = null, lon: Double? = null, capsule: Capsule? = null) =
        Memory(id, day.atStartOfDay(zone).toInstant().toEpochMilli() + 3_600_000, "$id.jpg",
            location = if (lat != null && lon != null) MemoryLocation(lat, lon, 5f) else null, capsule = capsule)

    @Test
    fun `stars follow the order memories were made and stay inside the sky`() {
        val list = listOf(at(LocalDate.of(2026, 3, 1), "b", 11.94, 108.45), at(LocalDate.of(2026, 1, 1), "a", 21.03, 105.85),
            at(LocalDate.of(2026, 7, 1), "c", 10.77, 106.70), at(LocalDate.of(2025, 7, 1), "old", 16.0, 108.2))
        val stars = constellationStars(list, 2026, zone)
        assertEquals(listOf("a", "b", "c"), stars.map { it.memoryId })
        stars.forEach { assertTrue(it.x in 0f..1f && it.y in 0f..1f) }
        // North is up: Hà Nội (a) above Sài Gòn (c).
        assertTrue(stars[0].y < stars[2].y)
    }

    @Test
    fun `a memory without a place gets the same spot every time, sleeping ones are not stars`() {
        val list = listOf(at(LocalDate.of(2026, 5, 5), "nowhere"),
            at(LocalDate.of(2026, 5, 6), "asleep", 11.0, 108.0, Capsule(1, 9_999_999_999_999)))
        val first = constellationStars(list, 2026, zone)
        assertEquals(first, constellationStars(list, 2026, zone))
        assertEquals(listOf("nowhere"), first.map { it.memoryId })
    }

    @Test
    fun `years newest first and seasons tint the stars`() {
        val list = listOf(at(LocalDate.of(2024, 1, 1), "x"), at(LocalDate.of(2026, 1, 1), "y"), at(LocalDate.of(2024, 9, 1), "z"))
        assertEquals(listOf(2026, 2024), constellationYears(list, zone))
        assertEquals(205f, seasonHue(1)); assertEquals(95f, seasonHue(3)); assertEquals(40f, seasonHue(6)); assertEquals(340f, seasonHue(9))
    }
}
