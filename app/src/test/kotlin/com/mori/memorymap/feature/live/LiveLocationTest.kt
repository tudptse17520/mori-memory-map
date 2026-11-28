package com.mori.memorymap.feature.live

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveLocationTest {
    private fun p(lat: Double, lon: Double, at: Long, speed: Float? = null) = LivePosition("f", lat, lon, 5f, speed, null, at)

    @Test
    fun `only both consents running make it mutual`() {
        val c = LiveConsent("a_b", "b", myUntil = 100, theirUntil = 50)
        assertTrue(c.mutual(40)); assertFalse(c.mutual(60)); assertTrue(c.mine(60))
        assertFalse(LiveConsent("a_b", "b", null, 100).mutual(1))
    }

    @Test
    fun `spans end in an hour, at midnight, or years away`() {
        val zone = ZoneId.of("Asia/Ho_Chi_Minh")
        val now = LocalDate.of(2026, 11, 12).atTime(20, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(now + 3_600_000, liveUntil(LiveSpan.Hour, now, zone))
        assertEquals(LocalDate.of(2026, 11, 13).atStartOfDay(zone).toInstant().toEpochMilli(), liveUntil(LiveSpan.Today, now, zone))
        assertTrue(liveUntil(LiveSpan.Always, now, zone) - now > 9L * 365 * 86_400_000)
    }

    @Test
    fun `moving from the measured speed, else from the last two fixes`() {
        assertTrue(isMoving(p(0.0, 0.0, 0, speed = 2f), null))
        assertFalse(isMoving(p(0.0, 0.0, 0, speed = 0.5f), null))
        // ~111 m in 10 s: 11 m/s.
        assertTrue(isMoving(p(0.001, 0.0, 10_000), p(0.0, 0.0, 0)))
        assertFalse(isMoving(p(0.00001, 0.0, 10_000), p(0.0, 0.0, 0)))
    }

    @Test
    fun `positions go out sparingly`() {
        assertTrue(worthSending(null, p(0.0, 0.0, 0)))
        assertFalse(worthSending(p(0.0, 0.0, 0), p(0.001, 0.0, 5_000)))
        assertTrue(worthSending(p(0.0, 0.0, 0), p(0.001, 0.0, 12_000)))
        assertFalse(worthSending(p(0.0, 0.0, 0), p(0.00001, 0.0, 30_000)))
        assertTrue(worthSending(p(0.0, 0.0, 0), p(0.0, 0.0, 61_000)))
    }

    @Test
    fun `a glide eases from one place to the next and colours stay with friends`() {
        val (lat0, _) = glide(p(0.0, 0.0, 0), p(1.0, 1.0, 1), 0f)
        val (lat1, lon1) = glide(p(0.0, 0.0, 0), p(1.0, 1.0, 1), 1f)
        assertEquals(0.0, lat0, 1e-9); assertEquals(1.0, lat1, 1e-9); assertEquals(1.0, lon1, 1e-9)
        assertTrue(glide(p(0.0, 0.0, 0), p(1.0, 1.0, 1), 0.5f).first > 0.5)
        assertEquals(friendHue("abc"), friendHue("abc"))
        assertEquals(36, kmh(10f))
    }
}
