package com.mori.memorymap.feature.streak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Owner 2026-11-16: the chat-streak reminder only while a streak can still be saved. */
class ChatReminderTest {
    private val today = LocalDate.of(2026, 11, 16)

    @Test
    fun remindsOnlyWhileTheRunIsOpenAndTodayIsIncomplete() {
        val running = setOf(today.minusDays(2), today.minusDays(1))
        assertTrue(shouldRemindChat(running, today, mineToday = true, theirsToday = false))
        assertTrue(shouldRemindChat(running, today, mineToday = false, theirsToday = false))
        assertFalse(shouldRemindChat(running, today, mineToday = true, theirsToday = true))
        assertFalse(shouldRemindChat(running + today, today, mineToday = false, theirsToday = false))
        assertFalse(shouldRemindChat(setOf(today.minusDays(3)), today, mineToday = false, theirsToday = false))
    }

    @Test
    fun codecRoundTripsAndDamagedFilesAreOff() {
        val p = ChatReminderPrefs(on = true)
        assertEquals(p, ChatReminderCodec.decode(ChatReminderCodec.encode(p)))
        assertEquals(p, ChatReminderCodec.decode("true\n07:45\n"))
        assertEquals(ChatReminderPrefs(), ChatReminderCodec.decode("false\n21:15\n"))
        assertEquals(ChatReminderPrefs(), ChatReminderCodec.decode(null))
        assertEquals(ChatReminderPrefs(on = false), ChatReminderCodec.decode("maybe\n99:99\n"))
    }
}
