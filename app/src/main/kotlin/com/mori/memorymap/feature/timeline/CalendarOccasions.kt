package com.mori.memorymap.feature.timeline

import androidx.annotation.StringRes
import com.mori.memorymap.R
import com.mori.memorymap.feature.settings.LunarCalendarSource
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import java.time.ZoneId

enum class CalendarOccasionKind(@StringRes val label: Int) {
    Holiday(R.string.calendar_kind_holiday),
    PublicSchedule(R.string.calendar_kind_schedule),
    Vietnam(R.string.calendar_kind_vietnam),
    World(R.string.calendar_kind_world),
}

data class CalendarOccasion(
    val kind: CalendarOccasionKind,
    @StringRes val title: Int,
    val published: PublishedCalendarOccasion? = null,
)

/** Verified additions published to the existing Mori app configuration. */
data class PublishedCalendarOccasion(val date: LocalDate, val vi: String, val en: String, val kind: CalendarOccasionKind) {
    companion object {
        fun parse(value: Any?): List<PublishedCalendarOccasion> =
            (value as? Map<*, *>)?.entries?.take(400)?.mapNotNull { (key, value) ->
                val date = (key as? String)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    ?.takeIf { it.year in 2000..2200 } ?: return@mapNotNull null
                val entry = value as? Map<*, *> ?: return@mapNotNull null
                val vi = (entry["vi"] as? String)?.trim()?.takeIf { it.length in 1..120 && it.none(Char::isISOControl) }
                    ?: return@mapNotNull null
                val en = (entry["en"] as? String)?.trim()?.takeIf { it.length in 1..120 && it.none(Char::isISOControl) }
                    ?: return@mapNotNull null
                val kind = CalendarOccasionKind.entries.firstOrNull { it.name == entry["kind"] }
                    ?: return@mapNotNull null
                PublishedCalendarOccasion(date, vi, en, kind)
            }.orEmpty().sortedBy { it.date }
    }
}

private data class OccasionRule(val month: Int, val day: Int, @StringRes val title: Int)
private val localObservances = listOf(
    OccasionRule(2, 3, R.string.occasion_vn_party), OccasionRule(2, 27, R.string.occasion_vn_doctors),
    OccasionRule(3, 26, R.string.occasion_vn_youth), OccasionRule(5, 7, R.string.occasion_vn_dienbien),
    OccasionRule(5, 19, R.string.occasion_vn_hcm), OccasionRule(6, 21, R.string.occasion_vn_press),
    OccasionRule(6, 28, R.string.occasion_vn_family), OccasionRule(8, 19, R.string.occasion_vn_august),
    OccasionRule(10, 10, R.string.occasion_vn_capital), OccasionRule(10, 20, R.string.occasion_vn_women),
    OccasionRule(11, 20, R.string.occasion_vn_teachers), OccasionRule(12, 22, R.string.occasion_vn_army),
)
private val lunarObservances = listOf(
    OccasionRule(1, 15, R.string.occasion_vn_lantern), OccasionRule(3, 3, R.string.occasion_vn_han_thuc),
    OccasionRule(4, 15, R.string.occasion_vn_vesak), OccasionRule(5, 5, R.string.occasion_vn_doan_ngo),
    OccasionRule(7, 15, R.string.occasion_vn_vu_lan), OccasionRule(8, 15, R.string.occasion_vn_mid_autumn),
    OccasionRule(12, 23, R.string.occasion_vn_kitchen),
)
private val internationalObservances = listOf(
    OccasionRule(1, 24, R.string.occasion_world_education), OccasionRule(2, 14, R.string.occasion_world_valentine),
    OccasionRule(2, 21, R.string.occasion_world_language), OccasionRule(3, 8, R.string.occasion_world_women),
    OccasionRule(3, 20, R.string.occasion_world_happiness), OccasionRule(3, 22, R.string.occasion_world_water),
    OccasionRule(4, 7, R.string.occasion_world_health), OccasionRule(4, 22, R.string.occasion_world_earth),
    OccasionRule(4, 23, R.string.occasion_world_books), OccasionRule(5, 15, R.string.occasion_world_families),
    OccasionRule(5, 20, R.string.occasion_world_bees), OccasionRule(5, 22, R.string.occasion_world_biodiversity),
    OccasionRule(6, 1, R.string.occasion_world_child_june), OccasionRule(6, 5, R.string.occasion_world_environment),
    OccasionRule(6, 8, R.string.occasion_world_oceans), OccasionRule(6, 21, R.string.occasion_world_yoga),
    OccasionRule(7, 11, R.string.occasion_world_population), OccasionRule(7, 30, R.string.occasion_world_friendship),
    OccasionRule(8, 12, R.string.occasion_world_youth), OccasionRule(8, 19, R.string.occasion_world_humanitarian),
    OccasionRule(9, 8, R.string.occasion_world_literacy), OccasionRule(9, 21, R.string.occasion_world_peace),
    OccasionRule(10, 1, R.string.occasion_world_older), OccasionRule(10, 5, R.string.occasion_world_teachers),
    OccasionRule(10, 10, R.string.occasion_world_mental), OccasionRule(10, 16, R.string.occasion_world_food),
    OccasionRule(10, 31, R.string.occasion_world_halloween), OccasionRule(11, 14, R.string.occasion_world_diabetes),
    OccasionRule(11, 20, R.string.occasion_world_children), OccasionRule(12, 3, R.string.occasion_world_disability),
    OccasionRule(12, 10, R.string.occasion_world_rights), OccasionRule(12, 25, R.string.occasion_world_christmas),
)

