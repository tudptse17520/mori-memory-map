package com.mori.memorymap.feature.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI20 5, Figma 37 "You Are Here Again": a memory saved within 150 m, on this device only. */
class FamiliarPlaceTest {
    private val here = MemoryLocation(10.7769, 106.7009, 10f) // HCMC District 1, synthetic
    private fun at(dLatMeters: Double) = MemoryLocation(here.latitude + dLatMeters / 111_320.0, here.longitude, 10f)

    @Test
    fun distanceIsMetres() {
        assertEquals(100.0, distanceMeters(here, at(100.0)), 1.0)
        assertEquals(0.0, distanceMeters(here, here), 0.001)
    }

    @Test
    fun theNewestNearMemoryIsFamiliarAndFarOnesAreNot() {
        val list = listOf(Memory("near-old", 1L, "a.jpg", location = at(40.0)), Memory("near-new", 5L, "b.jpg", location = at(120.0)),
            Memory("far", 9L, "c.jpg", location = at(400.0)), Memory("none", 10L, "d.jpg"))
        val place = familiarPlace(list, here)!!
        assertEquals("near-new", place.memory.id)
        assertEquals(2, place.visits)
        assertTrue(place.meters in 115..125)
        assertNull(familiarPlace(list, null))
        assertNull(familiarPlace(listOf(Memory("far", 1L, "c.jpg", location = at(400.0))), here))
    }
}
