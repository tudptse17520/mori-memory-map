package com.mori.memorymap.feature.streak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Owner 2026-11-16: one recovery per milestone; yesterday can be restored today only. */
class StreakRecoveryTest {
    private val today = LocalDate.of(2026, 11, 16)
    private fun run(from: LocalDate, days: Int) = (0 until days).map { from.plusDays(it.toLong()) }.toSet()

    @Test
    fun aMissedYesterdayCanBeRestoredWithAnEarnedRecovery() {
        // A 7-day run ending the day before yesterday: milestones 3 and 7 → 2 recoveries.
        val counted = run(today.minusDays(8), 7)
        val r = streakRecovery(counted, emptySet(), today)
        assertEquals(2, r.earned)
        assertEquals(today.minusDays(1), r.missedDay)
        assertTrue(r.canRecover)
    }

    @Test
    fun noRecoveryWithoutAMilestoneOrWhenTooLate() {
        val short = run(today.minusDays(3), 2) // 2 days: no milestone
        assertFalse(streakRecovery(short, emptySet(), today).canRecover)
        // Missed two days ago: more than 24 hours, nothing to restore.
        val older = run(today.minusDays(10), 7)
        assertNull(streakRecovery(older, emptySet(), today).missedDay)
        // Yesterday was done: nothing missed.
        assertNull(streakRecovery(run(today.minusDays(5), 5), emptySet(), today).missedDay)
    }

    @Test
    fun aRestoredDayUsesOneAndJoinsTheRun() {
        val counted = run(today.minusDays(8), 7) + today.minusDays(1)
        val r = streakRecovery(counted, setOf(today.minusDays(1)), today)
        assertEquals(1, r.used)
        assertNull(r.missedDay)
        assertEquals(8, photoStreakSummary(counted, today).current)
    }
}
