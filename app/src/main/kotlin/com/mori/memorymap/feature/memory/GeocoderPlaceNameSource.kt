package com.mori.memorymap.feature.memory

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * [PlaceNameSource] on the platform's android.location.Geocoder (UI10 D): no library, key or new permission. Names are
 * asked in Vietnamese (the app's language). Whether the lookup stays on the device is up to the device's geocoding
 * provider (usually Google Play services, which can send the coordinates to its servers): see MORI_REPORT UI10 D4.
 * API 33+ uses the asynchronous callback; earlier versions call the blocking method off the main thread.
 */
class GeocoderPlaceNameSource(context: Context) : PlaceNameSource {
    private val app = context.applicationContext
    private val blocking = BlockingPlaceLookup()

    override suspend fun placeName(latitude: Double, longitude: Double): String? = place(latitude, longitude)?.name

    override suspend fun place(latitude: Double, longitude: Double): PlaceFound? {
        PlaceNameDiagnostics.event("request")
        if (!Geocoder.isPresent()) {
            PlaceNameDiagnostics.event("not-present")
            return null
        }
        val geocoder = Geocoder(app, Locale.forLanguageTag("vi-VN"))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return blocking.lookup {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, RESULTS).orEmpty().toPlace(latitude, longitude)
            }
        }
        val addresses: List<Address> =
            suspendCancellableCoroutine { continuation ->
                val delivered = AtomicBoolean()
                geocoder.getFromLocation(latitude, longitude, RESULTS, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        PlaceNameDiagnostics.event(if (addresses.isEmpty()) "callback-empty" else "callback-result")
                        if (delivered.compareAndSet(false, true) && continuation.isActive)
                            continuation.resume(addresses)
                    }

                    override fun onError(errorMessage: String?) {
                        PlaceNameDiagnostics.event("callback-error")
                        if (delivered.compareAndSet(false, true) && continuation.isActive) continuation.resume(emptyList())
                    }
                })
            }
        addresses.toPlace(latitude, longitude)?.let { PlaceNameDiagnostics.event("found-async"); return it }
        // Owner 2026-12-03 ("vẫn chưa tìm được địa chỉ"): some providers answer the callback empty or with an error
        // while the older call still answers; ask that way once more (off the main thread, bounded like API < 33).
        val again = blocking.lookup {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(latitude, longitude, RESULTS).orEmpty().toPlace(latitude, longitude)
        }
        PlaceNameDiagnostics.event(if (again != null) "found-blocking" else "none")
        return again
    }

    /** The answers nearest the photo first ([pickPlace]); a house number only from an answer at that spot. */
    private fun List<Address>.toPlace(latitude: Double, longitude: Double): PlaceFound? = pickPlace(map { address ->
        val distance = if (address.hasLatitude() && address.hasLongitude()) FloatArray(1).also {
            android.location.Location.distanceBetween(latitude, longitude, address.latitude, address.longitude, it)
        }[0] else null
        PlaceCandidate(address.parts(), address.bits(), distance)
    })

    private fun Address.parts() = PlaceParts(subLocality, locality, subAdminArea, adminArea)
    private fun Address.bits() = AddressBits(subThoroughfare, thoroughfare, featureName,
        (0..maxAddressLineIndex).mapNotNull(::getAddressLine).joinToString(", "), countryName)

    private companion object {
        const val RESULTS = 5
    }
}
