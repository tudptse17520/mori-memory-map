package com.mori.memorymap.feature.passport

import com.mori.memorymap.feature.map.metresBetween
import com.mori.memorymap.feature.memory.Memory
import java.text.Normalizer
import java.util.Locale

/**
 * Vietnam's 34 provinces and cities since 1 July 2025, for "Hộ chiếu Mori" (owner request 2026-11-12: paid features
 * unlike any social network). Each of the 63 former provinces is listed with the approximate position of its
 * administrative centre and the province it belongs to now: a memory without a province in its place name is stamped
 * for the former province whose centre is nearest, then counted under today's province. Near borders this is an
 * approximation (reported); names in a place name win when present.
 */
internal data class FormerProvince(val name: String, val latitude: Double, val longitude: Double, val now: String,
    /** How far the place reaches compared with an ordinary province: big cities spread wide around their centre. */
    val reach: Double = 1.0)

internal val Provinces34 = listOf(
    "Hà Nội", "Huế", "Hải Phòng", "Đà Nẵng", "TP. Hồ Chí Minh", "Cần Thơ",
    "Lai Châu", "Điện Biên", "Sơn La", "Lạng Sơn", "Quảng Ninh", "Thanh Hóa", "Nghệ An", "Hà Tĩnh", "Cao Bằng",
    "Tuyên Quang", "Lào Cai", "Thái Nguyên", "Phú Thọ", "Bắc Ninh", "Hưng Yên", "Ninh Bình", "Quảng Trị", "Quảng Ngãi",
    "Gia Lai", "Khánh Hòa", "Lâm Đồng", "Đắk Lắk", "Đồng Nai", "Tây Ninh", "Vĩnh Long", "Đồng Tháp", "Cà Mau", "An Giang",
)

internal val FormerProvinces = listOf(
    FormerProvince("Hà Nội", 21.0278, 105.8342, "Hà Nội", reach = 2.0),
    FormerProvince("Thừa Thiên Huế", 16.4637, 107.5909, "Huế"),
    FormerProvince("Huế", 16.4637, 107.5909, "Huế"),
    FormerProvince("Hải Phòng", 20.8449, 106.6881, "Hải Phòng", reach = 1.4),
    FormerProvince("Hải Dương", 20.9373, 106.3146, "Hải Phòng"),
    FormerProvince("Đà Nẵng", 16.0544, 108.2022, "Đà Nẵng", reach = 1.4),
    FormerProvince("Quảng Nam", 15.5736, 108.4740, "Đà Nẵng"),
    FormerProvince("Hồ Chí Minh", 10.7769, 106.7009, "TP. Hồ Chí Minh", reach = 2.2),
    FormerProvince("Bình Dương", 10.9804, 106.6519, "TP. Hồ Chí Minh"),
    FormerProvince("Bà Rịa - Vũng Tàu", 10.4963, 107.1684, "TP. Hồ Chí Minh"),
    FormerProvince("Vũng Tàu", 10.3460, 107.0843, "TP. Hồ Chí Minh"),
    FormerProvince("Cần Thơ", 10.0452, 105.7469, "Cần Thơ", reach = 1.4),
    FormerProvince("Sóc Trăng", 9.6025, 105.9739, "Cần Thơ"),
    FormerProvince("Hậu Giang", 9.7579, 105.6413, "Cần Thơ"),
    FormerProvince("Lai Châu", 22.3964, 103.4583, "Lai Châu"),
    FormerProvince("Điện Biên", 21.3860, 103.0230, "Điện Biên"),
    FormerProvince("Sơn La", 21.3256, 103.9188, "Sơn La"),
    FormerProvince("Lạng Sơn", 21.8537, 106.7615, "Lạng Sơn"),
    FormerProvince("Quảng Ninh", 20.9599, 107.0425, "Quảng Ninh"),
    FormerProvince("Thanh Hóa", 19.8067, 105.7852, "Thanh Hóa"),
    FormerProvince("Nghệ An", 18.6796, 105.6813, "Nghệ An"),
    FormerProvince("Hà Tĩnh", 18.3559, 105.8877, "Hà Tĩnh"),
    FormerProvince("Cao Bằng", 22.6657, 106.2577, "Cao Bằng"),
    FormerProvince("Tuyên Quang", 21.8233, 105.2180, "Tuyên Quang"),
    FormerProvince("Hà Giang", 22.8233, 104.9836, "Tuyên Quang"),
    FormerProvince("Lào Cai", 22.4856, 103.9707, "Lào Cai"),
    FormerProvince("Yên Bái", 21.7229, 104.9113, "Lào Cai"),
    FormerProvince("Thái Nguyên", 21.5942, 105.8482, "Thái Nguyên"),
    FormerProvince("Bắc Kạn", 22.1470, 105.8348, "Thái Nguyên"),
    FormerProvince("Phú Thọ", 21.3227, 105.4019, "Phú Thọ"),
    FormerProvince("Vĩnh Phúc", 21.3089, 105.6049, "Phú Thọ"),
    FormerProvince("Hòa Bình", 20.8171, 105.3376, "Phú Thọ"),
    FormerProvince("Bắc Ninh", 21.1861, 106.0763, "Bắc Ninh"),
    FormerProvince("Bắc Giang", 21.2731, 106.1946, "Bắc Ninh"),
    FormerProvince("Hưng Yên", 20.6464, 106.0511, "Hưng Yên"),
    FormerProvince("Thái Bình", 20.4463, 106.3366, "Hưng Yên"),
    FormerProvince("Ninh Bình", 20.2506, 105.9745, "Ninh Bình"),
    FormerProvince("Hà Nam", 20.5835, 105.9230, "Ninh Bình"),
    FormerProvince("Nam Định", 20.4388, 106.1621, "Ninh Bình"),
    FormerProvince("Quảng Trị", 16.7943, 107.0451, "Quảng Trị"),
    FormerProvince("Quảng Bình", 17.4689, 106.6223, "Quảng Trị"),
    FormerProvince("Quảng Ngãi", 15.1214, 108.8044, "Quảng Ngãi"),
    FormerProvince("Kon Tum", 14.3498, 108.0005, "Quảng Ngãi"),
    FormerProvince("Gia Lai", 13.9833, 108.0000, "Gia Lai"),
    FormerProvince("Bình Định", 13.7820, 109.2192, "Gia Lai"),
    FormerProvince("Khánh Hòa", 12.2388, 109.1967, "Khánh Hòa"),
    FormerProvince("Ninh Thuận", 11.5643, 108.9886, "Khánh Hòa"),
    FormerProvince("Lâm Đồng", 11.9404, 108.4583, "Lâm Đồng"),
    FormerProvince("Đắk Nông", 12.0045, 107.6907, "Lâm Đồng"),
    FormerProvince("Bình Thuận", 10.9289, 108.1021, "Lâm Đồng"),
    FormerProvince("Đắk Lắk", 12.6662, 108.0383, "Đắk Lắk"),
    FormerProvince("Phú Yên", 13.0955, 109.3209, "Đắk Lắk"),
    FormerProvince("Đồng Nai", 10.9574, 106.8427, "Đồng Nai"),
    FormerProvince("Bình Phước", 11.7512, 106.7235, "Đồng Nai"),
    FormerProvince("Tây Ninh", 11.3352, 106.1099, "Tây Ninh"),
    FormerProvince("Long An", 10.5359, 106.4137, "Tây Ninh"),
    FormerProvince("Vĩnh Long", 10.2537, 105.9722, "Vĩnh Long"),
    FormerProvince("Bến Tre", 10.2415, 106.3759, "Vĩnh Long"),
    FormerProvince("Trà Vinh", 9.9347, 106.3453, "Vĩnh Long"),
    FormerProvince("Đồng Tháp", 10.4938, 105.6882, "Đồng Tháp"),
    FormerProvince("Tiền Giang", 10.3600, 106.3600, "Đồng Tháp"),
    FormerProvince("Cà Mau", 9.1769, 105.1524, "Cà Mau"),
    FormerProvince("Bạc Liêu", 9.2940, 105.7216, "Cà Mau"),
    FormerProvince("An Giang", 10.3864, 105.4351, "An Giang"),
    FormerProvince("Kiên Giang", 10.0125, 105.0809, "An Giang"),
)

