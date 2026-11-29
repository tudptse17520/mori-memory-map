package com.mori.memorymap.feature.friends

import org.junit.Assert.assertEquals
import org.junit.Test

/** Owner 2026-11-16: the photo viewer's reactions show each friend once, never me, with the name when known. */
class MemoryReactionsTest {
    @Test
    fun friendsOnlyOncePerPersonWithNames() {
        val perShare = listOf(
            listOf(ShareReaction("me", "❤️", mine = true), ShareReaction("a", "😂", mine = false)),
            listOf(ShareReaction("b", "🔥", mine = false), ShareReaction("a", "😮", mine = false)),
        )
        assertEquals(listOf(MemoryReaction("a", "An", "😂"), MemoryReaction("b", null, "🔥")),
            memoryReactionList(perShare, mapOf("a" to "An")))
    }
}
