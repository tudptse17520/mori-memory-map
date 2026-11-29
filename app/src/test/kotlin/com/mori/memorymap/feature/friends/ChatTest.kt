package com.mori.memorymap.feature.friends

import com.mori.memorymap.feature.cloud.CloudFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import kotlinx.coroutines.cancel
import org.junit.Test

/** Owner request 2026-11-04: text chat with an accepted friend. */
class ChatTest {
    private class Fake : ChatRepository {
        val feed = MutableStateFlow<ChatFeed>(ChatFeed.Loading)
        val removals = mutableListOf<Pair<String, Boolean>>()
        override suspend fun removeMessage(pairId: String, messageId: String, forEveryone: Boolean): FriendsResult<Unit> {
            removals += messageId to forEveryone
            return fail?.let { FriendsResult.Failed(it) } ?: FriendsResult.Ok(Unit)
        }
        val sent = mutableListOf<String>()
        val replyIds = mutableListOf<String>()
        val replyTargets = mutableListOf<String>()
        val memoryTargets = mutableListOf<Pair<String, String?>>()
        var historical: ChatMessage? = null
        var requestedWindow = 0L
        override suspend fun sendReply(pairId: String, id: String, target: String, text: String, photo: ByteArray?): FriendsResult<Unit> {
            replyIds += id
            replyTargets += target
            return send(pairId, text)
        }
        var fail: CloudFailure? = null
        override fun messages(pairId: String, limit: Long): Flow<ChatFeed> {
            requestedWindow = limit
            val original = historical
            if (limit > 200 && original != null) return MutableStateFlow(
                ChatFeed.Ready(listOf(original) + (feed.value as ChatFeed.Ready).messages))
            return feed
        }
        override suspend fun windowForMessage(pairId: String, id: String) = 240L.takeIf { historical?.id == id }
        override suspend fun sendMemoryReply(pairId: String, id: String, source: String, title: String?, text: String,
            photo: ByteArray?): FriendsResult<Unit> {
            memoryTargets += source to title
            return send(pairId, text)
        }
        override suspend fun send(pairId: String, text: String): FriendsResult<Unit> =
            fail?.let { FriendsResult.Failed(it) } ?: FriendsResult.Ok(Unit).also { sent += text }
    }

    private class People : FriendsRepository {
        val shares = MutableStateFlow<List<SharedMemory>>(emptyList())
        override fun pairShares(pairId: String) = shares
        override suspend fun overview(): FriendsResult<FriendsOverview> =
            FriendsResult.Ok(FriendsOverview(friends = listOf(Friend("a_b", "b", "Bình"))))
        override suspend fun createInvite() = error("unused")
        override suspend fun redeem(input: String) = error("unused")
        override suspend fun accept(pairId: String) = error("unused")
        override suspend fun remove(pairId: String) = error("unused")
        override suspend fun share(friend: Friend, draft: ShareDraft) = error("unused")
        override suspend fun revoke(shareId: String) = error("unused")
        override suspend fun setHidden(shareId: String, hidden: Boolean) = error("unused")
        override suspend fun revokeSharesOf(memoryId: String) = error("unused")
    }

