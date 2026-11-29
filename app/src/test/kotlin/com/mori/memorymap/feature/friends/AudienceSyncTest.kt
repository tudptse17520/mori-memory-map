package com.mori.memorymap.feature.friends

import com.mori.memorymap.feature.memory.Audience
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner 2026-11-16: who sees a memory works for real. */
class AudienceSyncTest {
    private val an = Friend("a_me", "a", "An")
    private val binh = Friend("b_me", "b", "Bình")

    @Test
    fun openingTheAppWithNewOrCloseFriendsHasNoWorkWithoutAnOldAutomaticShare() {
        for (audience in Audience.entries) assertTrue(legacySharesToWithdraw(
            mapOf("old" to audience, "new" to audience), listOf(an, binh), setOf("b"), emptyList()).isEmpty())
    }

    @Test
    fun narrowingOnlyWithdrawsTrackedOldShares() {
        val ledger = listOf(AudienceEntry("old", "a", "s1"), AudienceEntry("old", "b", "s2"))
        assertEquals(ledger.take(1), legacySharesToWithdraw(mapOf("old" to Audience.CloseFriends),
            listOf(an, binh), setOf("b"), ledger))
        assertEquals(ledger, legacySharesToWithdraw(mapOf("old" to Audience.Private), listOf(an, binh), emptySet(), ledger))
        assertEquals(ledger, legacySharesToWithdraw(emptyMap(), listOf(an, binh), emptySet(), ledger))
    }
}
