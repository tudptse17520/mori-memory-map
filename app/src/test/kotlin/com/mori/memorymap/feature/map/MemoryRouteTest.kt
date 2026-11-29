package com.mori.memorymap.feature.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner request 2026-11-11: lines between the photos on the map, one per journey. */
class MemoryRouteTest {
    private val hour = 60L * 60 * 1000
    private fun pin(id: String, lat: Double, lon: Double, at: Long) = MemoryPin(id, lat, lon, at)

    private val lake = pin("lake", 11.9416, 108.4419, 10 * hour)
    private val market = pin("market", 11.9429, 108.4371, 12 * hour)
    private val station = pin("station", 11.9418, 108.4552, 15 * hour)

    @Test
    fun aJourneyGoesInTimeOrderAndAGapStartsANewOne() {
        val later = pin("home", 10.77, 106.70, 15 * hour + 30 * hour)
        val later2 = pin("cafe", 10.78, 106.70, 16 * hour + 30 * hour)
        val journeys = memoryJourneys(listOf(station, lake, later2, market, later))
        assertEquals(listOf(listOf("lake", "market", "station"), listOf("home", "cafe")), journeys.map { j -> j.map { it.memoryId } })
    }

    @Test
    fun oneStopIsNotALineAndRepeatsAtOnePlaceAreOneStop() {
        assertTrue(memoryJourneys(listOf(lake)).isEmpty())
        val again = pin("lake-2", 11.94161, 108.44191, 11 * hour)
        assertEquals("the same place twice is one stop", 2, memoryJourneys(listOf(lake, again, market)).single().size)
        assertTrue("only one place all day: nothing to connect", memoryJourneys(listOf(lake, again)).isEmpty())
    }

    @Test
    fun theCurveStartsAndEndsAtTheStops() {
        val curve = journeyCurve(listOf(lake, market, station), samples = 10)
        assertEquals(21, curve.size)
        assertEquals(lake.longitude, curve.first().longitude, 1e-9)
        assertEquals(market.latitude, curve[10].latitude, 1e-9)
        assertEquals(station.longitude, curve.last().longitude, 1e-9)
        val middle = curve[5]
        val straight = (lake.latitude + market.latitude) / 2
        assertTrue("it bends away from the straight line", kotlin.math.abs(middle.latitude - straight) > 1e-5)
    }

    @Test
    fun theTravellerMovesAlongThePath() {
        val path = listOf(RoutePoint(0.0, 0.0), RoutePoint(1.0, 0.0), RoutePoint(1.0, 1.0))
        assertEquals(RoutePoint(0.0, 0.0), pointAlong(path, 0f))
        assertEquals(1.0, pointAlong(path, 0.5f).longitude, 1e-6)
        assertEquals(0.0, pointAlong(path, 0.5f).latitude, 1e-6)
        assertEquals(RoutePoint(1.0, 1.0), pointAlong(path, 1f))
        assertEquals(0.5, pointAlong(path, 0.75f).latitude, 1e-6)
    }

    @Test
    fun theLightLoopsAndFadesAtTheEnds() {
        assertTrue(cometFraction(0f, 0) in 0f..1f)
        assertEquals(cometFraction(1f, 2), cometFraction(1f + 4.5f, 2), 1e-4f)
        assertEquals(0f, cometAlpha(0f), 0f)
        assertEquals(1f, cometAlpha(0.5f), 0f)
        assertEquals(0f, cometAlpha(1f), 0f)
    }
}
