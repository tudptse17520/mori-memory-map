package com.mori.memorymap.feature.plus.jar

import com.mori.memorymap.feature.memory.Capsule
import com.mori.memorymap.feature.memory.Memory
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FireflyJarTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val now = LocalDate.of(2026, 11, 17).atStartOfDay(zone).toInstant().toEpochMilli()
    private fun m(id: String, day: LocalDate, capsule: Capsule? = null) =
        Memory(id, day.atStartOfDay(zone).toInstant().toEpochMilli(), "$id.jpg", capsule = capsule)

    @Test
    fun `the newest awake memories are the fireflies, newer ones brighter, coloured by season`() {
        val list = (1..80).map { m("p$it", LocalDate.of(2025, 1, 1).plusDays(it * 7L)) } +
            m("sealed", LocalDate.of(2026, 11, 1), Capsule(1, Long.MAX_VALUE))
        val flies = jarFireflies(list, now, zone)
        assertEquals(JAR_MAX_FIREFLIES, flies.size)
        assertTrue(flies.none { it.memoryId == "sealed" })
        assertEquals("p80", flies.first().memoryId)
        assertTrue(flies.first().glow > flies.last().glow)
        assertTrue(jarFireflies(list, now, zone) { it.id != "p80" }.none { it.memoryId == "p80" })
        assertEquals(160f, seasonHue(1), 0f)
        assertEquals(55f, seasonHue(7), 0f)
    }

    @Test
    fun `a firefly flashes now and then, and glows low and steady asleep`() {
        val fly = Firefly("a", 42, 55f, 1f, 3_000, 0f)
        val samples = (0 until 3_000 step 50).map { fireflyLight(fly, it.toLong(), 0f) }
        assertTrue(samples.max() > 0.9f)
        assertTrue(samples.min() < 0.35f)
        val asleep = (0 until 3_000 step 50).map { fireflyLight(fly, it.toLong(), 1f) }
        assertTrue(asleep.all { kotlin.math.abs(it - 0.3f) < 1e-4f })
    }

    @Test
    fun `fireflies never leave the glass, even shaken and tilted, and sink when they rest`() {
        val flies = (0 until 40).map { Firefly("f$it", it * 7919, 55f, 1f, 3_000, 0f) }
        val swarm = JarSwarm(flies)
        var t = 0f
        repeat(600) { k ->
            if (k % 120 == 0) swarm.shake(1.5f)
            if (k == 300) swarm.lure(0.1f, 0.1f)
            swarm.step(1 / 60f, t, if (k < 300) 1f else -1f, 0.5f, 0f)
            t += 1 / 60f
            for (i in flies.indices) {
                assertTrue(swarm.y[i] in 0f..1f)
                assertTrue(kotlin.math.abs(swarm.x[i] - 0.5f) <= jarHalfWidth(swarm.y[i]) + 1e-4f)
            }
        }
        repeat(600) { swarm.step(1 / 60f, t, 0f, 0f, 1f); t += 1 / 60f }
        assertTrue(swarm.y.average() > 0.85)
    }

    @Test
    fun `the jar is narrow at its neck and full below its shoulders`() {
        assertEquals(JAR_NECK_HALF, jarHalfWidth(0f), 1e-6f)
        assertEquals(0.5f, jarHalfWidth(JAR_SHOULDER), 1e-6f)
        assertTrue(jarHalfWidth(JAR_SHOULDER / 2) in JAR_NECK_HALF..0.5f)
    }
}
