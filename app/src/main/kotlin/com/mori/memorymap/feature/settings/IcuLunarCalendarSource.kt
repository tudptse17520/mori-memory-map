package com.mori.memorymap.feature.settings

import android.icu.util.Calendar
import android.icu.util.ChineseCalendar
import android.icu.util.TimeZone
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Platform ICU only (API 24+, Mori minSdk 26). No downloaded calendar or remote date service. */
class IcuLunarCalendarSource : LunarCalendarSource {
    override fun day(date: LocalDate, zone: ZoneId): LunarDay {
        val calendar = ChineseCalendar(TimeZone.getTimeZone(zone.id), Locale.ROOT)
        // Noon avoids local midnight DST gaps/overlaps; the resolver already picked the user's local civil date.
        calendar.timeInMillis = date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        return LunarDay(calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH),
            calendar.get(Calendar.IS_LEAP_MONTH) == 1)
    }
}
