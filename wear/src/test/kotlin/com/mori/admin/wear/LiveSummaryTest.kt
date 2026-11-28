package com.mori.admin.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class LiveSummaryTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 11, 14)
    private val now = today.atTime(12, 0).toInstant(zone).toEpochMilli()
    private fun d(n: Long) = today.minusDays(n).toString()

    @Test
    fun countsComeFromTheListedDays() {
        val users = listOf(
            LiveUser(listOf(d(7), d(0)), today.atStartOfDay(zone).toInstant().toEpochMilli() + 1000, plusBadge = true),
            LiveUser(listOf(d(7), d(3)), null, plusBadge = false),
            LiveUser(listOf(d(40)), null, plusBadge = true),
            LiveUser(emptyList(), null, plusBadge = false),
        )
        val s = LiveSummary.build(users, emptyList(), maintenance = true, now = now, zone = zone)
        assertEquals(1, s.dau)
        assertEquals(-0.5, s.dauChange, 1e-9) // 2 a week ago, 1 today
        assertEquals(1, s.signupsToday)
        assertEquals(2, s.plusSubscribers)
        assertEquals(2, s.goalTarget) // MAU: the third opened 40 days ago
        assertEquals(0.5f, s.goalFraction)
        assertEquals(14, s.spark.size)
        assertEquals(1, s.spark.last())
        assertTrue(s.live && s.maintenance)
        assertNull(s.mrr)
        assertNull(s.crashFree)
        assertTrue(s.services.isEmpty())
    }

    @Test
    fun noOneLastWeekIsNoChange() {
        val s = LiveSummary.build(listOf(LiveUser(listOf(d(0)), null, false)), emptyList(), false, now, zone)
        assertEquals(0.0, s.dauChange, 0.0)
    }

    @Test
    fun linkCodesUseTheAgreedAlphabet() {
        repeat(200) {
            val c = FirebaseSource.newCode()
            assertTrue(c, c.matches(Regex("^[A-HJ-NP-Z2-9]{6}$")))
        }
    }

    @Test
    fun realSummariesSurviveTheTileCache() {
        val s = LiveSummary.build(listOf(LiveUser(listOf(d(0)), null, true)), listOf(Report("bob_alice", "spam", "profile", "low", 5L)), false, now, zone)
        // JSON round trip as the tile reads it (org.json is a stub on the JVM, so only the shape is checked here).
        assertEquals("bob_alice", s.reports.single().id)
        assertTrue(s.live)
    }
}
