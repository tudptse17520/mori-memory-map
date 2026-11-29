package com.mori.memorymap.designsystem

import org.junit.Assert.assertEquals
import org.junit.Test

/** UI20 6: Core GLASS falls back on old platforms and weak devices, in a controlled, consistent way. */
class GlassTierTest {
    @Test
    fun weakOrOldDevicesGetTheCalmFallback() {
        assertEquals(GlassTier.Fallback, glassTier(sdkInt = 31, lowRamDevice = false, totalRamMb = 8_000))
        assertEquals(GlassTier.Fallback, glassTier(sdkInt = 36, lowRamDevice = true, totalRamMb = 8_000))
        assertEquals(GlassTier.Fallback, glassTier(sdkInt = 36, lowRamDevice = false, totalRamMb = 2_048))
        assertEquals(GlassTier.Full, glassTier(sdkInt = 33, lowRamDevice = false, totalRamMb = GLASS_MIN_RAM_MB))
        // An unknown size (0) is not treated as a weak device.
        assertEquals(GlassTier.Full, glassTier(sdkInt = 37, lowRamDevice = false, totalRamMb = 0))
    }
}
