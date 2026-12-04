package com.mori.memorymap.feature.capture

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import com.mori.memorymap.feature.memory.MemoryLocation
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.launch
import kotlin.math.abs

/** A fix this exact names the house; coarser, Mori keeps listening (owner 2026-12-03: "số nhà, tên đường, phường"). */
internal const val PRECISE_METERS = 20f

/** How long Mori listens for a better fix after the photo (the address is shown at once and sharpened meanwhile). */
internal const val PRECISE_LISTEN_MILLIS = 8_000L

/**
 * Whether [next] is worth a new address lookup after [best]: the first fix, or one at least a quarter more exact (or
 * one that reaches [PRECISE_METERS]). A fix without accuracy never replaces one that has it. Pure.
 */
internal fun improves(best: Float?, next: Float?, hadBest: Boolean): Boolean = when {
    !hadBest -> true
    next == null -> false
    best == null -> true
    next <= PRECISE_METERS && best > PRECISE_METERS -> true
    else -> next < best * 0.75f
}

/**
 * Where a photo was taken, sharpened while the person looks at it: the most exact recent fix at once (not merely the
 * newest one, which was often a 100 m network fix), then high-accuracy updates (GPS, fused) for up to
 * [PRECISE_LISTEN_MILLIS], each clearly better fix emitted, until one is within [PRECISE_METERS]. An old draft never
 * acquires today's coordinates: nothing is emitted more than 90 s after the capture.
 */
@SuppressLint("MissingPermission")
internal fun capturePlaceUpdates(context: Context, capturedAt: Long): Flow<MemoryLocation> = callbackFlow {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if ((!fine && !coarse) || abs(System.currentTimeMillis() - capturedAt) > 90_000) {
        com.mori.memorymap.feature.memory.PlaceNameDiagnostics.event(if (!fine && !coarse) "fix: no permission" else "fix: capture too old")
        close(); return@callbackFlow
    }
    val manager = context.getSystemService(LocationManager::class.java)
    var best: Location? = null
    fun offer(location: Location) {
        if (abs(location.time - capturedAt) > 90_000) return
        val bestAccuracy = best?.takeIf { it.hasAccuracy() }?.accuracy
        val accuracy = location.takeIf { it.hasAccuracy() }?.accuracy
        if (!improves(bestAccuracy, accuracy, best != null)) return
        best = location
        com.mori.memorymap.feature.memory.PlaceNameDiagnostics.event("fix " + location.provider + " ±" + (accuracy?.toInt() ?: -1) + " m")
        trySend(MemoryLocation(location.latitude, location.longitude, accuracy))
        if (accuracy != null && accuracy <= PRECISE_METERS) close()
    }
    val listener = LocationListenerCompat { offer(it) }
    try {
        val providers = manager.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER &&
            (fine || it != LocationManager.GPS_PROVIDER) }
        // The most exact fresh fix first, whichever provider made it.
        providers.mapNotNull { manager.getLastKnownLocation(it) }
            .filter { abs(it.time - capturedAt) < 30_000 }
            .sortedBy { if (it.hasAccuracy()) it.accuracy else Float.MAX_VALUE }
            .forEach(::offer)
        if (!isClosedForSend) {
            val request = LocationRequestCompat.Builder(500L)
                .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
                .setDurationMillis(PRECISE_LISTEN_MILLIS)
                .build()
            val executor = ContextCompat.getMainExecutor(context)
            listOf(LocationManager.GPS_PROVIDER, "fused", LocationManager.NETWORK_PROVIDER)
                .filter { it in providers }
                .forEach { LocationManagerCompat.requestLocationUpdates(manager, it, request, executor, listener) }
            launch { delay(PRECISE_LISTEN_MILLIS); close() }
        }
    } catch (_: SecurityException) { close() } catch (_: IllegalArgumentException) { close() }
    awaitClose {
        try { LocationManagerCompat.removeUpdates(manager, listener) } catch (_: SecurityException) { }
    }
}

/** The best fix [capturePlaceUpdates] reaches (callers that want one answer). */
internal suspend fun capturePlace(context: Context, capturedAt: Long): MemoryLocation? =
    capturePlaceUpdates(context, capturedAt).lastOrNull()
