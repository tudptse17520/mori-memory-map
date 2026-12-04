package com.mori.memorymap.feature.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Owner 2026-12-03: the house number, street and ward of where the photo was taken, not of a house farther away. */
class PickPlaceTest {
    private val ward = PlaceParts(subLocality = "Phường Bến Nghé", locality = "Quận 1", adminArea = "Thành phố Hồ Chí Minh")

    private fun house(number: String, street: String, meters: Float?) = PlaceCandidate(ward,
        AddressBits(number, street, number, "$number $street, Phường Bến Nghé, Quận 1, Thành phố Hồ Chí Minh, Việt Nam", "Việt Nam"), meters)

    @Test
    fun theNearestHouseWinsOverAnEarlierOneFartherAway() {
        val found = pickPlace(listOf(house("120", "Lê Lợi", 90f), house("8", "Đồng Khởi", 6f)))
        assertEquals("8 Đồng Khởi, Phường Bến Nghé, Quận 1, Thành phố Hồ Chí Minh", found?.detail)
        assertEquals("Phường Bến Nghé, Quận 1", found?.name)
    }

    @Test
    fun aRoadPointNearerThanTheHouseStillKeepsTheHouseNumber() {
        val road = PlaceCandidate(ward, AddressBits(null, "Đồng Khởi", "Đồng Khởi", null, "Việt Nam"), 3f)
        val found = pickPlace(listOf(road, house("8", "Đồng Khởi", 20f)))
        assertEquals("8 Đồng Khởi, Phường Bến Nghé, Quận 1, Thành phố Hồ Chí Minh", found?.detail)
    }

    @Test
    fun aHouseFarFromThePhotoGivesOnlyItsStreet() {
        val road = PlaceCandidate(ward, AddressBits(null, null, null, null, "Việt Nam"), 4f)
        val found = pickPlace(listOf(road, house("250", "Hai Bà Trưng", 140f)))
        assertEquals("Hai Bà Trưng, Phường Bến Nghé, Quận 1, Thành phố Hồ Chí Minh", found?.detail)
    }

    @Test
    fun withoutPointsTheProvidersOrderIsKept() {
        val found = pickPlace(listOf(house("8", "Đồng Khởi", null), house("120", "Lê Lợi", null)))
        assertEquals("8 Đồng Khởi, Phường Bến Nghé, Quận 1, Thành phố Hồ Chí Minh", found?.detail)
        assertNull(pickPlace(emptyList()))
    }
}