    @Test
    fun aQuoteOpensAnOlderWindowAndReportsUnavailableMessages() {
        val chat = Fake()
        chat.historical = ChatMessage("older", false, "Older message", 1L, false)
        chat.feed.value = ChatFeed.Ready(listOf(ChatMessage("recent", true, "Recent reply", 2L, false, replyTo = "older")))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val vm = ChatViewModel(chat, People(), "a_b", scope = scope)
            vm.jumpToQuote("m:older")
            assertEquals(240L, chat.requestedWindow)
            assertEquals("older", (vm.state.value.feed as ChatFeed.Ready).messages.first().id)
            assertEquals("m:older", vm.state.value.quoteJump)
            vm.finishedQuoteJump("m:older")
            assertNull(vm.state.value.quoteJump)
            vm.jumpToQuote("m:removed")
            assertNull(vm.state.value.quoteJump)
            assertEquals(1, vm.state.value.quoteUnavailable)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun replyingToAMemoryKeepsItsTitleAndIdentifier() {
        val chat = Fake()
        val people = People()
        people.shares.value = listOf(SharedMemory("share", "a_b", true, "Bình", "Đi chơi", null,
            0, null, null, null, null, false, sentAtMillis = 4))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val vm = ChatViewModel(chat, people, "a_b", scope = scope)
            vm.selectMemoryReply("share")
            assertEquals("s:share", vm.state.value.replyTo)
            vm.draft.edit { append("Đẹp quá") }
            vm.send()
            assertEquals(listOf("share" to "Đi chơi"), chat.memoryTargets)
            assertEquals(listOf("Đẹp quá"), chat.sent)
            assertNull(vm.state.value.replyTo)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun removalRespectsSenderAndOnlyClearsTheReplyAfterSuccess() {
        val chat = Fake()
        val vm = ChatViewModel(chat, People(), "a_b", scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        val mine = ChatMessage("mine", true, "one", 1L, false)
        val theirs = ChatMessage("theirs", false, "two", 2L, false)
        chat.feed.value = ChatFeed.Ready(listOf(mine, theirs))
        vm.selectReply(theirs.id)
        vm.removeMessage(theirs.id, true)
        assertEquals(emptyList<Pair<String, Boolean>>(), chat.removals)
        chat.fail = CloudFailure.Offline
        vm.removeMessage(theirs.id, false)
        assertEquals(theirs.id, vm.state.value.replyTo)
        chat.fail = null
        vm.removeMessage(theirs.id, false)
        assertNull(vm.state.value.replyTo)
        vm.selectReply(mine.id)
        chat.feed.value = ChatFeed.Ready(listOf(mine.copy(text = "", recalled = true), theirs))
        assertNull(vm.state.value.replyTo)
        vm.selectReply(mine.id)
        assertNull(vm.state.value.replyTo)
    }

    @Test
    fun repliesKeepTheirTargetAndOperationOnRetry() {
        val chat = Fake()
        val vm = ChatViewModel(chat, People(), "a_b", scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        chat.feed.value = ChatFeed.Ready(listOf(ChatMessage("m1", false, "", 1L, false, photo = byteArrayOf(1))))
        vm.selectReply("m1")
        vm.draft.edit { append("Here") }
        chat.fail = CloudFailure.Offline
        vm.send()
        assertEquals("m1", vm.state.value.replyTo)
        assertEquals("Here", vm.draft.text.toString())
        chat.fail = null
        vm.send()
        assertEquals(listOf("m1", "m1"), chat.replyTargets)
        assertEquals(1, chat.replyIds.distinct().size)
        assertEquals(listOf("Here"), chat.sent)
        assertNull(vm.state.value.replyTo)
        vm.selectReply("m1")
        vm.selectReply(null)
        vm.sendQuick()
        assertEquals(2, chat.replyIds.size)
    }

    @Test
    fun photoAndQuickRepliesRestoreOnlyInTheOriginalConversation() {
        val store = object : com.mori.memorymap.feature.auth.DraftStore {
            private val values = mutableMapOf<String, String>()
            override fun get(field: String) = values[field]
            override fun set(field: String, value: String) { values[field] = value }
        }
        val chat = Fake()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        fun open(pair: String) = ChatViewModel(chat, People(), pair, scope = scope, drafts = store)
        val vm = open("a_b")
        chat.feed.value = ChatFeed.Ready(listOf(ChatMessage("m1", true, "Hi", 1L, false)))
        vm.selectReply("m1")
        assertNull(open("a_c").state.value.replyTo)
        val restored = open("a_b")
        assertEquals("m1", restored.state.value.replyTo)
        restored.sendPhoto(byteArrayOf(1))
        restored.selectReply("m1")
        restored.sendQuick()
        assertEquals(listOf("m1", "m1"), chat.replyTargets)
        assertNull(open("a_b").state.value.replyTo)
    }

    @Test
    fun onlyNonEmptyMessagesUpToTheLimitAreSendable() {
        assertNull(chatSendable("   "))
        assertNull(chatSendable("x".repeat(CHAT_MAX_CHARS + 1)))
        assertEquals("Chào", chatSendable("  Chào \n"))
    }

    @Test
    fun aSentMessageClearsTheDraftAndAFailedOneKeepsIt() {
        val chat = Fake()
        val vm = ChatViewModel(chat, People(), "a_b", scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        assertEquals("Bình", vm.state.value.friendName)
        chat.feed.value = ChatFeed.Ready(listOf(ChatMessage("1", false, "Hi", 1L, false)))
        assertEquals(1, (vm.state.value.feed as ChatFeed.Ready).messages.size)
        chat.fail = CloudFailure.PermissionDenied
        vm.draft.edit { replace(0, length, "Chào bạn") }
        vm.send()
        assertEquals(CloudFailure.PermissionDenied, vm.state.value.sendFailure)
        assertEquals("Chào bạn", vm.draft.text.toString())
        chat.fail = null
        vm.send()
        assertEquals(listOf("Chào bạn"), chat.sent)
        assertEquals("", vm.draft.text.toString())
        assertNull(vm.state.value.sendFailure)
    }
}
