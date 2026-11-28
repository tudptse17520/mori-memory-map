package com.mori.memorymap.feature.passport

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.memory.FilePlaceNameConsentStore
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.PlaceNameConsent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/*
 * "Hộ chiếu Mori" for the whole world (owner 2026-11-17: not only the 34 provinces; travel anywhere and get a stamp
 * there). Viet Nam keeps its provinces page; every country gets a stamp, with the cities seen there. A memory's country
 * comes from its place: Viet Nam from the provinces already known, anywhere else from the system Geocoder (only after
 * the user allowed place names, the same yes as for place names), kept on the device per cell of about 11 km so it is
 * asked once.
 */

/** Where a cell of the world is: a country (ISO code and name) and its city, when known. */
@Immutable
data class WorldPlace(val countryCode: String, val country: String, val city: String?)

/** One country's stamp: how many memories, since when, and the cities. */
@Immutable
data class CountryStamp(val code: String, val country: String, val count: Int, val firstMillis: Long, val cities: List<String>)

const val VIET_NAM = "VN"

/** The cell (about 11 km) a point falls in, as the cache's key. Pure. */
fun worldCell(latitude: Double, longitude: Double): String = "${(latitude * 10).roundToInt()}:${(longitude * 10).roundToInt()}"

/** A country's flag from its ISO code (two regional-indicator letters), or a globe for an unknown code. Pure. */
fun flagOf(code: String): String {
    if (code.length != 2 || !code.all { it in 'A'..'Z' }) return "🌍"
    return String(Character.toChars(0x1F1E6 + (code[0] - 'A'))) + String(Character.toChars(0x1F1E6 + (code[1] - 'A')))
}

/** The cells still to look up: located memories abroad whose cell is not known yet. Pure. */
fun cellsToLookUp(memories: List<Memory>, known: Map<String, WorldPlace>): List<Pair<Double, Double>> =
    memories.mapNotNull { m ->
        val at = m.location ?: return@mapNotNull null
        if (provinceOf(m).let { it != null && it != ABROAD }) return@mapNotNull null
        val cell = worldCell(at.latitude, at.longitude)
        if (cell in known) null else cell to (at.latitude to at.longitude)
    }.distinctBy { it.first }.map { it.second }

/**
 * Every country with memories, the most visited first: Viet Nam from the provinces (its cities are the provinces), the
 * rest from [known] cells. Memories whose country is not known yet are left out until it is. Pure.
 */
fun worldStamps(memories: List<Memory>, known: Map<String, WorldPlace>, vietNam: String = "Việt Nam"): List<CountryStamp> {
    class Acc(val code: String, val name: String) { var count = 0; var first = Long.MAX_VALUE; val cities = LinkedHashSet<String>() }
    val acc = LinkedHashMap<String, Acc>()
    for (m in memories.sortedBy { it.createdAtMillis }) {
        val at = m.location ?: continue
        val province = provinceOf(m)
        val place = if (province != null && province != ABROAD) WorldPlace(VIET_NAM, vietNam, province)
        else known[worldCell(at.latitude, at.longitude)] ?: continue
        val a = acc.getOrPut(place.countryCode) { Acc(place.countryCode, place.country) }
        a.count++
        a.first = minOf(a.first, m.createdAtMillis)
        place.city?.takeIf { it.isNotBlank() }?.let { a.cities += it }
    }
    return acc.values.map { CountryStamp(it.code, it.name, it.count, it.first, it.cities.toList()) }
        .sortedWith(compareByDescending<CountryStamp> { it.count }.thenBy { it.firstMillis })
}

/** The places of the world's cells, kept on the device, and the lookups that fill them. */
class WorldPlaces(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("passport-world", Context.MODE_PRIVATE)

    fun known(): Map<String, WorldPlace> = prefs.all.mapNotNull { (cell, value) ->
        val parts = (value as? String)?.split('|') ?: return@mapNotNull null
        if (parts.size < 2) null else cell to WorldPlace(parts[0], parts[1], parts.getOrNull(2)?.ifBlank { null })
    }.toMap()

    /** The user allowed place names (the system Geocoder may send the point to its provider). */
    fun allowed(): Boolean = FilePlaceNameConsentStore(File(app.filesDir, "place-name-consent")).get() == PlaceNameConsent.Allowed

    /** Looks [points] up one by one (at most [limit]), keeping each answer; returns how many were found. */
    suspend fun lookUp(points: List<Pair<Double, Double>>, limit: Int = 24): Int {
        if (!allowed() || !Geocoder.isPresent()) return 0
        var found = 0
        for ((lat, lon) in points.take(limit)) {
            val address = withTimeoutOrNull(8_000) { address(lat, lon) } ?: continue
            val code = address.countryCode?.uppercase(Locale.ROOT) ?: continue
            val name = address.countryName ?: Locale("", code).getDisplayCountry(Locale.forLanguageTag("vi-VN"))
            val city = address.locality ?: address.subAdminArea ?: address.adminArea
            prefs.edit().putString(worldCell(lat, lon), listOf(code, name, city.orEmpty()).joinToString("|") { it.replace("|", " ") }).apply()
            found++
        }
        return found
    }

    private suspend fun address(lat: Double, lon: Double): Address? {
        val geocoder = Geocoder(app, Locale.forLanguageTag("vi-VN"))
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) { if (cont.isActive) cont.resume(addresses.firstOrNull()) }
                    override fun onError(errorMessage: String?) { if (cont.isActive) cont.resume(null) }
                })
            }
        } else withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            runCatching { geocoder.getFromLocation(lat, lon, 1)?.firstOrNull() }.getOrNull()
        }
    }
}
