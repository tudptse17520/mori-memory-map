package com.mori.memorymap.feature.memory

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** Audit B9 (owner 2026-11-18): dates follow the phone's language like the rest of the screen. */
class DateLanguageTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val at = LocalDateTime.of(2026, 10, 4, 20, 42).atZone(zone).toInstant().toEpochMilli()
    private val sameDay = LocalDate.of(2026, 10, 4)
    private val later = LocalDate.of(2026, 11, 18)
    private val vi = Locale("vi", "VN")

    @Test
    fun vietnameseStaysAsFigmaWritesIt() {
        assertEquals("Hôm nay", formatCaptureDay(at, zone = zone, today = sameDay, locale = vi))
        assertEquals("Hôm nay · 04 Thg 10, 2026", formatCaptureDay(at, true, zone, sameDay, vi))
        assertEquals("04 Thg 10, 2026", formatCaptureDay(at, true, zone, later, vi))
        assertEquals("04 Thg 10", formatTimelineDay(at, zone, vi))
    }

    @Test
    fun englishPhonesReadEnglishDates() {
        assertEquals("Today", formatCaptureDay(at, zone = zone, today = sameDay, locale = Locale.US))
        assertEquals("Today · Oct 4, 2026", formatCaptureDay(at, true, zone, sameDay, Locale.UK))
        assertEquals("Oct 4, 2026", formatCaptureDay(at, true, zone, later, Locale.US))
        assertEquals("Oct 4", formatTimelineDay(at, zone, Locale.US))
    }

    @Test
    fun otherLanguagesShowTheVietnameseStringsSoDatesStayVietnameseToo() {
        // Only values/ (Vietnamese) and values-en exist: a French phone reads the Vietnamese copy.
        assertEquals("04 Thg 10", formatTimelineDay(at, zone, Locale.FRANCE))
    }
}
