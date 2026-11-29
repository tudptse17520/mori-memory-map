package com.mori.memorymap.feature.live

import com.mori.memorymap.feature.friends.Friend
import com.mori.memorymap.feature.friends.FriendsOverview
import com.mori.memorymap.feature.friends.FriendsRepository
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.friends.ShareDraft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Audit B6/B7 (2026-11-18): live location keeps following when the friends cannot be read, and says when a consent fails. */
class LivePairSetsTest {
    @Test
    fun unreadableFriendsAreReadAgainNotTreatedAsNone() = runBlocking {
        var calls = 0
        val answers = listOf(null, null, setOf("a_b"))
        val first = withTimeout(2_000) {
            pairSets({ answers[minOf(calls++, answers.lastIndex)] }, refreshMillis = 10_000, firstRetryMillis = 5, maxRetryMillis = 20)
                .take(1).toList()
        }
        assertEquals(listOf(setOf("a_b")), first)
        assertEquals("two failed reads were retried, never emitted as an empty list", 3, calls)
    }

    @Test
    fun aFriendAddedLaterIsFollowedAndUnchangedListsAreNotRepeated() = runBlocking {
        var calls = 0
        val answers = listOf(setOf("a_b"), setOf("a_b"), setOf("a_b", "a_c"))
        val seen = withTimeout(2_000) {
            pairSets({ answers[minOf(calls++, answers.lastIndex)] }, refreshMillis = 5).take(2).toList()
        }
        assertEquals(listOf(setOf("a_b"), setOf("a_b", "a_c")), seen)
    }

    @Test
    fun aConsentThatCannotBeSavedIsShownAsFailed() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var ok = false
        val live = object : LiveLocationRepository {
            override suspend fun setConsent(pairId: String, friendUid: String, untilMillis: Long?) = ok
        }
        val friends = object : FriendsRepository {
            override suspend fun overview() = FriendsResult.Ok(FriendsOverview())
            override suspend fun createInvite() = error("unused")
            override suspend fun redeem(input: String) = error("unused")
            override suspend fun accept(pairId: String) = error("unused")
            override suspend fun remove(pairId: String) = error("unused")
            override suspend fun share(friend: Friend, draft: ShareDraft) = error("unused")
            override suspend fun revoke(shareId: String) = error("unused")
            override suspend fun setHidden(shareId: String, hidden: Boolean) = error("unused")
            override suspend fun revokeSharesOf(memoryId: String) = error("unused")
        }
        val vm = LiveLocationViewModel(live, friends, onSharingChanged = {}, scope = scope)
        val friend = Friend(pairId = "a_b", uid = "b", name = "B")
        vm.share(friend, LiveSpan.Hour)
        delay(20)
        assertTrue(vm.state.value.shareFailed)
        ok = true
        vm.share(friend, LiveSpan.Hour)
        delay(20)
        assertFalse(vm.state.value.shareFailed)
        scope.cancel()
    }
}
