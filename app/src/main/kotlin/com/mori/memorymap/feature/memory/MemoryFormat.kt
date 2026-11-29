package com.mori.memorymap.feature.memory

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Display-only approximation (about 100 m); never changes stored coordinates. */
internal fun roundedMemoryLocation(location: MemoryLocation): String =
    String.format(Locale.ROOT, "%.3f, %.3f", location.latitude, location.longitude) +
        (location.accuracyMeters?.let { String.format(Locale.ROOT, " (±%d m)", it.toInt()) } ?: "")

/**
 * The app has Vietnamese (`values`, the Figma copy) and English (`values-en`) strings; dates follow the same choice, so a
 * phone set to English no longer reads "Hôm nay · 18 Thg 11" in an English screen (audit B9, owner 2026-11-18).
 */
internal fun usesEnglishDates(locale: Locale = Locale.getDefault()): Boolean = locale.language == "en"

private val englishDay = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val englishDate = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

/**
 * Capture day as Figma writes it: "Hôm nay" (B.4), "Hôm nay · 04 Thg 10, 2026" ([full], B.5); other days as
 * "04 Thg 10, 2026". In English: "Today", "Today · Oct 4, 2026", "Oct 4, 2026".
 */
internal fun formatCaptureDay(
    millis: Long,
    full: Boolean = false,
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(zone),
    locale: Locale = Locale.getDefault(),
): String {
    val day = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val english = usesEnglishDates(locale)
    val date = if (english) englishDate.format(day) else "%02d Thg %d, %d".format(day.dayOfMonth, day.monthValue, day.year)
    val todayWord = if (english) "Today" else "Hôm nay"
    return when {
        day != today -> date
        full -> "$todayWord · $date"
        else -> todayWord
    }
}

/** Day within a year as the Timeline cards write it: "04 Thg 10" / "Oct 4" (the year is the selected chip). */
internal fun formatTimelineDay(millis: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
    val day = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    return if (usesEnglishDates(locale)) englishDay.format(day) else "%02d Thg %d".format(day.dayOfMonth, day.monthValue)
}

/** "20:42". */
internal fun formatCaptureTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val time = Instant.ofEpochMilli(millis).atZone(zone).toLocalTime()
    return "%02d:%02d".format(time.hour, time.minute)
}

/** Calendar year of a memory in [zone] (the year summary on Memory Map counts by it). */
internal fun yearOf(millis: Long, zone: ZoneId = ZoneId.systemDefault()): Int =
    Instant.ofEpochMilli(millis).atZone(zone).year
