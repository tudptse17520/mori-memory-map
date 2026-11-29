package com.mori.memorymap.feature.more

import com.mori.memorymap.feature.memory.Memory
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Owner request 2026-11-04 ("all the buttons that do nothing yet"): the pure rules behind the screens that were not
 * built — Life Statistics (I.3 "Năm 2026 của tôi", Figma 27:33), Saved memories (I.4), Notifications / On this day
 * (Figma 22:88, 22:193) and Edit profile (Figma 165:467). Everything is computed from memories on this device.
 */

/** What "Năm Y của tôi" shows. [busiestMonth] is 1–12 (null without memories). */
data class YearStats(
    val year: Int,
    val memories: Int,
    val photos: Int,
    val places: Int,
    val activeMonths: Int,
    val busiestMonth: Int?,
    val favorites: Int,
    val perMonth: List<Int>,
)

/**
 * Statistics of [year] in [zone]: memories and photos, distinct places (the place name, else the location rounded to
 * ~1 km), the months with at least one memory, the busiest month, favourites, and the count per month. Pure.
 */
fun yearStats(memories: List<Memory>, year: Int, zone: ZoneId): YearStats {
    val inYear = memories.filter { Instant.ofEpochMilli(it.createdAtMillis).atZone(zone).year == year }
    val perMonth = MutableList(12) { 0 }
    inYear.forEach { perMonth[Instant.ofEpochMilli(it.createdAtMillis).atZone(zone).monthValue - 1]++ }
    val places = inYear.mapNotNull { memory ->
        memory.placeName ?: memory.location?.let { "${(it.latitude * 100).roundToInt()},${(it.longitude * 100).roundToInt()}" }
    }.toSet().size
    val busiest = perMonth.indices.maxByOrNull { perMonth[it] }?.takeIf { perMonth[it] > 0 }?.plus(1)
    return YearStats(year, inYear.size, inYear.sumOf { it.photoFiles.size }, places, perMonth.count { it > 0 },
        busiest, inYear.count { it.favorite }, perMonth)
}

/** Memories of the same day and month as [nowMillis] in earlier years, newest year first ("Ngày này năm trước"). Pure. */
fun onThisDay(memories: List<Memory>, nowMillis: Long, zone: ZoneId): List<Memory> {
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone)
    return memories.filter { memory ->
        val at = Instant.ofEpochMilli(memory.createdAtMillis).atZone(zone)
        at.year < today.year && at.monthValue == today.monthValue && at.dayOfMonth == today.dayOfMonth
    }.sortedByDescending { it.createdAtMillis }
}

/** The favourites, newest first ("Ký ức đã lưu"). Pure. */
fun savedMemories(memories: List<Memory>?): List<Memory> =
    memories.orEmpty().filter { it.favorite }.sortedByDescending { it.createdAtMillis }

/** Why a display name cannot be saved (1–60 characters after trimming, as the Firestore profile rule asks). */
enum class NameProblem { Empty, TooLong }

/** Null when [name] can be saved. Pure. */
fun nameProblem(name: String): NameProblem? {
    val trimmed = name.trim()
    return when {
        trimmed.isEmpty() -> NameProblem.Empty
        trimmed.length > 60 -> NameProblem.TooLong
        else -> null
    }
}
