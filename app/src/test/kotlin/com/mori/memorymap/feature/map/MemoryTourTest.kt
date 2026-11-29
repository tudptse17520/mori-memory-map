package com.mori.memorymap.feature.map

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryTourTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = ZonedDateTime.of(y, m, d, h, 0, 0, 0, zone).toInstant().toEpochMilli()
    private fun memory(id: String, time: Long, lat: Double? = 11.94, lon: Double = 108.44) =
        Memory(id, time, "$id.jpg", location = lat?.let { MemoryLocation(it, lon, 5f) })

    @Test
    fun `stops go oldest first, merge one place, skip memories without a place`() {
        val stops = tourStops(listOf(
            memory("c", at(2026, 3, 1), 11.9500),
            memory("a", at(2026, 1, 1), 11.9400),
            memory("b", at(2026, 2, 1), 11.94005),
            memory("x", at(2026, 2, 15), null),
        ))
        assertEquals(listOf("a", "c"), stops.map { it.id })
    }

    @Test
    fun `a long story keeps twelve stops from first to last`() {
        val many = (0 until 30).map { i -> memory("m$i", at(2025, 1, 1) + i * 86_400_000L, 10.0 + i * 0.1) }
        val stops = tourStops(many)
        assertEquals(TOUR_MAX_STOPS, stops.size)
        assertEquals("m0", stops.first().id)
        assertEquals("m29", stops.last().id)
    }

    @Test
    fun `each shot is close and steeply tilted, turning and circling one way then the other`() {
        val m = memory("a", at(2026, 1, 1))
        val first = tourShot(0, m, 1)
        val second = tourShot(1, m, 2)
        assertEquals(TOUR_TILT, first.tilt, 0.0)
        assertTrue(first.bearing < 0 && second.bearing > 0)
        assertEquals(2, second.serial)
        // The drone orbit turns the other way at each stop and lasts while the stop shows.
        assertTrue(first.orbit > 0 && second.orbit < 0)
        assertEquals(TOUR_HOLD_MILLIS.toInt(), first.orbitMillis)
    }

    @Test
    fun `this day in earlier years, nearest year first`() {
        val today = LocalDate.of(2026, 11, 12)
        val found = onThisDay(listOf(
            memory("2023", at(2023, 11, 12)),
            memory("2025", at(2025, 11, 12)),
            memory("today", at(2026, 11, 12)),
            memory("other", at(2025, 11, 13)),
        ), today, zone)
        assertEquals(listOf("2025" to 1, "2023" to 3), found.map { it.first.id to it.second })
    }

    @Test
    fun `distance on the Earth`() {
        assertEquals(0.0, metresBetween(11.94, 108.44, 11.94, 108.44), 0.001)
        val oneDegree = metresBetween(0.0, 0.0, 1.0, 0.0)
        assertTrue(oneDegree in 111_000.0..111_400.0)
    }
}
