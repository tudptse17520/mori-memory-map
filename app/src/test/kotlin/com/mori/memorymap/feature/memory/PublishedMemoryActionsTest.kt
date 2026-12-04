package com.mori.memorymap.feature.memory

import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.friends.FriendsResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PublishedMemoryActionsTest {
    private val first = PublishedMemoryRef("alice", "one", "friendsPins")
    private val second = PublishedMemoryRef("bob", "two", "closePins")

    @Test
    fun replyKeepsItsDraftAndIdAfterFailureAndFollowsTheCorrectPhoto() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val attempts = mutableListOf<Triple<PublishedMemoryRef, String, String>>()
            var answer = CompletableDeferred<FriendsResult<Unit>>()
            val model = PublishedMemoryActionsViewModel({ _, _ -> FriendsResult.Ok(Unit) }, { ref, id, text ->
                attempts += Triple(ref, id, text)
                answer.await()
            }, scope)
            model.edit(second, "Another draft")
            model.edit(first, "  Hello!  ")
            model.send(first)
            model.send(first)
            assertEquals(1, attempts.size)
            assertEquals(first, attempts.first().first)
            assertEquals("Hello!", attempts.first().third)
            assertTrue(model.state.value.getValue(first.key).sending)
            assertFalse(model.state.value.getValue(first.key).sent)
            answer.complete(FriendsResult.Failed(CloudFailure.Offline))
            assertEquals("  Hello!  ", model.state.value.getValue(first.key).draft)

            answer = CompletableDeferred()
            model.send(first)
            assertEquals(attempts.first(), attempts.last())
            answer.complete(FriendsResult.Ok(Unit))
            assertTrue(model.state.value.getValue(first.key).sent)
            assertEquals("", model.state.value.getValue(first.key).draft)
            assertEquals("Another draft", model.state.value.getValue(second.key).draft)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun reactionsAnimateOnlyAfterAcknowledgementAndRepeatedEmojiRemovesIt() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val sent = mutableListOf<String?>()
            var answer = CompletableDeferred<FriendsResult<Unit>>()
            val model = PublishedMemoryActionsViewModel({ _, emoji ->
                sent += emoji
                answer.await()
            }, { _, _, _ -> FriendsResult.Ok(Unit) }, scope)
            model.react(first, "❤️", null)
            model.react(first, "🔥", null)
            assertEquals(listOf("❤️"), sent)
            assertNull(model.state.value.getValue(first.key).burst)
            answer.complete(FriendsResult.Ok(Unit))
            assertEquals("❤️", model.state.value.getValue(first.key).burst?.emoji)

            answer = CompletableDeferred()
            model.react(first, "❤️", null)
            assertEquals(listOf("❤️", null), sent)
            answer.complete(FriendsResult.Ok(Unit))
            val cleared = model.state.value.getValue(first.key)
            assertNull(cleared.selection("❤️"))
            assertNull(cleared.burst)
            model.reactionSynced(first, null)
            assertNull(model.state.value[first.key]?.acknowledged)
        } finally {
            scope.cancel()
        }
    }
}
