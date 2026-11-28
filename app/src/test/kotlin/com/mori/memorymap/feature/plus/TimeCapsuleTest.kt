package com.mori.memorymap.feature.plus

import com.mori.memorymap.feature.memory.Capsule
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryIndexCodec
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.awake
import com.mori.memorymap.feature.memory.capsuleReady
import com.mori.memorymap.feature.memory.countdown
import com.mori.memorymap.feature.memory.sealed
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeCapsuleTest {
    private val dalat = MemoryLocation(11.9404, 108.4583, 5f)
    private fun memory(capsule: Capsule?, location: MemoryLocation? = dalat) = Memory("m", 1L, "m.jpg", location = location, capsule = capsule)

    @Test
    fun `a dated capsule opens on its day, not before`() {
        val m = memory(Capsule(sealedAtMillis = 0, opensAtMillis = 1_000))
        assertFalse(capsuleReady(m, 999, null))
        assertTrue(capsuleReady(m, 1_000, null))
    }

    @Test
    fun `a place capsule opens within 250 m of its place`() {
        val m = memory(Capsule(sealedAtMillis = 0, atPlace = true))
        assertFalse(capsuleReady(m, 5, null))
        assertTrue(capsuleReady(m, 5, MemoryLocation(11.9410, 108.4590, 10f)))
        assertFalse(capsuleReady(m, 5, MemoryLocation(10.7769, 106.7009, 10f)))
    }

    @Test
    fun `an opened capsule is awake and never ready again`() {
        val opened = memory(Capsule(0, 10, openedAtMillis = 20))
        assertFalse(opened.sealed)
        assertFalse(capsuleReady(opened, 100, null))
        val asleep = memory(Capsule(0, 10)).copy(id = "s")
        assertEquals(listOf("m"), listOf(opened, asleep).awake().map { it.id })
    }

    @Test
    fun `the countdown splits days, hours and minutes and stops at zero`() {
        val c = countdown(0, ((2 * 24 + 3) * 60 + 4) * 60_000L + 59_000)
        assertEquals(2, c.days); assertEquals(3, c.hours); assertEquals(4, c.minutes)
        assertEquals(0, countdown(10, 5).days)
    }

    @Test
    fun `a capsule survives the index, others stay byte-identical`() {
        val plain = memory(null)
        assertFalse(MemoryIndexCodec.encode(listOf(plain)).contains("capsule"))
        val sealed = memory(Capsule(7, 9, atPlace = true, openedAtMillis = null))
        assertEquals(sealed.capsule, MemoryIndexCodec.decode(MemoryIndexCodec.encode(listOf(sealed))).single().capsule)
        val opened = memory(Capsule(7, null, openedAtMillis = 11))
        assertEquals(opened.capsule, MemoryIndexCodec.decode(MemoryIndexCodec.encode(listOf(opened))).single().capsule)
    }

    @Test
    fun `the chosen day starts at midnight months later`() {
        val zone = ZoneId.of("Asia/Ho_Chi_Minh")
        assertEquals(LocalDate.of(2027, 11, 12).atStartOfDay(zone).toInstant().toEpochMilli(),
            capsuleDay(LocalDate.of(2026, 11, 12), 12, zone))
    }
}
