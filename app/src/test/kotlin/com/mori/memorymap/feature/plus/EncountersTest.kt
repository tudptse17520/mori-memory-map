package com.mori.memorymap.feature.plus

import com.mori.memorymap.feature.friends.SharedMemory
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EncountersTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun millis(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli() + 3_600_000
    private fun mine(id: String, d: LocalDate, lat: Double, lon: Double) = Memory(id, millis(d), "$id.jpg", location = MemoryLocation(lat, lon, 5f))
    private fun theirs(id: String, d: LocalDate, lat: Double?, lon: Double?, pair: String = "a_b", incoming: Boolean = true) =
        SharedMemory(id, pair, incoming, "Lan", null, null, millis(d), "Đà Lạt", lat, lon, null, false)

    @Test
    fun `a crossing is the same place on another day, longest gap first`() {
        val my = listOf(mine("m1", LocalDate.of(2024, 3, 1), 11.9404, 108.4583), mine("m2", LocalDate.of(2026, 1, 1), 21.0285, 105.8542))
        val got = crossings(my, listOf(
            theirs("t1", LocalDate.of(2026, 6, 1), 11.9410, 108.4588),   // ~85 m from m1, two years later
            theirs("t2", LocalDate.of(2026, 1, 1), 21.0286, 105.8543),   // same day as m2: not a crossing
            theirs("t3", LocalDate.of(2026, 2, 1), 21.0300, 105.8700),   // too far
            theirs("t4", LocalDate.of(2026, 2, 3), null, null),          // no place
        ), zone)
        assertEquals(listOf("t1"), got.map { it.theirs.id })
        assertTrue(got[0].metres < 150 && got[0].daysApart > 700)
    }

    @Test
    fun `gaps read in years, months and days`() {
        assertEquals(Triple(2L, 3L, 0L), gapParts(2 * 365 + 90))
        assertEquals(Triple(0L, 0L, 12L), gapParts(12))
    }

    @Test
    fun `a duo counts places, shared days and exchanges for one friend only`() {
        val my = listOf(mine("m1", LocalDate.of(2025, 5, 5), 11.94, 108.45))
        val received = listOf(theirs("t1", LocalDate.of(2026, 5, 5), 11.9401, 108.4501), theirs("t2", LocalDate.of(2025, 5, 5), 16.0, 108.2),
            theirs("x", LocalDate.of(2025, 5, 5), 16.0, 108.2, pair = "a_c"))
        val sent = listOf(theirs("s1", LocalDate.of(2024, 1, 1), null, null, incoming = false))
        val d = duo(my, received, sent, "a_b", zone)
        assertEquals(1, d.crossings.size); assertEquals(1, d.sameDays); assertEquals(3, d.exchanged)
        assertEquals(millis(LocalDate.of(2024, 1, 1)), d.firstShare); assertEquals(2, d.theirPoints.size)
    }

    @Test
    fun `place notes point the right way`() {
        assertEquals(0, compassPoint(bearingDegrees(10.0, 106.0, 11.0, 106.0)))   // north
        assertEquals(2, compassPoint(bearingDegrees(10.0, 106.0, 10.0, 107.0)))   // east
        assertEquals(4, compassPoint(bearingDegrees(11.0, 106.0, 10.0, 106.0)))   // south
        assertEquals(1, compassPoint(45.0)); assertEquals(0, compassPoint(350.0))
    }
}
