package com.mori.memorymap.feature.friends

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionsTest {
    @Test
    fun `the summary counts each emoji, most used first, mine marked`() {
        val summary = reactionSummary(listOf(
            ShareReaction("a", "😂", false),
            ShareReaction("b", "❤️", false),
            ShareReaction("me", "❤️", true),
        ))
        assertEquals(listOf(Triple("❤️", 2, true), Triple("😂", 1, false)), summary)
        assertTrue(reactionSummary(emptyList()).isEmpty())
    }

    @Test
    fun `Mori's own reactions fly their own way`() {
        assertEquals(BurstStyle.Hearts, burstStyleOf("🫶"))
        assertEquals(BurstStyle.Sparkle, burstStyleOf("✨"))
        assertEquals(BurstStyle.Pin, burstStyleOf("📍"))
        assertEquals(BurstStyle.Float, burstStyleOf("😂"))
    }

    @Test
    fun `a burst's particles appear in turn and are gone after their life`() {
        assertNull("the last particle waits its turn", burstParticle(BurstStyle.Float, 13, 0f, 400f, 400f))
        val rising = burstParticle(BurstStyle.Float, 0, 0.5f, 400f, 400f)!!
        assertTrue("rises from the bottom", rising.first.y < 400f)
        assertNull(burstParticle(BurstStyle.Float, 0, 2f, 400f, 400f))
        val pin = burstParticle(BurstStyle.Pin, 0, 0.9f, 400f, 400f)!!
        assertTrue("pins land in the lower half", pin.first.y > 200f)
    }

    @Test
    fun `quick reactions include the classics and Mori's own`() {
        assertTrue(QuickReactions.containsAll(listOf("❤️", "😂", "😮", "😢", "😡", "👍", "🫶", "✨", "📍")))
        assertTrue(QuickReactions.all { it.length <= REACTION_MAX_CHARS })
    }
}
