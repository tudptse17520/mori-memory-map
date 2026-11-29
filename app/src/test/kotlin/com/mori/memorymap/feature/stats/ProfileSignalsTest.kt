package com.mori.memorymap.feature.stats

import android.app.ApplicationExitInfo
import com.mori.memorymap.feature.memory.Capsule
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.VoiceNote
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileSignalsTest {
    private val today = LocalDate.of(2026, 11, 15)

    @Test
    fun memoryCountsAreCountsOnly() {
        val list = listOf(
            Memory("a", 1, "a.jpg", note = "chữ", location = MemoryLocation(10.0, 106.0, null), extraPhotos = listOf("b.jpg", "c.jpg")),
            Memory("b", 2, "d.jpg", videoFile = "d.mp4", voice = VoiceNote("v.m4a", 1000, "123"), capsule = Capsule(1)),
            Memory("c", 3, "e.jpg", note = "  "),
        )
        val s = ProfileSignals.countMemories(list) { 2048 }
        assertEquals(MemoryStats(memories = 3, photos = 5, videos = 1, voice = 1, notes = 1, places = 1, capsules = 1, storageKb = 6), s)
        assertEquals(setOf("memories", "photos", "videos", "voice", "notes", "places", "capsules", "storageKb"), s.toMap().keys)
    }

    @Test
    fun crashesAndFreezesLandOnTheirDayAndVersion() {
        val zone = ZoneOffset.UTC
        val d14 = LocalDate.of(2026, 11, 14).atTime(23, 0).toInstant(zone).toEpochMilli()
        val d15 = today.atTime(9, 0).toInstant(zone).toEpochMilli()
        val records = listOf(d14 to ApplicationExitInfo.REASON_CRASH, d15 to ApplicationExitInfo.REASON_ANR,
            d15 + 1 to ApplicationExitInfo.REASON_CRASH_NATIVE, d15 + 2 to ApplicationExitInfo.REASON_USER_REQUESTED, 5L to ApplicationExitInfo.REASON_CRASH)
        val delta = ProfileSignals.exits(records, since = 10L, zone = zone) { at -> if (at < d15) 17 else 18 }
        assertEquals(mapOf("2026-11-14_17" to 1L, "2026-11-15_18" to 1L), delta.crashes)
        assertEquals(mapOf("2026-11-15_18" to 1L), delta.anrs)
        assertTrue(delta.sessions.isEmpty())
    }

    @Test
    fun oldDaysAndOverflowArePrunedButNeverWhatIsBeingAdded() {
        val existing = setOf("2026-10-01_16", "2026-10-11_17", "2026-10-12_17", "2026-11-15_18", "junk")
        val delta = HealthDelta(sessions = mapOf("2026-11-15_18" to 1))
        // Window keeps 35 days: 2026-10-12 .. 2026-11-15.
        assertEquals(setOf("2026-10-01_16", "2026-10-11_17", "junk"), ProfileSignals.prune(existing, delta, today))

        val many = (0 until 34).flatMap { listOf("${today.minusDays(it.toLong())}_17", "${today.minusDays(it.toLong())}_18") }.toSet()
        val pruned = ProfileSignals.prune(many, HealthDelta(sessions = mapOf("${today}_19" to 1)), today)
        assertEquals(many.size + 1 - ProfileSignals.MAX_HEALTH_KEYS, pruned.size)
        assertTrue(pruned.all { it.substringBefore('_') <= today.minusDays(4).toString() })
    }

    @Test
    fun deltasAddUp() {
        val a = HealthDelta(sessions = mapOf("k" to 2), crashes = mapOf("k" to 1))
        val b = HealthDelta(sessions = mapOf("k" to 1, "j" to 1), anrs = mapOf("j" to 1))
        val sum = a + b
        assertEquals(mapOf("k" to 3L, "j" to 1L), sum.sessions)
        assertEquals(setOf("k", "j"), sum.keys)
    }
}
