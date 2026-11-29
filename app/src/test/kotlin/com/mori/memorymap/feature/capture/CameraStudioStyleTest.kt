package com.mori.memorymap.feature.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraStudioStyleTest {
    @Test
    fun presetsEnableDistinctScenesAndKeepDefaultCameraOff() {
        val styles = StudioPreset.entries.map { it.style }
        assertEquals(8, styles.size)
        assertEquals(styles.size, styles.toSet().size)
        assertTrue(styles.all { it.enabled && it.speed in 0..100 && it.intensity in 0..100 })
        assertEquals(false, StudioStyle().enabled)
    }

    @Test
    fun customColorAcceptsOnlyFullOpaqueRgb() {
        assertEquals(0xFFA60BFF.toInt(), studioColor("#a60BfF"))
        assertEquals(0xFF000000.toInt(), studioColor("000000"))
        for (value in listOf("", "#fff", "#DD203089", "0G00D0", "+609021")) assertNull(studioColor(value))
    }
}
