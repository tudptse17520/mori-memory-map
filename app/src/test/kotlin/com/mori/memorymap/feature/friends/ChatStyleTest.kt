package com.mori.memorymap.feature.friends

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner 2026-11-16: chat themes, quick reactions and word effects. */
class ChatStyleTest {
    @Test
    fun wordsMatchWithoutMarksOrCaseAndOnlyWhole() {
        assertEquals("chuc mung", foldWords("  Chúc   Mừng "))
        assertEquals("di choi", foldWords("Đi chơi"))
        assertEquals("🎉", wordEffectOf("CHÚC MỪNG nha!!!", emptyList())?.emoji)
        assertEquals("❤️", wordEffectOf("tớ yêu cậu", emptyList())?.emoji)
        assertNull(wordEffectOf("yêucầu", emptyList())) // not a whole word
        assertNull(wordEffectOf("hôm nay trời đẹp", emptyList()))
    }

    @Test
    fun theChatsOwnWordsWinOverMorisDefaults() {
        val own = listOf(WordEffect("yêu", "🦄"), WordEffect("đi biển", null, byteArrayOf(1, 2, 3)))
        assertEquals("🦄", wordEffectOf("yêu lắm", own)?.emoji)
        val sea = wordEffectOf("mai đi biển không?", own)
        assertEquals("đi biển", sea?.word)
        assertTrue(sea?.icon != null)
        assertEquals("🎂", wordEffectOf("sinh nhật vui vẻ", own)?.emoji)
    }

    @Test
    fun emojiOnlyMessagesShowBig() {
        assertTrue(isOnlyEmoji("❤️"))
        assertTrue(isOnlyEmoji("😂😂"))
        assertTrue(isOnlyEmoji("👍🏽"))
        assertTrue(isOnlyEmoji("🫶 ✨ 🔥"))
        assertFalse(isOnlyEmoji("😂😂😂😂"))
        assertFalse(isOnlyEmoji("ok 👍"))
        assertFalse(isOnlyEmoji(""))
    }

    @Test
    fun anUnknownThemeFallsBackToMorisOwnAndIdsAreUnique() {
        assertEquals("mori", chatTheme("nope").id)
        assertEquals("hoian_lantern", chatTheme("hoian_lantern").id)
        assertEquals(ChatThemes.size, ChatThemes.map { it.id }.toSet().size)
        assertTrue(ChatThemes.size >= 24)
        assertTrue(ChatThemes.all { it.id.matches(Regex("^[a-z0-9_]{1,40}$")) }) // what the rules accept
        assertTrue(DefaultQuickReactions.size <= CHAT_QUICK_MAX)
    }

    @Test
    fun aRainStartsGraduallyAndEnds() {
        assertNull(fallingParticle(23, 24, 0f, 1000f, 2000f, 1.2f, 1.6f)) // the last one has not started
        val first = fallingParticle(0, 24, 0.8f, 1000f, 2000f, 1.2f, 1.6f)
        assertTrue(first != null && first.first.y > 0f)
        assertNull(fallingParticle(0, 24, 2.0f, 1000f, 2000f, 1.2f, 1.6f)) // fallen through
    }
}
