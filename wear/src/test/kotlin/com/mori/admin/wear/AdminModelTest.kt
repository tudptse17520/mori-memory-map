package com.mori.admin.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminModelTest {
    @Test
    fun addressGetsTheDefaultPortAndLosesTheScheme() {
        assertEquals("192.168.1.5:5180", normalizeAddress("192.168.1.5"))
        assertEquals("192.168.1.5:5180", normalizeAddress(" http://192.168.1.5:5180/ "))
        assertEquals("10.0.2.2:8080", normalizeAddress("10.0.2.2:8080"))
        assertEquals("laptop.local:5180", normalizeAddress("Laptop.local"))
    }

    @Test
    fun addressRejectsAnythingThatIsNotAHostAndPort() {
        assertNull(normalizeAddress(""))
        assertNull(normalizeAddress("https://192.168.1.5"))
        assertNull(normalizeAddress("192.168.1.5/api"))
        assertNull(normalizeAddress("192.168.1.5:99999"))
        assertNull(normalizeAddress("192.168.1.5:abc"))
        assertNull(normalizeAddress("a b"))
        assertNull(normalizeAddress("user@host"))
        assertNull(normalizeAddress("ﬁ.local"))
    }

    @Test
    fun accessCodeIsSixDigits() {
        assertTrue(isAccessCode("012345"))
        assertFalse(isAccessCode("12345"))
        assertFalse(isAccessCode("1234567"))
        assertFalse(isAccessCode("12a456"))
    }

    @Test
    fun moneyIsShortForTheWatch() {
        assertEquals("1,13 tr", shortVnd(1_127_667, vietnamese = true))
        assertEquals("1.13M", shortVnd(1_127_667, vietnamese = false))
        assertEquals("39k", shortVnd(39_000, vietnamese = true))
        assertEquals("349K", shortVnd(349_000, vietnamese = false))
        assertEquals("12,5 tr", shortVnd(12_500_000, vietnamese = true))
        assertEquals("900 đ", shortVnd(900, vietnamese = true))
        assertEquals("100k", shortVnd(100_000, vietnamese = true))
        assertEquals("2 tr", shortVnd(2_000_000, vietnamese = true))
    }

    @Test
    fun numbersAreGroupedForTheReader() {
        assertEquals("12.345", groupedNumber(12_345, vietnamese = true))
        assertEquals("12,345", groupedNumber(12_345, vietnamese = false))
        assertEquals("108", groupedNumber(108, vietnamese = true))
    }

    @Test
    fun ageIsInWholeUnits() {
        val now = 10L * 24 * 3_600_000
        assertEquals(Age.Now, ageOf(now - 30_000, now))
        assertEquals(Age.Minutes(5), ageOf(now - 5 * 60_000, now))
        assertEquals(Age.Hours(3), ageOf(now - 3 * 3_600_000 - 1, now))
        assertEquals(Age.Days(2), ageOf(now - 2 * 24 * 3_600_000, now))
        assertEquals(Age.Now, ageOf(now + 60_000, now))
    }

    @Test
    fun goalFractionStaysInsideTheRing() {
        val base = Summary(0, 0.0, 0, 0, 0, 0.0, 0, 300, 260, emptyList(), emptyList(), emptyList(), false, 0)
        assertEquals(1f, base.goalFraction)
        assertEquals(0f, base.copy(goalTarget = 0).goalFraction)
        assertEquals(0.5f, base.copy(goalValue = 130).goalFraction)
    }
}
