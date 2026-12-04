package com.mori.memorymap.feature.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI12 E: pin clustering is pure, stable and never loses a pin. */
class PinClusteringTest {
    private fun pin(id: String, lat: Double, lon: Double, at: Long = 0) = MemoryPin(id, lat, lon, at)

    private fun allIds(clusters: List<PinCluster>) = clusters.flatMap { c -> c.pins.map { it.memoryId } }

    @Test
    fun noPinGivesNoCluster() {
        assertEquals(emptyList<PinCluster>(), clusterPins(emptyList(), 5.0))
    }

    @Test
    fun onePinIsASingleMarkerAtEveryZoom() {
        for (zoom in listOf(0.0, 8.0, 15.9, 16.0, 20.0)) {
            val clusters = clusterPins(listOf(pin("a", 10.77, 106.70)), zoom)
            assertEquals(1, clusters.size)
            assertTrue(clusters.single().isSingle)
            assertEquals("a", clusters.single().key)
        }
    }

    @Test
    fun pinsOnOneSpotStayTogetherEvenAtMaximumZoom() {
        val pins = (1..3).map { pin("s$it", 10.8507, 106.7719, at = it.toLong()) }
        for (zoom in listOf(4.0, 15.0, 16.0, 20.0)) {
            val cluster = clusterPins(pins, zoom).single()
            assertEquals(listOf("s3", "s2", "s1"), cluster.pins.map { it.memoryId })
            assertEquals("s3+3", cluster.key)
        }
    }

    @Test
    fun friendAndOwnPhotosShareOneCountAndNewestCover() {
        val mine = pin("mine", 10.0, 106.0, 20)
        val older = FriendMemoryPin("friend/old", "Mori", 10.0, 106.0, 10, null, null).asClusterPin()
        val newest = FriendMemoryPin("friend/new", "Mori", 10.0001, 106.0001, 30, null, null).asClusterPin()
        val cluster = clusterPins(listOf(older, mine, newest), 17.5).single()
        assertEquals(newest, cluster.lead)
        assertEquals(listOf(newest, mine, older), cluster.pins)
        assertEquals(2, clusterPins(listOf(older, mine, newest), 20.0).size)
    }

    @Test
    fun photoBoxesWhichTouchAtTheDateLineStillGroup() {
        val east = pin("east", 0.0, 179.99990, 1)
        val west = pin("west", 0.0, -179.99990, 2)
        assertEquals(west, clusterPins(listOf(east, west), 17.5).single().lead)
    }

    @Test
    fun farPinsNeverMergeAndNearPinsMergeWhenZoomedOut() {
        val hcm = pin("hcm", 10.7769, 106.7009)
        val hanoi = pin("hn", 21.0285, 105.8542)
        val nearHcm = pin("q1", 10.7790, 106.7030)
        assertEquals(3, clusterPins(listOf(hcm, hanoi, nearHcm), 15.0).size)
        val country = clusterPins(listOf(hcm, hanoi, nearHcm), 5.0)
        assertEquals(2, country.size)
        assertEquals(setOf("hcm", "q1"), country.first { it.pins.size == 2 }.pins.map { it.memoryId }.toSet())
    }

    @Test
    fun theResultDoesNotDependOnTheInputOrder() {
        val pins = (0 until 40).map { pin("m$it", 10.77 + (it % 7) * 0.002, 106.70 + (it % 5) * 0.003, at = it * 10L) }
        val expected = clusterPins(pins, 13.0)
        repeat(5) { seed -> assertEquals(expected, clusterPins(pins.shuffled(java.util.Random(seed.toLong())), 13.0)) }
    }

    @Test
    fun everyPinIsInExactlyOneClusterAtEveryZoom() {
        val pins = (0 until 44).map { pin("m$it", 8.5 + (it * 37 % 150) / 10.0, 102.5 + (it * 53 % 70) / 10.0, it.toLong()) }
        for (zoom in generateSequence(0.0) { it + 0.5 }.takeWhile { it <= 18.0 }) {
            val ids = allIds(clusterPins(pins, zoom))
            assertEquals("zoom $zoom", pins.size, ids.size)
            assertEquals("zoom $zoom", pins.map { it.memoryId }.toSet(), ids.toSet())
        }
    }

    @Test
    fun theCountLabelIsCapped() {
        assertEquals("2", clusterCountLabel(2))
        assertEquals("99", clusterCountLabel(99))
        assertEquals("99+", clusterCountLabel(100))
    }
}
