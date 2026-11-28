package com.mori.memorymap.feature.plus.trips

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TripsTest {
    private val zone: ZoneId = ZoneOffset.ofHours(7)
    private fun at(d: Int, h: Int, m: Int = 11) = LocalDateTime.of(2026, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()
    private fun mem(id: String, millis: Long, lat: Double, lon: Double) = Memory(id, millis, "$id.jpg", location = MemoryLocation(lat, lon, 5f))
    private val hcm = 10.78 to 106.70
    private val dalat = 11.94 to 108.45
    private val nhatrang = 12.24 to 109.19

    private val life = buildList {
        // Home: many memories in Ho Chi Minh City through the month.
        for (d in listOf(1, 2, 3, 10, 12, 14, 16, 18, 26, 28)) add(mem("h$d", at(d, 9), hcm.first, hcm.second))
        // A trip: Da Lat for two days, then Nha Trang.
        add(mem("t1", at(5, 10), dalat.first, dalat.second))
        add(mem("t2", at(5, 18), dalat.first + 0.01, dalat.second))
        add(mem("t3", at(6, 12), dalat.first, dalat.second + 0.02))
        add(mem("t4", at(7, 15), nhatrang.first, nhatrang.second))
        // A lone memory away (one memory is not a trip).
        add(mem("solo", at(20, 12), dalat.first, dalat.second))
    }

    @Test
    fun `home is where most memories are`() {
        val (lat, lon) = home(life)!!
        assertTrue(kmBetween(lat, lon, hcm.first, hcm.second) < 5)
    }

    @Test
    fun `a run away from home is one trip, with its places, days and distance`() {
        val found = trips(life, zone)
        assertEquals(1, found.size)
        val trip = found.single()
        assertEquals(listOf("t1", "t2", "t3", "t4"), trip.memories.map { it.id })
        assertEquals(listOf("Lâm Đồng", "Khánh Hòa"), trip.places)
        assertEquals(3, trip.days)
        assertTrue(trip.km in 80.0..150.0)
        assertEquals(3, tripDays(trip, zone).size)
    }

    @Test
    fun `a long gap splits trips, and home breaks a trip`() {
        val two = life + listOf(mem("x1", at(24, 9), nhatrang.first, nhatrang.second), mem("x2", at(24, 20), nhatrang.first, nhatrang.second))
        assertEquals(2, trips(two, zone).size)
        assertEquals("x1", trips(two, zone).first().memories.first().id)
    }
}
