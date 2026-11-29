package com.mori.memorymap.feature.settings

import java.time.*
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class HolidayThemeSchedulerTest {
    private class MovingClock(var time: Instant) : Clock() {
        override fun instant(): Instant = time
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId): Clock = Clock.fixed(time, zone)
    }

    @Test fun theThemeStartsAndEndsWithoutAnyUserAction() {
        val clock = MovingClock(Instant.parse("2026-12-14T23:59:59Z"))
        val scheduler = HolidayThemeScheduler(HolidayThemeResolver(LunarCalendarSource { _, _ -> LunarDay(5, 12) }, clock),
            { ZoneId.of("UTC") }, { Locale.ENGLISH })
        scheduler.refresh(); assertEquals(HolidayTheme.None, scheduler.theme.value)
        clock.time = Instant.parse("2026-12-15T00:00:00Z")
        scheduler.refresh(); assertEquals(HolidayTheme.Christmas, scheduler.theme.value)
        clock.time = Instant.parse("2026-12-26T23:59:59Z")
        scheduler.refresh(); assertEquals(HolidayTheme.Christmas, scheduler.theme.value)
        clock.time = Instant.parse("2026-12-27T00:00:00Z")
        scheduler.refresh(); assertEquals(HolidayTheme.None, scheduler.theme.value)
    }

    @Test fun aTimezoneChangeReevaluatesTheCivilDateWithoutChangingTheInstant() {
        var zone = ZoneId.of("Asia/Ho_Chi_Minh")
        val resolver = HolidayThemeResolver(LunarCalendarSource { _, _ -> LunarDay(5, 12) },
            Clock.fixed(Instant.parse("2026-12-14T18:30:00Z"), ZoneId.of("UTC")))
        val scheduler = HolidayThemeScheduler(resolver, { zone })
        scheduler.refresh(); assertEquals(HolidayTheme.Christmas, scheduler.theme.value)
        zone = ZoneId.of("UTC")
        scheduler.refresh(); assertEquals(HolidayTheme.None, scheduler.theme.value)
    }

    @Test fun lunarOccasionsAreRecomputedAndDoNotRemainAfterTheirWindow() {
        var lunar = LunarDay(12, 23)
        val scheduler = HolidayThemeScheduler(HolidayThemeResolver(LunarCalendarSource { _, _ -> lunar },
            Clock.fixed(Instant.parse("2026-02-01T12:00:00Z"), ZoneId.of("UTC"))))
        scheduler.refresh(); assertEquals(HolidayTheme.Tet, scheduler.theme.value)
        lunar = LunarDay(1, 10)
        scheduler.refresh(); assertEquals(HolidayTheme.Tet, scheduler.theme.value)
        lunar = LunarDay(1, 11)
        scheduler.refresh(); assertEquals(HolidayTheme.None, scheduler.theme.value)
    }
}
