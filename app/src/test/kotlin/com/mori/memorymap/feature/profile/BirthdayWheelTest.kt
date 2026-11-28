package com.mori.memorymap.feature.profile

import com.mori.memorymap.designsystem.wheelCentre
import com.mori.memorymap.feature.friends.birthdayForFriends
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 2026-11-16: the birthday picked by wheels, and what friends may see of it. */
class BirthdayWheelTest {
    @Test
    fun theDayWheelFollowsTheMonthAndLeapYears() {
        assertEquals(31, daysIn(1, 2006))
        assertEquals(30, daysIn(11, 2006))
        assertEquals(28, daysIn(2, 2006))
        assertEquals(29, daysIn(2, 2024))
        assertEquals(28, daysIn(2, 1900)) // not a leap year
        assertEquals(29, daysIn(2, 2000))
        assertEquals(31, daysIn(0, 2006)) // no month yet
    }

    @Test
    fun friendsGetDayAndMonthOnlyNeverTheYear() {
        assertEquals("11-12", birthdayForFriends(12, 11))
        assertEquals("02-29", birthdayForFriends(29, 2))
        assertEquals("01-05", birthdayForFriends(5, 1))
        assertNull(birthdayForFriends(0, 11))
        assertNull(birthdayForFriends(12, 13))
    }

    @Test
    fun theItemOnTheCentreLine() {
        // 44 px items: past half an item, the next one is on the line.
        assertEquals(3, wheelCentre(3, 10, 44, 31))
        assertEquals(4, wheelCentre(3, 22, 44, 31))
        assertEquals(30, wheelCentre(30, 40, 44, 31)) // never past the last
        assertEquals(0, wheelCentre(0, 0, 44, 0))
    }
}
