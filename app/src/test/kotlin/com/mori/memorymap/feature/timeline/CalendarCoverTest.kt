package com.mori.memorymap.feature.timeline

import com.mori.memorymap.feature.memory.Memory
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** Owner 2026-12-03: the calendar cover plays the month's memories, newest day first. */
class CalendarCoverTest {
    @Test
    fun theCoverShowsTheNewestDaysFirstUpToEight() {
        val days = (1..12).associate { d -> LocalDate.of(2026, 12, d) to listOf(Memory("m$d", d * 1000L, "m$d.jpg")) }
        val shown = coverMemories(days)
        assertEquals(8, shown.size)
        assertEquals(listOf("m12", "m11", "m10"), shown.take(3).map { it.id })
        assertEquals(emptyList<Memory>(), coverMemories(emptyMap()))
    }
}
