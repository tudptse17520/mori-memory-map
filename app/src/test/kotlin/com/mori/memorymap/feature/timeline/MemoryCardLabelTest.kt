package com.mori.memorymap.feature.timeline

import org.junit.Assert.assertEquals
import org.junit.Test

/** UI13 B1: a memory card announces its own name (title, then the date / place line), never an empty stop. */
class MemoryCardLabelTest {
    @Test
    fun theLabelIsTheTitleThenTheLine() {
        assertEquals("Biển buổi sáng, 22 Thg 9 · 13:43 · Thủ Đức", memoryCardLabel("Biển buổi sáng", "22 Thg 9 · 13:43 · Thủ Đức"))
    }

    @Test
    fun anUntitledMemoryStillHasALabel() {
        assertEquals("Ký ức chưa đặt tên, 22 Thg 9 · 13:43", memoryCardLabel("Ký ức chưa đặt tên", "22 Thg 9 · 13:43"))
    }
}
