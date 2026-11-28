package com.mori.memorymap.designsystem

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/** How much of Core GLASS a device draws (UI20 6): the live refraction, or the calm translucent fallback. */
enum class GlassTier { Full, Fallback }

/** Below this much RAM the refraction shader and the backdrop recording are not worth their memory and frame time. */
const val GLASS_MIN_RAM_MB = 3_072L

/**
 * The tier for a device: the fallback on API < 33 (no RuntimeShader), on a low-RAM device, or with less than
 * [GLASS_MIN_RAM_MB]; otherwise the full glass. The fallback is the same translucent surface every glass control
 * already has for "unavailable", so a weak phone looks calm and consistent rather than slow. Pure.
 */
fun glassTier(sdkInt: Int, lowRamDevice: Boolean, totalRamMb: Long): GlassTier = when {
    sdkInt < CoreGlassGeometry.MIN_SDK -> GlassTier.Fallback
    lowRamDevice || totalRamMb in 1 until GLASS_MIN_RAM_MB -> GlassTier.Fallback
    else -> GlassTier.Full
}

/** The tier of this process, measured once at start (the host calls [measure] before the first frame). */
object MoriGlassQuality {
    @Volatile
    var tier: GlassTier = GlassTier.Full
        private set

    /** The SDK level glass decisions see: 0 in the fallback tier, so every glass surface takes its fallback. */
    val sdkForGlass: Int get() = if (tier == GlassTier.Full) Build.VERSION.SDK_INT else 0

    fun measure(context: Context) {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return
        val memory = ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
        tier = glassTier(Build.VERSION.SDK_INT, manager.isLowRamDevice, memory.totalMem / (1024 * 1024))
    }
}
