package com.mori.memorymap.feature.capture

import com.mori.memorymap.feature.memory.Memory
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Owner request 2026-11-04: the camera's "Lịch sử" badge counts memories not seen in the Timeline yet. */
class HistorySeenTest {
    private fun memory(id: String) = Memory(id, 1L, "$id.jpg")

    @Test
    fun theFirstRunCountsNothingThenNewMemoriesUntilTheTimelineIsOpened() {
        val file = Files.createTempDirectory("seen").resolve("history-seen").toFile()
        val seen = HistorySeen(file)
        assertNull(seen.seen.value)
        assertEquals(0, unseenMemoryCount(listOf(memory("a")), seen.seen.value))
        seen.baseline(listOf(memory("a"), memory("b")))
        assertEquals(0, unseenMemoryCount(listOf(memory("a"), memory("b")), seen.seen.value))
        val now = listOf(memory("c"), memory("a"), memory("b"))
        assertEquals(1, unseenMemoryCount(now, seen.seen.value))
        seen.seeAll(now)
        assertEquals(0, unseenMemoryCount(now, HistorySeen(file).seen.value)) // kept after a restart
    }

    @Test
    fun deletedMemoriesAreForgottenAndTheBaselineRunsOnce() {
        val seen = HistorySeen(Files.createTempDirectory("seen").resolve("h").toFile())
        seen.baseline(listOf(memory("a"), memory("b")))
        seen.seeAll(listOf(memory("a")))
        assertEquals(setOf("a"), seen.seen.value)
        seen.baseline(listOf(memory("x"))) // already initialised: no change
        assertEquals(1, unseenMemoryCount(listOf(memory("x")), seen.seen.value))
    }
}
