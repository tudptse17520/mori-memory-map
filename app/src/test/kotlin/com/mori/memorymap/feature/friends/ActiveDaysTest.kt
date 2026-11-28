package com.mori.memorymap.feature.friends

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActiveDaysTest {
    @Test
    fun firstDayStartsTheList() {
        assertEquals(listOf("2026-11-14"), ActiveDays.next(null, "2026-11-14"))
    }

    @Test
    fun sameDayWritesNothing() {
        assertNull(ActiveDays.next(listOf("2026-11-13", "2026-11-14"), "2026-11-14"))
    }

    @Test
    fun daysStaySortedAndUnique() {
        assertEquals(listOf("2026-11-01", "2026-11-12", "2026-11-14"), ActiveDays.next(listOf("2026-11-12", "2026-11-01", "2026-11-12"), "2026-11-14"))
    }

    @Test
    fun onlyTheLatestDaysAreKept() {
        val old = (1..40).map { "2026-10-%02d".format(it.coerceAtMost(31)) }.distinct() + (1..10).map { "2026-11-%02d".format(it) }
        val next = ActiveDays.next(old, "2026-11-14")!!
        assertEquals(ActiveDays.KEEP, next.size)
        assertEquals("2026-11-14", next.last())
        assertEquals(next.sorted(), next)
    }

    @Test
    fun anythingThatIsNotADateIsDropped() {
        assertEquals(listOf("2026-11-14"), ActiveDays.next(listOf("hello", "2026-1-1", ""), "2026-11-14"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun todayMustBeADate() {
        ActiveDays.next(null, "14/11/2026")
    }

    @Test
    fun theLastWrittenDayIsKeptPerAccount() {
        // UI21: one key for the whole phone skipped a second account signed in the same day.
        org.junit.Assert.assertNotEquals(ActiveDays.lastKey("uidA"), ActiveDays.lastKey("uidB"))
        assertEquals(ActiveDays.lastKey("uidA"), ActiveDays.lastKey("uidA"))
    }
}
