package com.mori.memorymap.feature.gallery

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.mori.memorymap.R
import com.mori.memorymap.feature.memory.MemoryLocation
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.max
import kotlin.math.roundToLong

/** One photo of the device library (C.3 32:1023): [uri] is a MediaStore content URI, [takenAtMillis] its date. */
@Immutable
data class LibraryPhoto(val id: Long, val uri: String, val takenAtMillis: Long, val mimeType: String? = null)

/** C.3 Filters 32:1034: "Hôm nay", "Tuần này", "Tháng này", "Tất cả" (selected by default in Figma). */
enum class TimeChip { Today, ThisWeek, ThisMonth, All }

/**
 * Photos of [chip] by the day they were taken in [zone] (the device zone): today; this week from Monday (Vietnamese
 * weeks start on Monday); this calendar month; or all. A photo taken later than [nowMillis] (a wrong camera clock) is
 * kept only under "Tất cả". Order is kept. Pure.
 */
fun filterByTime(photos: List<LibraryPhoto>, chip: TimeChip, nowMillis: Long, zone: ZoneId): List<LibraryPhoto> {
    if (chip == TimeChip.All) return photos
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val from = when (chip) {
        TimeChip.Today -> today
        TimeChip.ThisWeek -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        TimeChip.ThisMonth -> today.withDayOfMonth(1)
        TimeChip.All -> LocalDate.MIN
    }
    return photos.filter { photo ->
        val day = Instant.ofEpochMilli(photo.takenAtMillis).atZone(zone).toLocalDate()
        !day.isBefore(from) && !day.isAfter(today)
    }
}

/**
 * The chosen photos of C.3 in the order they were tapped ("N ảnh đã chọn"); a photo's id is chosen at most once.
 * Changing the time chip keeps the choice. Pure, immutable.
 */
@Immutable
data class PhotoSelection(val ids: List<Long> = emptyList()) {
    val count: Int get() = ids.size
    val canContinue: Boolean get() = ids.isNotEmpty()

    operator fun contains(id: Long) = id in ids

    fun toggle(id: Long) = PhotoSelection(if (id in ids) ids - id else ids + id)

    /** Keeps only ids still in the library (a photo deleted meanwhile is dropped). */
    fun retain(available: Set<Long>) = PhotoSelection(ids.filter { it in available })

    /** Moves the photo at [from] to [to] (C.4 photo order, owner request 2026-11-04; the first is the cover). */
    fun move(from: Int, to: Int): PhotoSelection = PhotoSelection(moved(ids, from, to))
}

/** [list] with the item at [from] moved to [to]; out-of-range indexes change nothing. Pure. */
fun <T> moved(list: List<T>, from: Int, to: Int): List<T> {
    if (from !in list.indices || to !in list.indices || from == to) return list
    return list.toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * What EXIF says about a chosen photo, read only after "Tiếp tục" (UI14 B5). Both are optional: no date tag (then the
 * library date is used) and no location (none attached, or location access was not given).
 */
@Immutable
data class PhotoFacts(val takenAtMillis: Long?, val location: MemoryLocation?)

/**
 * C.4 Suggested Memory 32:1095 for the chosen photos: the count ("N ảnh"), the distinct days in [zone] ("N ngày"),
 * the distinct places ("N địa điểm": locations rounded to about 1 km, inferred: Figma gives no rule), the memory's
 * date (the earliest photo) and its proposed location (the earliest photo that has one). Pure.
 */
@Immutable
data class ImportSuggestion(
    val photos: Int,
    val days: Int,
    val places: Int,
    val createdAtMillis: Long,
    val location: MemoryLocation?,
)

fun suggestionOf(chosen: List<LibraryPhoto>, facts: Map<Long, PhotoFacts>, zone: ZoneId): ImportSuggestion? {
    if (chosen.isEmpty()) return null
    val dated = chosen.map { photo -> photo to (facts[photo.id]?.takenAtMillis ?: photo.takenAtMillis) }
        .sortedBy { it.second }
    val days = dated.map { Instant.ofEpochMilli(it.second).atZone(zone).toLocalDate() }.distinct().size
    val located = dated.mapNotNull { (photo, _) -> facts[photo.id]?.location }
    val places = located.map { (it.latitude * 100).roundToLong() to (it.longitude * 100).roundToLong() }.distinct().size
    return ImportSuggestion(chosen.size, days, places, dated.first().second, located.firstOrNull())
}

/** Power-of-two sample size so the decoded bitmap's longer side is still at least [targetPx] (API 26–28 thumbnails). */
fun sampleSizeFor(width: Int, height: Int, targetPx: Int): Int {
    if (width <= 0 || height <= 0 || targetPx <= 0) return 1
    var sample = 1
    while (max(width, height) / (sample * 2) >= targetPx) sample *= 2
    return sample
}

/**
 * What a C.3 photo cell announces after its day (UI16 A+1): "Đã chọn" / "Chưa chọn", on the same accessibility node
 * as the checkbox state, so a reader hears the photo and whether it is chosen in one stop.
 */
@StringRes
fun photoCellState(selected: Boolean): Int = if (selected) R.string.import_photo_chosen else R.string.import_photo_not_chosen
