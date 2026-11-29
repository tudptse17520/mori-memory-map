package com.mori.memorymap.feature.settings

import androidx.compose.runtime.Immutable
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Offline calendar themes, also used by the owner-authorized automatic launcher badges. No account or network. */
enum class HolidayTheme {
    None, NewYear, Valentine, WomensDay, HungKings, Reunification, NationalDay,
    MidAutumn, VietnameseWomensDay, Halloween, TeachersDay, Christmas, Tet,
}

@Immutable
data class LunarDay(val month: Int, val day: Int, val leapMonth: Boolean = false)

fun interface LunarCalendarSource {
    fun day(date: LocalDate, zone: ZoneId): LunarDay
}

/** The clock and lunar conversion are injected so automatic date/zone rules are testable without Android. */
class HolidayThemeResolver(
    private val lunar: LunarCalendarSource,
    private val clock: Clock = Clock.systemUTC(),
) {
    fun current(zone: ZoneId, locale: Locale): HolidayTheme = resolve(clock.instant(), zone, locale)

    fun resolve(instant: Instant, zone: ZoneId, locale: Locale): HolidayTheme {
        val date = instant.atZone(zone).toLocalDate()
        return holidayOn(date, lunar.day(date, zone), locale)
    }
}

/**
 * Tet wins overlaps with solar occasions. Lunar leap months do not repeat festivals. The UI language changes labels,
 * not festival dates: an English-speaking Mori user still sees the same Vietnamese calendar of occasions.
 */
@Suppress("UNUSED_PARAMETER")
fun holidayOn(date: LocalDate, lunar: LunarDay, locale: Locale): HolidayTheme {
    val month = date.monthValue
    val day = date.dayOfMonth
    if (!lunar.leapMonth && ((lunar.month == 12 && lunar.day in 23..30) || (lunar.month == 1 && lunar.day in 1..10))) {
        return HolidayTheme.Tet
    }
    return when {
        month == 1 && day == 1 -> HolidayTheme.NewYear
        month == 2 && day == 14 -> HolidayTheme.Valentine
        month == 3 && day == 8 -> HolidayTheme.WomensDay
        !lunar.leapMonth && lunar.month == 3 && lunar.day == 10 -> HolidayTheme.HungKings
        (month == 4 && day == 30) || (month == 5 && day == 1) -> HolidayTheme.Reunification
        (month == 8 && day == 31) || (month == 9 && day in 1..3) -> HolidayTheme.NationalDay
        !lunar.leapMonth && lunar.month == 8 && lunar.day == 15 -> HolidayTheme.MidAutumn
        month == 10 && day == 20 -> HolidayTheme.VietnameseWomensDay
        month == 10 && day == 31 -> HolidayTheme.Halloween
        month == 11 && day == 20 -> HolidayTheme.TeachersDay
        month == 12 && day in 15..26 -> HolidayTheme.Christmas
        else -> HolidayTheme.None
    }
}
