package com.mori.memorymap.feature.profile

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BirthdayCelebrationTest {
    @Test
    fun `the birthday is the day and month, whatever the year`() {
        val b = Birthday(12, 11, 1998)
        assertTrue(isBirthdayToday(b, LocalDate.of(2026, 11, 12)))
        assertFalse(isBirthdayToday(b, LocalDate.of(2026, 11, 13)))
        assertFalse(isBirthdayToday(null, LocalDate.of(2026, 11, 12)))
    }

    @Test
    fun `the 29th of February is celebrated on the 28th in other years`() {
        val leap = Birthday(29, 2, 2000)
        assertTrue(isBirthdayToday(leap, LocalDate.of(2027, 2, 28)))
        assertFalse(isBirthdayToday(leap, LocalDate.of(2028, 2, 28)))
        assertTrue(isBirthdayToday(leap, LocalDate.of(2028, 2, 29)))
    }

    @Test
    fun `once a year`() {
        val b = Birthday(12, 11, 1998)
        val day = LocalDate.of(2026, 11, 12)
        assertTrue(shouldCelebrateBirthday(b, day, null))
        assertTrue(shouldCelebrateBirthday(b, day, 2025))
        assertFalse(shouldCelebrateBirthday(b, day, 2026))
    }

    @Test
    fun `the age only from a sensible year`() {
        assertEquals(28, ageTurned(Birthday(12, 11, 1998), LocalDate.of(2026, 11, 12)))
        assertNull(ageTurned(Birthday(12, 11, 2026), LocalDate.of(2026, 11, 12)))
        assertNull(ageTurned(null, LocalDate.of(2026, 11, 12)))
    }

    @Test
    fun `balloons rise from below the screen and leave above it`() {
        val start = balloonAt(0, 0f, 1000f, 2000f, 3f)
        assertNotNull(start)
        assertTrue("starts below the bottom", start!!.y > 2000f)
        val later = balloonAt(0, 6f, 1000f, 2000f, 3f)!!
        assertTrue("rises", later.y < start.y)
        assertNull("gone above the top in the end", balloonAt(0, 60f, 1000f, 2000f, 3f))
    }
}
