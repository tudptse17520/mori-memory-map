package com.mori.memorymap.feature.friends

import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner 2026-12-03: the group chat redesign's rules for unread, polls, "Đã xem", mentions and the conversation's lines. */
class GroupChatsTest {
    private fun post(id: String, uid: String, at: Long, body: String = "hi", pending: Boolean = false) =
        GroupMessage(id, uid, uid, body, null, false, emptyMap(), at, pending = pending)

    private fun room(members: List<Pair<String, Long>>, createdAt: Long = 0L) = GroupRoom(
        "g1234567890123456789", "", members.first().first,
        members.map { (uid, at) -> GroupMember(uid, uid.replaceFirstChar(Char::uppercase), Timestamp(at / 1000, 0)) },
        emptySet(), "me", true, true, false, null, createdAt)

    @Test
    fun unreadIsSomeoneElsesNewerMessageOrMyOwnMark() {
        assertTrue(groupUnread(post("a", "an", 200), "me", 100, false))
        assertFalse(groupUnread(post("a", "me", 200), "me", 100, false))
        assertFalse(groupUnread(post("a", "an", 100), "me", 100, false))
        assertTrue(groupUnread(null, "me", 0, true))
        assertFalse(groupUnread(null, "me", 0, false))
    }

    @Test
    fun pollTallyCountsPeopleAndOptionsAndVotesToggle() {
        val poll = GroupPoll(listOf("A", "B", "C"), multi = true)
        val (counts, voters) = pollTally(poll, mapOf("an" to listOf(0, 2), "binh" to listOf(2), "x" to listOf(9)))
        assertEquals(listOf(1, 0, 2), counts)
        assertEquals(2, voters)
        assertEquals(listOf(1), nextVote(listOf(0), 1, multi = false))
        assertEquals(listOf(0, 1), nextVote(listOf(0), 1, multi = true))
        assertNull(nextVote(listOf(1), 1, multi = false))
    }

    @Test
    fun seenSitsUnderTheLastMessageEachOtherMemberRead() {
        val messages = listOf(post("a", "me", 100), post("b", "an", 200), post("c", "me", 300), post("d", "me", 400, pending = true))
        val seen = seenBy(messages, mapOf("an" to 350L, "binh" to 150L, "me" to 999L), listOf("me", "an", "binh", "chi"), "me")
        assertEquals(mapOf("c" to listOf("an"), "a" to listOf("binh")), seen)
    }

    @Test
    fun mentionsAreFoundAndTheTypedOneIsOffered() {
        val text = "@An Nhiên ơi, gọi @Bình nhé"
        val ranges = mentionRanges(text, listOf("An", "An Nhiên", "Bình"))
        assertEquals(listOf(0..8, 18..22), ranges)
        assertEquals("Bì", mentionQuery("gọi @Bì"))
        assertEquals("", mentionQuery("@"))
        assertNull(mentionQuery("mail@abc"))
        assertNull(mentionQuery("không có"))
    }

    @Test
    fun blankGroupNamesUseTheMembersNames() {
        val r = room(listOf("an" to 0L, "me" to 0L, "binh" to 0L))
        assertEquals("An, Binh", groupTitle(r))
        assertEquals("Nhóm", groupTitle(r.copy(name = "Nhóm")))
    }

    @Test
    fun linesGroupRunsAndMarkJoinsAndQuietHours() {
        val r = room(listOf("me" to 0L, "an" to 0L, "binh" to 10 * 60_000L))
        val m = listOf(post("a", "me", 1_000), post("b", "me", 2_000), post("c", "an", 3_000), post("d", "an", 2 * 60 * 60_000L))
        val lines = groupLines(m, r, emptyMap(), complete = true)
        val kinds = lines.map { line ->
            when (line) {
                is GroupLine.Day -> "day"
                is GroupLine.Event -> "event:${line.who}"
                is GroupLine.Post -> "${line.message.id}${if (line.first) "F" else ""}${if (line.last) "L" else ""}"
            }
        }
        assertEquals(listOf("day", "event:me", "aF", "bL", "cFL", "event:binh", "day", "dFL"), kinds)
    }
}
