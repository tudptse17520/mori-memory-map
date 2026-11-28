package com.mori.memorymap.feature.friends

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Owner 2026-11-16: the Friends tab as conversations, shared memories inside the chat, live photos. */
class ConversationsTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val today = LocalDate.of(2026, 11, 16)
    private fun at(day: LocalDate, hour: Int) = day.atTime(hour, 5).atZone(zone).toInstant().toEpochMilli()

    private val an = Friend("a_me", "a", "An")
    private val binh = Friend("b_me", "b", "Bình")
    private val chi = Friend("c_me", "c", "Chi")

    private fun message(id: String, at: Long?, mine: Boolean = false, text: String = "chào", photo: ByteArray? = null) =
        ChatMessage(id, mine, text, at, pending = at == null, photo = photo)

    private fun share(id: String, pair: String, at: Long, incoming: Boolean, title: String? = "Đà Lạt", hidden: Boolean = false) =
        SharedMemory(id, pair, incoming, "x", title, null, 0L, null, null, null, null, hidden, sentAtMillis = at)

    @Test
    fun searchUsesTheDisplayedNameAndKeepsTheOrder() {
        val friends = listOf(chi, an, binh.copy(name = "Đức Bình"))
        val live = FriendProfile("a", "Đức An", null, 0L, plus = false, birthday = null)
        val rows = conversationRows(friends, mapOf("a" to live), mapOf("b_me" to message("1", 1)), emptyList(), today)
        assertEquals(listOf("Đức Bình", "Đức An"), filterConversations(rows, "  DUC ").map { it.name })
        assertEquals(rows, filterConversations(rows, "  "))
        assertTrue(filterConversations(rows, "unknown").isEmpty())
    }

    @Test
    fun newestConversationFirstThenTheQuietOnesByName() {
        val rows = conversationRows(listOf(chi, an, binh), emptyMap(),
            mapOf("a_me" to message("1", at(today, 9)), "b_me" to message("2", at(today, 11))), emptyList(), today)
        assertEquals(listOf("Bình", "An", "Chi"), rows.map { it.name })
    }

    @Test
    fun aSharedMemoryNewerThanTheLastMessageIsThePreview() {
        val rows = conversationRows(listOf(an), emptyMap(), mapOf("a_me" to message("1", at(today, 9))),
            listOf(share("s", "a_me", at(today, 10), incoming = false)), today)
        assertEquals(ConversationPreview.Memory("Đà Lạt", fromMe = true), rows.single().preview)
        assertEquals(at(today, 10), rows.single().atMillis)
    }

    @Test
    fun thePreviewSaysWhatWasSent() {
        val photo = conversationRows(listOf(an), emptyMap(), mapOf("a_me" to message("1", at(today, 9), mine = true, text = "", photo = byteArrayOf(1))),
            emptyList(), today).single().preview
        assertEquals(ConversationPreview.Photo(fromMe = true), photo)
        val text = conversationRows(listOf(an), emptyMap(), mapOf("a_me" to message("1", at(today, 9), text = "hai\ndòng")), emptyList(), today)
            .single().preview
        assertEquals(ConversationPreview.Text("hai dòng", fromMe = false), text)
        assertEquals(ConversationPreview.None, conversationRows(listOf(an), emptyMap(), emptyMap(), emptyList(), today).single().preview)
    }

    @Test
    fun theLiveProfileWinsAndTheBirthdayShowsOnItsDay() {
        val live = FriendProfile("a", "An Nguyễn", byteArrayOf(1, 2), 42L, plus = false, birthday = "11-16")
        val row = conversationRows(listOf(an), mapOf("a" to live), emptyMap(), emptyList(), today).single()
        assertEquals("An Nguyễn", row.name)
        assertEquals(42L, row.avatarAt)
        assertTrue(row.birthdayToday)
        assertFalse(conversationRows(listOf(an), mapOf("a" to live.copy(birthday = "11-17")), emptyMap(), emptyList(), today)
            .single().birthdayToday)
    }

    @Test
    fun theChatMixesMessagesAndMemoriesInTimeOrder() {
        val items = chatItems(listOf(message("m1", 10L), message("m2", 30L), message("pending", null, mine = true)),
            listOf(share("s1", "a_me", 20L, incoming = true), share("hidden", "a_me", 25L, incoming = true, hidden = true)))
        assertEquals(listOf("m:m1", "s:s1", "m:m2", "m:pending"), items.map { it.key })
    }

    @Test
    fun timesReadLikeAMessagingApp() {
        val days = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
        assertEquals("09:05", conversationTime(at(today, 9), zone, today, "Hôm qua", days))
        assertEquals("Hôm qua", conversationTime(at(today.minusDays(1), 9), zone, today, "Hôm qua", days))
        assertEquals("T4", conversationTime(at(LocalDate.of(2026, 11, 11), 9), zone, today, "Hôm qua", days))
        assertEquals("02/11", conversationTime(at(LocalDate.of(2026, 11, 2), 9), zone, today, "Hôm qua", days))
        assertEquals("02/11/2025", conversationTime(at(LocalDate.of(2025, 11, 2), 9), zone, today, "Hôm qua", days))
        assertEquals("", conversationTime(null, zone, today, "Hôm qua", days))
    }

    @Test
    fun aFriendWithoutAPhotoAlwaysGetsTheSameColours() {
        assertEquals(avatarHues("An"), avatarHues(" an "))
    }
}