private val vietnamZone = ZoneId.of("Asia/Ho_Chi_Minh")
private val publicSchedules = listOf(
    Triple(LocalDate.of(2026, 2, 14), LocalDate.of(2026, 2, 22), R.string.occasion_vn_tet_break),
    Triple(LocalDate.of(2026, 8, 29), LocalDate.of(2026, 9, 2), R.string.occasion_vn_national_break),
    Triple(LocalDate.of(2027, 2, 4), LocalDate.of(2027, 2, 10), R.string.occasion_vn_tet_break),
    Triple(LocalDate.of(2027, 9, 2), LocalDate.of(2027, 9, 5), R.string.occasion_vn_national_break),
)

internal fun calendarOccasions(month: YearMonth, lunar: LunarCalendarSource,
    published: List<PublishedCalendarOccasion> = emptyList()): Map<LocalDate, List<CalendarOccasion>> {
    val updates = published.filter { YearMonth.from(it.date) == month }.associateBy { it.date }
    return buildMap {
        for (number in 1..month.lengthOfMonth()) {
            val date = month.atDay(number)
            val moon = lunar.day(date, vietnamZone)
            val occasions = buildList {
                fun add(kind: CalendarOccasionKind, @StringRes title: Int) {
                    add(CalendarOccasion(kind, title))
                }
                val holiday = when (MonthDay.from(date)) {
                    MonthDay.of(1, 1) -> R.string.occasion_new_year
                    MonthDay.of(4, 30) -> R.string.occasion_vn_reunification
                    MonthDay.of(5, 1) -> R.string.occasion_labour
                    MonthDay.of(9, 2) -> R.string.occasion_vn_national
                    MonthDay.of(11, 24) -> R.string.occasion_vn_culture.takeIf { date.year >= 2026 }
                    else -> null
                }
                holiday?.let { add(CalendarOccasionKind.Holiday, it) }
                if (!moon.leapMonth) {
                    if (moon.month == 1 && moon.day == 1) add(CalendarOccasionKind.Holiday, R.string.occasion_vn_tet)
                    if (moon.month == 3 && moon.day == 10) add(CalendarOccasionKind.Holiday, R.string.occasion_vn_hung)
                    lunarObservances.filter { it.month == moon.month && it.day == moon.day }
                        .forEach { add(CalendarOccasionKind.Vietnam, it.title) }
                }
                if (date.monthValue == 7 && number == 27) {
                    add(if (date.year >= 2027) CalendarOccasionKind.Holiday else CalendarOccasionKind.Vietnam,
                        R.string.occasion_vn_gratitude)
                }
                val update = updates[date]
                if (update?.kind != CalendarOccasionKind.PublicSchedule) {
                    publicSchedules.firstOrNull { (start, end, _) -> date in start..end }
                        ?.let { add(CalendarOccasionKind.PublicSchedule, it.third) }
                }
                localObservances.filter { it.month == month.monthValue && it.day == number }
                    .forEach { add(CalendarOccasionKind.Vietnam, it.title) }
                internationalObservances.filter { it.month == month.monthValue && it.day == number }
                    .forEach { add(CalendarOccasionKind.World, it.title) }
                update?.let { add(CalendarOccasion(it.kind, 0, it)) }
            }
            if (occasions.isNotEmpty()) put(date, occasions.sortedBy { it.kind.ordinal })
        }
    }
}
