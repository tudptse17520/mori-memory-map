package com.mori.memorymap.feature.plus.world

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadPlanTest {
    private val day = 86_400_000L

    private fun m(id: String, d: Long, lat: Double? = null, lon: Double? = null, place: String? = null, sealed: Boolean = false) =
        Memory(id, d * day, "$id.jpg", location = if (lat != null && lon != null) MemoryLocation(lat, lon, 5f) else null,
            placeName = place).let { if (sealed) it.copy(capsule = com.mori.memorymap.feature.memory.Capsule(sealedAtMillis = 0L, opensAtMillis = Long.MAX_VALUE)) else it }

    /** Years by a fixed rule (365-day years from 0) so tests do not depend on the time zone. */
    private val year: (Long) -> Int = { 2000 + (it / day / 365).toInt() }

    private val trip = listOf(
        m("hn", 1, 21.03, 105.85, "Phường Hoàn Kiếm, Thành phố Hà Nội"), m("hn2", 2, 21.031, 105.851, "Phường Hoàn Kiếm, Thành phố Hà Nội"),
        m("dn", 40, 16.05, 108.20, "Thành phố Đà Nẵng"), m("dl", 400, 11.94, 108.45, "Lâm Đồng"), m("sg", 401, 10.78, 106.70),
        m("np", 402), m("hn3", 800, 21.0305, 105.8505),
    )

    @Test
    fun `memories near each other share a place and far ones do not`() {
        val w = threadWorld(trip, year)
        assertEquals(trip.size, w.cards.size)
        val byId = w.cards.associateBy { it.memory.id }
        assertEquals(byId.getValue("hn").place, byId.getValue("hn2").place)
        assertEquals(byId.getValue("hn").place, byId.getValue("hn3").place)
        assertTrue(byId.getValue("hn").place != byId.getValue("dn").place)
        // Four located places (Ha Noi, Da Nang, Da Lat, Sai Gon) plus one pad for the memory without a place.
        assertEquals(5, w.places.size)
        assertEquals(1, w.places.count { !it.located })
        assertEquals(3, w.places[byId.getValue("hn").place].count)
        assertEquals("Thành phố Hà Nội", w.places[byId.getValue("hn").place].name)
    }

    @Test
    fun `time rises and ranks run from 0 to 1 in order`() {
        val w = threadWorld(trip.shuffled(kotlin.random.Random(4)), year)
        val ids = w.cards.map { it.memory.id }
        assertEquals(listOf("hn", "hn2", "dn", "dl", "sg", "np", "hn3"), ids)
        for (i in 1 until w.cards.size) {
            assertTrue(w.cards[i].y > w.cards[i - 1].y)
            assertTrue(w.cards[i].t > w.cards[i - 1].t)
        }
        assertEquals(0f, w.cards.first().t)
        assertEquals(1f, w.cards.last().t)
        assertEquals(w.height, w.cards.last().y, 1e-4f)
        // A long gap rises more than a short one.
        val c = w.cards
        assertTrue(c[3].y - c[2].y > c[1].y - c[0].y)
    }

    @Test
    fun `the map keeps directions - Ha Noi north of Sai Gon, Da Lat east of Sai Gon`() {
        val w = threadWorld(trip, year)
        val p = w.cards.associateBy { it.memory.id }.mapValues { w.places[it.value.place] }
        assertTrue(p.getValue("hn").z < p.getValue("sg").z) // north is −z
        assertTrue(p.getValue("dl").x > p.getValue("sg").x)
    }

    @Test
    fun `pads never overlap and every card sits inside the world`() {
        val many = (0 until 30).map { i -> m("m$i", i.toLong(), 10.0 + (i % 6) * 0.004, 106.0 + (i % 5) * 0.004) }
        val w = threadWorld(many, year)
        for (i in w.places.indices) for (j in i + 1 until w.places.size) {
            val a = w.places[i]; val b = w.places[j]
            assertTrue(hypot(a.x - b.x, a.z - b.z) >= a.radius + b.radius + CARD * 1.3f - 0.02f)
        }
        assertTrue(w.cards.all { hypot(it.x, it.z) < w.radius })
    }

    @Test
    fun `at most THREAD_MAX newest awake memories`() {
        val many = (0 until 70).map { m("m$it", it.toLong(), 10.0, 106.0) } + m("sealed", 100, sealed = true)
        val w = threadWorld(many, year)
        assertEquals(THREAD_MAX, w.cards.size)
        assertEquals("m69", w.cards.last().memory.id)
        assertEquals("m${70 - THREAD_MAX}", w.cards.first().memory.id)
        assertFalse(w.cards.any { it.memory.id == "sealed" })
    }

    @Test
    fun `empty and single worlds`() {
        assertTrue(threadWorld(emptyList(), year).cards.isEmpty())
        val one = threadWorld(listOf(m("a", 1)), year)
        assertEquals(1, one.cards.size)
        assertEquals(1f, one.cards[0].t)
        assertEquals(0, one.cardAt(0f))
        assertEquals(2, one.thread.size)
    }

    @Test
    fun `year floors begin at each new year`() {
        val w = threadWorld(trip, year)
        assertEquals(listOf(2000, 2001, 2002), w.years.map { it.year })
        val firstOf2001 = w.cards.first { year(it.memory.createdAtMillis) == 2001 }
        assertEquals(firstOf2001.t, w.years[1].t)
        assertTrue(w.years[1].y < firstOf2001.y)
    }

    @Test
    fun `the thread starts on the ground, passes every card and follows now`() {
        val w = threadWorld(trip, year)
        assertEquals(0f, w.thread.first()[1], 0.06f)
        for (c in w.cards) assertTrue(w.thread.any { abs(it[0] - c.x) < 1e-3f && abs(it[1] - (c.y - CARD / 2f)) < 1e-3f && abs(it[3] - c.t) < 1e-4f })
        for (i in 1 until w.thread.size) assertTrue(w.thread[i][3] >= w.thread[i - 1][3])
        val end = w.threadAt(1f)
        assertEquals(w.cards.last().y - CARD / 2f, end[1], 1e-3f)
        assertEquals(w.cards.size - 1, w.cardAt(1f))
        assertEquals(0, w.cardAt(0f))
        assertEquals(3, w.cardAt(0.5f))
    }

    @Test
    fun `place names are shortened to their widest part`() {
        assertEquals("Thành phố Hồ Chí Minh", shortPlaceName("Phường Bến Nghé, Thành phố Hồ Chí Minh"))
        assertNull(shortPlaceName(null))
        assertNull(shortPlaceName(" , "))
        assertTrue(shortPlaceName("A".repeat(40))!!.length <= 24)
    }

    @Test
    fun `labels go to the busiest named places first`() {
        val places = listOf(ThreadPlace(0f, 0f, 0f, 1, "a", true), ThreadPlace(0f, 0f, 0f, 5, "b", true), ThreadPlace(0f, 0f, 0f, 9, null, true))
        assertEquals(listOf(1, 0), labelledPlaces(places, places.map { it.name }))
    }

    @Test
    fun `the camera looks at its target and a tap finds the card in the middle`() {
        val w = threadWorld(trip, year)
        val card = w.cards[2]
        val orbit = Orbit.at(card, Orbit.overview(w, 0.5f))
        val vp = viewProjection(orbit, 1080, 2160)
        val target = project(vp, 1080, 2160, orbit.x, orbit.y, orbit.z)
        assertNotNull(target)
        assertEquals(540f, target!![0], 1f)
        assertEquals(1080f, target[1], 1f)
        val p = project(vp, 1080, 2160, card.x, card.y, card.z)!!
        assertEquals(540f, p[0], 1f)
        assertTrue(p[1] < 1080f) // the card sits a little above the middle, clear of the card sheet below
        assertEquals(2, pickCard(w, vp, 1080, 2160, p[0] + 5f, p[1] - 5f))
        assertEquals(-1, pickCard(w, vp, 1080, 2160, 5f, 5f))
    }

    @Test
    fun `the overview holds every card on screen`() {
        val w = threadWorld(trip, year)
        for (aspect in listOf(0.45f, 1f, 2f)) {
            val h = 2000
            val wd = (h * aspect).toInt()
            val vp = viewProjection(Orbit.overview(w, aspect), wd, h)
            for (c in w.cards) {
                val p = project(vp, wd, h, c.x, c.y, c.z)
                assertNotNull(p)
                assertTrue("x ${p!![0]} of $wd", p[0] in 0f..wd.toFloat())
                // Clear of the top bar and the time bar.
                assertTrue("y ${p[1]} of $h", p[1] in h * 0.1f..h * 0.72f)
            }
        }
    }

    @Test
    fun `flights ease, yaw goes the short way and flings die out`() {
        assertEquals(0f, ease(0f)); assertEquals(1f, ease(1f)); assertEquals(0.5f, ease(0.5f), 1e-5f)
        val a = Orbit(0f, 0f, 0f, 3.0f, 0f, 5f)
        val b = Orbit(0f, 0f, 0f, -3.0f, 0f, 5f)
        // 3.0 → −3.0 is 0.28 rad forward through π, not 6 rad back.
        assertTrue(abs(a.lerp(b, 1f).yaw - 3.0f) < 0.3f)
        var v = 2f
        var frames = 0
        while (abs(v) > FLING_STOP) { v = flingDecay(v, 1f / 60f); frames++ }
        assertTrue(frames in 30..120)
        assertTrue(replaySeconds(1) == 8f && replaySeconds(100) == 60f)
    }

    @Test
    fun `camera limits keep the world readable`() {
        val w = threadWorld(trip, year)
        val o = Orbit(0f, 0f, 0f, 0f, 3f, 0.1f).clamped(w)
        assertTrue(o.pitch <= 1.35f && o.distance >= 2.2f)
    }
}