/** Folded for matching: lower case, no accents, no "tỉnh"/"thành phố"/"tp." prefix. Pure. */
internal fun foldPlace(text: String): String {
    val plain = Normalizer.normalize(text.lowercase(Locale.ROOT).replace('đ', 'd'), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
    return plain.replace(Regex("\\b(tinh|thanh pho|tp\\.?)\\s+"), "").replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
}

private val Folded = FormerProvinces.map { foldPlace(it.name) to it.now }.sortedByDescending { it.first.length }

/** Furthest a memory may be from the nearest former centre and still count for it (metres). */
private const val NEAREST_LIMIT_METRES = 160_000.0

/** Where a memory belongs: a province of today (by name, else nearest centre), [ABROAD], or null (no place). Pure. */
internal fun provinceOf(memory: Memory): String? {
    for (text in listOfNotNull(memory.placeName, memory.placeDetail)) {
        val parts = text.split(',').map(::foldPlace)
        // The widest part first: "Phường X, Thành phố Hồ Chí Minh" names the city last.
        for (part in parts.reversed()) Folded.firstOrNull { (name, _) -> part == name || part.endsWith(" $name") }?.let { return it.second }
    }
    val place = memory.location ?: return null
    if (place.latitude !in 8.0..23.6 || place.longitude !in 102.0..110.5) return ABROAD
    // Nearest by distance over reach: a big city wins its wide suburbs over a smaller neighbour's centre.
    val nearest = FormerProvinces.minBy { metresBetween(place.latitude, place.longitude, it.latitude, it.longitude) / it.reach }
    val far = metresBetween(place.latitude, place.longitude, nearest.latitude, nearest.longitude)
    return if (far <= NEAREST_LIMIT_METRES) nearest.now else ABROAD
}

internal const val ABROAD = "abroad"

/** One stamp: a province, when it was first reached, how many memories, and the newest memory there (its photo). */
internal data class Stamp(val province: String, val firstMillis: Long, val count: Int, val cover: Memory)

/** The stamps of a passport: one per province reached, in the order they were first reached. Pure. */
internal fun passportStamps(memories: List<Memory>): List<Stamp> =
    memories.mapNotNull { memory -> provinceOf(memory)?.let { it to memory } }
        .groupBy({ it.first }, { it.second })
        .map { (province, list) -> Stamp(province, list.minOf { it.createdAtMillis }, list.size, list.maxBy { it.createdAtMillis }) }
        .sortedBy { it.firstMillis }
