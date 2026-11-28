package com.mori.memorymap.feature.capture

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.mori.memorymap.feature.memory.MemoryLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs

/** A foreground photo can use a recent fix; an old draft must never acquire today's coordinates. */
@SuppressLint("MissingPermission")
internal suspend fun capturePlace(context: Context, capturedAt: Long): MemoryLocation? = withContext(Dispatchers.IO) {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if ((!fine && !coarse) || abs(System.currentTimeMillis() - capturedAt) > 90_000) return@withContext null
    val manager = context.getSystemService(LocationManager::class.java)
    try {
        val providers = manager.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER &&
            (fine || it != LocationManager.GPS_PROVIDER) }
        val cached = providers.mapNotNull { manager.getLastKnownLocation(it) }
            .filter { abs(it.time - capturedAt) < 30_000 }.maxByOrNull { it.time }
        val provider = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { it in providers }
        val fix = cached ?: provider?.let {
            withTimeoutOrNull(3500L) {
                suspendCancellableCoroutine<Location?> { result ->
                    val signal = android.os.CancellationSignal()
                    result.invokeOnCancellation { signal.cancel() }
                    LocationManagerCompat.getCurrentLocation(manager, it, signal, ContextCompat.getMainExecutor(context)) { location ->
                        if (result.isActive) result.resume(location)
                    }
                }
            }
        }
        fix?.takeIf { abs(it.time - capturedAt) <= 90_000 }?.let { MemoryLocation(it.latitude, it.longitude,
            if (it.hasAccuracy()) it.accuracy else null) }
    } catch (_: SecurityException) { null } catch (_: IllegalArgumentException) { null }
}
