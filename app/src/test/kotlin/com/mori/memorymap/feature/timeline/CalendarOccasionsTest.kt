package com.mori.memorymap.feature.timeline

import com.mori.memorymap.R
import com.mori.memorymap.feature.control.AppControl
import com.mori.memorymap.feature.settings.LunarCalendarSource
import com.mori.memorymap.feature.settings.LunarDay
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarOccasionsTest {
    private val ordinaryMoon = LunarCalendarSource { _, _ -> LunarDay(9, 20) }

    @Test
    fun observesNewPaidHolidaysFromTheirEffectiveYears() {
        fun events(year: Int, month: Int, day: Int) =
            calendarOccasions(YearMonth.of(year, month), ordinaryMoon)[LocalDate.of(year, month, day)].orEmpty()

        assertTrue(events(2025, 11, 24).isEmpty())
        assertEquals(CalendarOccasionKind.Holiday, events(2026, 11, 24).single().kind)
        assertEquals(CalendarOccasionKind.Vietnam, events(2026, 7, 27).single().kind)
        assertEquals(CalendarOccasionKind.Holiday, events(2027, 7, 27).single().kind)
    }

    @Test
    fun lunarDatesUseVietnamTimeAndDoNotRepeatInLeapMonths() {
        val date = LocalDate.of(2037, 9, 12)
        val month = YearMonth.from(date)
        val moon = LunarCalendarSource { day, zone ->
            assertEquals("Asia/Ho_Chi_Minh", zone.id)
            LunarDay(8, 15, leapMonth = day != date)
        }
        val days = calendarOccasions(month, moon)
        assertEquals(R.string.occasion_vn_mid_autumn, days.getValue(date).single().title)
        assertEquals(1, days.values.flatten().count { it.title == R.string.occasion_vn_mid_autumn })
    }

    @Test
    fun localAndInternationalDatesCanShareTheSameDayAndLiveUpdatesAreValidated() {
        val month = YearMonth.of(2026, 11)
        val date = month.atDay(20)
        val kind = CalendarOccasionKind.PublicSchedule
        val entry = mapOf("vi" to "Lịch mới", "en" to "Updated schedule", "kind" to kind.name)
        val published = AppControl.parse(mapOf("calendarOccasions" to mapOf(
            date.toString() to entry,
            "2026-11-31" to entry,
            "2026-11-19" to entry.plus("en" to " "),
            "2026-11-18" to entry.plus("kind" to "unrecognised"),
        ))).calendarOccasions
        val events = calendarOccasions(month, ordinaryMoon, published).getValue(date)
        assertEquals(date, published.single().date)
        assertEquals(listOf(kind, CalendarOccasionKind.Vietnam, CalendarOccasionKind.World), events.map { it.kind })
        assertEquals("Lịch mới", events.first().published?.vi)
    }
}
