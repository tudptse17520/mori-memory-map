package com.mori.memorymap.feature.friends

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner 2026-12-03: one-to-one chat with seen, typing, edits and active status. */
class ChatExtrasTest {
    private fun msg(id: String, mine: Boolean, at: Long?, text: String = "hi", pending: Boolean = false) =
        ChatMessage(id, mine, text, at, pending)

    @Test
    fun typingShowsForSixSecondsAndStopsWhenTheirMessageArrives() {
        assertTrue(stillTyping(10_000, 14_000, null))
        assertFalse(stillTyping(10_000, 17_000, null))
        assertFalse(stillTyping(10_000, 11_000, theirLatest = 10_500))
        assertFalse(stillTyping(null, 1, null))
    }

    @Test
    fun seenSitsUnderTheLastReadMessageOnlyWhenItIsMine() {
        val messages = listOf(msg("a", true, 100), msg("b", false, 200), msg("c", true, 300), msg("d", true, null, pending = true))
        assertEquals("c", seenMessage(messages, 350))
        assertNull(seenMessage(messages, 250)) // their message is the last they read
        assertNull(seenMessage(messages, null))
        assertEquals("a", seenMessage(messages, 150))
    }

    @Test
    fun activeStatusIsInMinutesForADay() {
        assertEquals(0L, activeMinutes(1_000_000, 1_030_000))
        assertEquals(5L, activeMinutes(0, 5 * 60_000 + 10))
        assertNull(activeMinutes(0, 25 * 60 * 60_000L))
        assertNull(activeMinutes(null, 0))
    }

    @Test
    fun onlyMyRecentTextCanBeEdited() {
        assertTrue(canEdit(msg("a", true, 0), 14 * 60_000))
        assertFalse(canEdit(msg("a", true, 0), 16 * 60_000))
        assertFalse(canEdit(msg("a", false, 0), 1))
        assertFalse(canEdit(msg("a", true, 0, text = ""), 1))
        assertFalse(canEdit(ChatMessage("v", true, "", 0, false, voiceMillis = 3, voiceParts = 1), 1))
    }
}
