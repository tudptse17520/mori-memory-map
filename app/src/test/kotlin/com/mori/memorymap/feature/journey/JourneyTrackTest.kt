package com.mori.memorymap.feature.journey

import com.mori.memorymap.feature.map.MemoryPin
import com.mori.memorymap.feature.map.journeyPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The journey recorder's cleaning, storage and cloud text (owner request 2026-12-03). */
class JourneyTrackTest {
    private val second = 1_000L
    private val minute = 60 * second

    /** A walk east along latitude 10.77 at ~11 m per fix, one fix every 5 s. */
    private fun walk(from: Long, count: Int, startLon: Double = 106.70, accuracy: Float = 8f) =
        List(count) { i -> TrackPoint(from + i * 5 * second, 10.77, startLon + i * 0.0001, accuracy, 2.2f) }

    @Test
    fun unsureFixesAndJumpsAreDropped() {
        val clean = walk(0, 20)
        val noisy = clean.toMutableList().apply {
            add(5, TrackPoint(27 * second, 10.80, 106.75, 8f))        // a 5 km jump in 2 s
            add(9, TrackPoint(47 * second, 10.7701, 106.7004, 250f))  // indoors, 250 m uncertain
        }
        val lines = cleanTrack(noisy)
        assertEquals(1, lines.size)
        assertTrue(lines[0].points.all { it.latitude < 10.771 && it.accuracy <= MAX_ACCURACY_METRES })
        // Within one step of the true length: each kept place is the mean of the fixes around it (the ends move in a little).
        assertEquals(trackMetres(clean.let(::simplifyTrack)), lines[0].metres, 25.0)
    }

    @Test
    fun aLongGapBreaksTheLineAndStandingStillCollapses() {
        val morning = walk(0, 10)
        val evening = walk(morning.last().at + TRACK_GAP_MILLIS + minute, 10, startLon = 106.72)
        // Standing at one place for a while: many fixes within their own uncertainty.
        val standing = List(30) { i -> TrackPoint(evening.last().at + (i + 1) * 5 * second, 10.77 + (i % 3) * 0.00002, 106.7209, 10f) }
        val lines = cleanTrack(morning + evening + standing)
        assertEquals(2, lines.size)
        assertTrue(lines[1].points.size <= evening.size + 1)
    }

    @Test
    fun sittingIndoorsAddsNoDistance() {
        // Owner 2026-12-04: "tôi chưa đi nó đã hiện 30m". A phone on a desk: fixes wander up to ~25 m around one place,
        // one at a time, with 10–18 m uncertainty, for an hour.
        val desk = List(900) { i ->
            val wander = if (i % 7 == 3) 0.00022 else (i % 5 - 2) * 0.00004
            TrackPoint(i * 4 * second, 10.7700 + wander, 106.7000 + (if (i % 11 == 5) -0.0002 else 0.0), 10f + (i % 9))
        }
        assertEquals(0.0, cleanTrack(desk).sumOf { it.metres }, 0.0)
        // Then walking away: the walk still counts, about 300 m.
        val walkAway = walk(desk.last().at + 4 * second, 30, startLon = 106.7001)
        val metres = cleanTrack(desk + walkAway).sumOf { it.metres }
        assertTrue("walked $metres m", metres in 250.0..330.0)
    }

    @Test
    fun aStraightRoadNeedsOnlyItsEnds() {
        val simplified = simplifyTrack(walk(0, 50))
        assertEquals(2, simplified.size)
        val corner = walk(0, 10) + List(10) { i -> TrackPoint((10 + i) * 5 * second, 10.77 + (i + 1) * 0.0001, 106.7009, 8f) }
        assertEquals(3, simplifyTrack(corner).size)
    }

    @Test
    fun stopsAreFoundWhereTheTravellerStayed() {
        val coffee = List(40) { i -> TrackPoint(i * 10 * second, 10.7750, 106.7010 + (i % 2) * 0.00005, 9f) }
        val stops = trackStops(walk(-60 * second, 10) + coffee + walk(400 * second, 10, startLon = 106.705))
        assertEquals(1, stops.size)
        assertEquals(10.775, stops[0].latitude, 0.0005)
        assertTrue(stops[0].to - stops[0].from >= STOP_MILLIS)
    }

    @Test
    fun storageRecordsRoundTripAndATornRecordIsSkipped() {
        val points = walk(1_764_720_000_000, 3)
        val bytes = points.flatMap { encodeTrackPoint(it).toList() }.toByteArray()
        assertEquals(TRACK_RECORD_BYTES * 3, bytes.size)
        assertEquals(points, decodeTrackPoints(bytes))
        assertEquals(points.take(2), decodeTrackPoints(bytes.copyOf(bytes.size - 5)))
    }

    @Test
    fun cloudTextRoundTripsPositionsAndTimes() {
        val points = walk(1_764_720_000_000, 25)
        val text = encodeTrackText(points)
        val back = decodeTrackText(text)
        assertNotNull(back)
        assertEquals(points.size, back!!.size)
        points.zip(back).forEach { (a, b) ->
            assertEquals(a.latitude, b.latitude, 1e-5)
            assertEquals(a.longitude, b.longitude, 1e-5)
            assertEquals(a.at / 1000, b.at / 1000)
        }
        // The separators sit outside the varint alphabet, so lines split cleanly.
        val two = encodeTrackLines(listOf(points, walk(0, 5, startLon = -73.98)))
        assertEquals(2, decodeTrackLines(two).size)
        assertEquals(-73.98, decodeTrackLines(two)[1][0].longitude, 1e-5)
        assertNull(decodeTrackText("bad\u0001text"))
    }

    @Test
    fun aLongDayIsSimplifiedToFitTheCloud() {
        val day = List(40) { block -> TrackLine(List(500) { i ->
            TrackPoint(block * 10_000_000L + i * 4_000L, 10.7 + i * 0.00013 * (if (i % 2 == 0) 1 else -1) + block * 0.01,
                106.6 + i * 0.00011, 6f)
        }) }
        val text = cloudPathOf(day)
        assertTrue(text.length <= MAX_PATH_CHARS)
        assertTrue(decodeTrackLines(text).isNotEmpty())
    }

    @Test
    fun theLineBetweenTwoMemoriesFollowsTheRecordedRoad() {
        val road = walk(1_000_000, 40)
        val start = MemoryPin("a", road.first().latitude, road.first().longitude, road.first().at)
        val end = MemoryPin("b", road.last().latitude, road.last().longitude, road.last().at)
        val tracks = JourneyTracks { _, _ -> listOf(TrackLine(road)) }
        val path = journeyPath(listOf(start, end), tracks)
        // Every drawn point is on the road (latitude 10.77), not on an arc beside it.
        assertTrue(path.all { kotlin.math.abs(it.latitude - 10.77) < 1e-9 })
        // No recording there: the soft arc as before.
        val arc = journeyPath(listOf(start, end), JourneyTracks { _, _ -> emptyList() })
        assertFalse(arc.all { kotlin.math.abs(it.latitude - 10.77) < 1e-9 })
        assertEquals(end.longitude, arc.last().longitude, 1e-9)
        assertEquals(end.latitude, arc.last().latitude, 1e-9)
    }

    @Test
    fun labelsAndFriendColours() {
        assertEquals("850 m", distanceLabel(849.0))
        assertEquals("12,4 km", distanceLabel(12_400.0))
        assertEquals("150 km", distanceLabel(150_200.0))
        assertEquals(friendHue("bob"), friendHue("bob"))
    }
}
