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
                geocoder.getFromLocation(latitude, longitude, RESULTS).orEmpty().toPlace()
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
        return addresses.toPlace()
    }

    /** The area from the best match; the address from the first match that has one (the list goes from exact to wide). */
    private fun List<Address>.toPlace(): PlaceFound? {
        val first = firstOrNull() ?: return null
        val name = placeNameOf(first.parts())
        val detail = firstNotNullOfOrNull { placeDetailOf(AddressBits(it.subThoroughfare, it.thoroughfare, it.featureName, it.getAddressLine(0)), it.parts()) }
        return if (name == null && detail == null) null else PlaceFound(name, detail)
    }

    private fun Address.parts() = PlaceParts(subLocality, locality, subAdminArea, adminArea)

    private companion object {
        const val RESULTS = 5
    }
}
