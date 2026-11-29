package com.mori.memorymap.feature.streak

import com.mori.memorymap.R
import com.mori.memorymap.designsystem.FlameMode
import com.mori.memorymap.feature.friends.ChatMessage
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI20.F: the rules written in Figma 448:4503…470:5531. */
class ChatStreakTest {
    private val today = LocalDate.of(2026, 10, 9)
    private val none = ChatDayActivity(mine = false, theirs = false)
    private val mine = ChatDayActivity(mine = true, theirs = false)
    private val both = ChatDayActivity(mine = true, theirs = true)
    private fun back(n: Int) = today.minusDays(n.toLong())
    private fun at(d: LocalDate, h: Int = 12) = LocalDateTime.of(d, java.time.LocalTime.of(h, 0)).atZone(StreakZone).toInstant().toEpochMilli()
    private fun message(id: String, fromMe: Boolean, millis: Long?, pending: Boolean = false) = ChatMessage(id, fromMe, "x", millis, pending)

    @Test
    fun aDayNeedsBothSidesAndOnlyAcknowledgedMessages() {
        val days = chatActivity(listOf(
            message("a", true, at(today)), message("b", false, at(today)),
            message("c", true, at(back(1))),
            message("d", false, at(back(2)), pending = true), message("e", true, at(back(2))),
            message("f", false, null),
        ))
        assertTrue(days[today]!!.complete)
        assertFalse("one way", days[back(1)]!!.complete)
        assertFalse("a pending message does not count", days[back(2)]!!.complete)
    }

    @Test
    fun midnightVietnamSeparatesDays() {
        val days = chatActivity(listOf(message("a", true, at(today, 23)), message("b", false, at(today.plusDays(1), 0))))
        assertFalse(days[today]!!.complete)
    }

    @Test
    fun phasesFollowTheFrames() {
        assertEquals(ChatStreakPhase.Empty, chatStreakSummary(emptyList(), null, today).phase)
        assertEquals(ChatStreakPhase.Waiting, chatStreakSummary(emptyList(), mine, today).phase)
        val first = chatStreakSummary(emptyList(), both, today)
        assertEquals(ChatStreakPhase.Completed, first.phase)
        assertEquals(1, first.current)
        assertEquals(3, first.goal)
        assertFalse(first.unlocked)
        val running = chatStreakSummary((1..5).map(::back), mine, today)
        assertEquals("one side today does not end a run", ChatStreakPhase.AtRisk, running.phase)
        assertEquals(5, running.current)
        val ended = chatStreakSummary((3..7).map(::back), null, today)
        assertEquals(ChatStreakPhase.Ended, ended.phase)
        assertEquals(5, ended.previous)
    }

    @Test
    fun theBadgeUnlocksAtThreeDays() {
        fun summary(n: Int) = chatStreakSummary((1 until n).map(::back), both, today)
        assertEquals("0/3", chatBadgeWords(chatStreakSummary(emptyList(), null, today)))
        assertEquals("2/3", chatBadgeWords(summary(2)))
        assertEquals("3", chatBadgeWords(summary(3)))
        assertEquals(3, summary(3).goal)
        assertEquals(7, summary(4).goal)
        assertEquals("!", chatBadgeWords(chatStreakSummary((1..5).map(::back), none, today)))
    }

    /** Owner 2026-11-11: as long as both write every day, the streak keeps growing. */
    @Test
    fun aChatStreakHasNoEnd() {
        val summary = chatStreakSummary((1 until 800).map(::back), both, today)
        assertEquals(800, summary.current)
        assertEquals(1095, summary.goal)
        assertEquals("800", chatBadgeWords(summary))
        assertEquals(FlameMode.Lit, chatFlameMode(summary))
    }

    @Test
    fun theWordsFollowTheFrames() {
        fun copy(n: Int) = chatHomeCopy(chatStreakSummary((1 until n).map(::back), both, today))
        assertEquals(R.string.chat_streak_head_1, copy(1).headline)
        assertEquals(2, copy(1).noteArg)
        assertEquals(R.string.chat_streak_head_3, copy(3).headline)
        assertEquals(R.string.chat_streak_head_active, copy(5).headline)
        assertEquals(R.string.chat_streak_head_7, copy(7).headline)
        assertEquals(ChatHomeAction.Conversation, chatHomeCopy(chatStreakSummary(emptyList(), mine, today)).action)
    }

    @Test
    fun theFlameBurnsByState() {
        assertEquals(FlameMode.Out, chatFlameMode(chatStreakSummary(emptyList(), mine, today)))
        assertEquals(FlameMode.Low, chatFlameMode(chatStreakSummary((1..5).map(::back), mine, today)))
        assertEquals(FlameMode.Lit, chatFlameMode(chatStreakSummary(emptyList(), both, today)))
    }

    @Test
    fun theLogKeepsDaysWithoutAnyMessageText() {
        assertNull(chatActivity(emptyList())[today])
        assertEquals("both", CHAT_DAY_MARK)
    }
}
