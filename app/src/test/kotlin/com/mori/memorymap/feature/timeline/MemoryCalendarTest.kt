package com.mori.memorymap.feature.timeline

import com.mori.memorymap.feature.memory.Memory
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class MemoryCalendarTest {
    @Test fun mondayFirstCalendarNeverLosesLeadingOrTrailingDays() {
        val month = YearMonth.of(2026, 11)
        val cells = calendarCells(month)
        assertEquals(0, cells.size % 7)
        assertEquals(6, cells.takeWhile { it == null }.size)
        assertEquals((1..30).toList(), cells.filterNotNull().map { it.dayOfMonth })
    }
    @Test fun leapDayIsIncludedOnlyInLeapYears() {
        assertEquals(29, calendarCells(YearMonth.of(2024, 2)).count { it != null })
        assertEquals(28, calendarCells(YearMonth.of(2025, 2)).count { it != null })
        assertTrue(calendarCells(YearMonth.of(2028, 2)).contains(LocalDate.of(2028, 2, 29)))
    }
    @Test fun recordsFollowTheLocalDateAndStayInTheRequestedMonth() {
        val memory = Memory("test", Instant.parse("2026-10-31T18:30:00Z").toEpochMilli(), "test.jpg")
        assertTrue(datedMemories(listOf(memory), YearMonth.of(2026, 10), ZoneId.of("Asia/Ho_Chi_Minh")).isEmpty())
        assertEquals(listOf(memory), datedMemories(listOf(memory), YearMonth.of(2026, 11), ZoneId.of("Asia/Ho_Chi_Minh"))[LocalDate.of(2026, 11, 1)])
    }
}
