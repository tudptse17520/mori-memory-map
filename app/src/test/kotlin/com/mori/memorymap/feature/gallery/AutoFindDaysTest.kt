package com.mori.memorymap.feature.gallery

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Owner 2026-11-16, "Tự động tìm ký ức": suggest recent days of photos that are not memories yet; never twice. */
class AutoFindDaysTest {
    private val today = LocalDate.of(2026, 11, 16)
    private fun photos(day: LocalDate, n: Int) = List(n) { day }

    @Test
    fun suggestsRecentDaysWithEnoughPhotosNewestFirst() {
        val days = photos(today, 3) + photos(today.minusDays(1), 5) + photos(today.minusDays(2), 2)
        assertEquals(listOf(today, today.minusDays(1)), autoFindDays(days, emptySet(), today, emptySet()))
    }

    @Test
    fun skipsDaysWithAMemoryAlreadySuggestedOrTooOld() {
        val days = photos(today, 4) + photos(today.minusDays(1), 4) + photos(today.minusDays(3), 9) + photos(today.plusDays(1), 4)
        assertEquals(emptyList<LocalDate>(),
            autoFindDays(days, memoryDays = setOf(today), today = today, alreadyNotified = setOf(today.minusDays(1))))
    }
}
