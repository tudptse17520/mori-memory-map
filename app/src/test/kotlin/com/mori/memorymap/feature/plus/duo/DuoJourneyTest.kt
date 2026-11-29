package com.mori.memorymap.feature.plus.duo

import com.mori.memorymap.feature.friends.SharedMemory
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuoJourneyTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun at(day: LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()
    private fun mine(id: String, day: LocalDate, lat: Double?, lon: Double?) =
        Memory(id, at(day), "$id.jpg", location = if (lat != null && lon != null) MemoryLocation(lat, lon, null) else null)
    private fun theirs(id: String, day: LocalDate, lat: Double?, lon: Double?, pair: String = "a_b", hidden: Boolean = false) =
        SharedMemory(id = id, pairId = pair, incoming = true, otherName = "Lan", title = null, note = null, capturedAt = at(day),
            placeName = null, latitude = lat, longitude = lon, thumbnail = null, hidden = hidden)

    @Test
    fun `both journeys in time order, only the friend's placed shares, blooms where both stood`() {
        val my = listOf(mine("m2", LocalDate.of(2026, 5, 1), 10.77, 106.70), mine("m1", LocalDate.of(2026, 1, 1), 21.03, 105.85),
            mine("m3", LocalDate.of(2026, 6, 1), null, null))
        val their = listOf(theirs("t1", LocalDate.of(2026, 3, 1), 10.7701, 106.7001), theirs("t2", LocalDate.of(2026, 4, 1), null, null),
            theirs("t3", LocalDate.of(2026, 2, 1), 16.0, 108.2, pair = "other"), theirs("t4", LocalDate.of(2026, 2, 2), 16.0, 108.2, hidden = true))
        val j = duoJourney(my, their, "a_b", zone)!!
        assertEquals(listOf(21.03, 10.77), j.mine.map { it.latitude })
        assertEquals(1, j.theirs.size)
        assertEquals(1, j.blooms.size)
        assertEquals(at(LocalDate.of(2026, 5, 1)), j.blooms[0].at) // when the second of them got there
        assertEquals(at(LocalDate.of(2026, 1, 1)), j.start)
        assertEquals(at(LocalDate.of(2026, 5, 1)), j.end)
        assertEquals(0.5f, j.fraction(j.timeAt(0.5f)), 1e-3f)
        assertNull(duoJourney(listOf(mine("x", LocalDate.of(2026, 1, 1), null, null)), emptyList(), "a_b", zone))
    }

    @Test
    fun `Mercator round trips`() {
        for (lat in listOf(-60.0, 0.0, 10.77, 21.03, 70.0)) assertEquals(lat, latitudeOf(mercatorY(lat)), 1e-9)
        assertEquals(105.85, longitudeOf(mercatorX(105.85)), 1e-9)
    }

    @Test
    fun `the frame holds every place with a margin, at the picture's shape, and is never a point`() {
        val points = listOf(21.03 to 105.85, 10.77 to 106.70, 16.05 to 108.2)
        val f = duoFrame(points, 0.82f)!!
        assertEquals(0.82, (f.x1 - f.x0) / (f.y1 - f.y0), 1e-6)
        for ((lat, lon) in points) {
            assertTrue(f.x(lon, 820f) in 0f..820f)
            assertTrue(f.y(lat, 1000f) in 0f..1000f)
        }
        assertTrue(f.north > 21.03 && f.south < 10.77)
        val one = duoFrame(listOf(10.77 to 106.70), 1f)!!
        assertTrue(one.x1 - one.x0 > 0.0005)
        assertEquals(500f, one.x(106.70, 1000f), 0.5f)
        assertTrue(abs(one.y(10.77, 1000f) - 500f) < 0.5f)
        assertNull(duoFrame(emptyList(), 1f))
    }
}
