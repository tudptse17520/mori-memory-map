package com.mori.memorymap.feature.settings

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class HolidayThemeTest {
    private val ordinaryLunar = LunarDay(5, 12)
    private fun solar(date: String, locale: Locale = Locale.forLanguageTag("vi-VN")) =
        holidayOn(LocalDate.parse(date), ordinaryLunar, locale)

    @Test fun allSingleSolarDaysHaveExactBoundariesInBothLanguages() {
        val cases = mapOf("2026-01-01" to HolidayTheme.NewYear, "2026-02-14" to HolidayTheme.Valentine,
            "2026-03-08" to HolidayTheme.WomensDay, "2026-10-20" to HolidayTheme.VietnameseWomensDay,
            "2026-10-31" to HolidayTheme.Halloween, "2026-11-20" to HolidayTheme.TeachersDay)
        for ((date, theme) in cases) {
            assertEquals(date, theme, solar(date))
            assertEquals(date, theme, solar(date, Locale.ENGLISH))
            val day = LocalDate.parse(date)
            assertEquals(HolidayTheme.None, solar(day.minusDays(1).toString()))
            assertEquals(HolidayTheme.None, solar(day.plusDays(1).toString()))
        }
    }

    @Test fun solarWindowsIncludeBothEndsAndStopImmediatelyOutside() {
        for (date in listOf("2026-04-30", "2026-05-01")) assertEquals(HolidayTheme.Reunification, solar(date))
        for (date in listOf("2026-04-29", "2026-05-02")) assertEquals(HolidayTheme.None, solar(date))
        for (date in listOf("2026-08-31", "2026-09-01", "2026-09-02", "2026-09-03")) {
            assertEquals(HolidayTheme.NationalDay, solar(date))
        }
        for (date in listOf("2026-08-30", "2026-09-04")) assertEquals(HolidayTheme.None, solar(date))
        for (day in 15..26) assertEquals(HolidayTheme.Christmas, solar("2026-12-$day"))
        for (date in listOf("2026-12-14", "2026-12-27", "2026-12-31")) assertEquals(HolidayTheme.None, solar(date))
    }

    @Test fun lunarFestivalsDoNotRepeatInLeapMonthsOrAdjacentDays() {
        val date = LocalDate.of(2026, 6, 10)
        for ((month, day, theme) in listOf(Triple(3, 10, HolidayTheme.HungKings), Triple(8, 15, HolidayTheme.MidAutumn))) {
            assertEquals(theme, holidayOn(date, LunarDay(month, day), Locale.ROOT))
            for (nearby in listOf(day - 1, day + 1)) assertEquals(HolidayTheme.None, holidayOn(date, LunarDay(month, nearby), Locale.ROOT))
            assertEquals(HolidayTheme.None, holidayOn(date, LunarDay(month, day, true), Locale.ROOT))
        }
    }

    @Test fun tetCrossesLunarYearAndHandlesBoth29And30DayMonths() {
        val date = LocalDate.of(2026, 2, 1)
        for (day in 23..30) assertEquals(HolidayTheme.Tet, holidayOn(date, LunarDay(12, day), Locale.ROOT))
        for (day in 1..10) assertEquals(HolidayTheme.Tet, holidayOn(date, LunarDay(1, day), Locale.ROOT))
        for (lunar in listOf(LunarDay(12, 22), LunarDay(1, 11), LunarDay(12, 23, true), LunarDay(1, 1, true))) {
            assertEquals(HolidayTheme.None, holidayOn(date, lunar, Locale.ROOT))
        }
    }

    @Test fun tetHasPriorityWhenItsWindowOverlapsASolarOccasion() {
        assertEquals(HolidayTheme.Tet, holidayOn(LocalDate.of(2026, 2, 14), LunarDay(12, 27), Locale.ENGLISH))
        assertEquals(HolidayTheme.Tet, holidayOn(LocalDate.of(2026, 1, 1), LunarDay(1, 1), Locale.ROOT))
    }

    @Test fun injectedClockAndZoneSelectTheLocalCivilDate() {
        val instant = Instant.parse("2026-12-14T18:30:00Z")
        var dateSeen: LocalDate? = null
        val source = LunarCalendarSource { date, _ -> dateSeen = date; ordinaryLunar }
        val resolver = HolidayThemeResolver(source, Clock.fixed(instant, ZoneId.of("UTC")))
        assertEquals(HolidayTheme.Christmas, resolver.current(ZoneId.of("Asia/Ho_Chi_Minh"), Locale.ENGLISH))
        assertEquals(LocalDate.of(2026, 12, 15), dateSeen)
        assertEquals(HolidayTheme.None, resolver.current(ZoneId.of("UTC"), Locale.ENGLISH))
        assertEquals(LocalDate.of(2026, 12, 14), dateSeen)
    }

    @Test fun gregorianLeapDayAndYearBoundariesRemainOrdinaryOutsideWindows() {
        for (date in listOf("2024-02-29", "2028-02-29", "2025-12-31", "2026-01-02")) {
            assertEquals(HolidayTheme.None, solar(date))
        }
    }
}
