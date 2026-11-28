package com.mori.memorymap.feature.friends

import com.mori.memorymap.feature.memory.*
import com.mori.memorymap.feature.cloud.CloudFailure
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class SafetyViewModelTest {
    private val person = Friend("a_b", "b", "Test")
    private class People(private val friends: List<Friend>) : FriendsRepository {
        var relationshipWrites = 0
        override suspend fun overview() = FriendsResult.Ok(FriendsOverview(friends = friends))
        override suspend fun createInvite(): FriendsResult<Invite> = error("unexpected")
        override suspend fun redeem(input: String): RedeemResult = error("unexpected")
        override suspend fun accept(pairId: String): FriendsResult<Unit> { relationshipWrites++; return FriendsResult.Ok(Unit) }
        override suspend fun remove(pairId: String): FriendsResult<Unit> { relationshipWrites++; return FriendsResult.Ok(Unit) }
        override suspend fun share(friend: Friend, draft: ShareDraft): FriendsResult<Unit> = error("unexpected")
        override suspend fun revoke(shareId: String): FriendsResult<Unit> = error("unexpected")
        override suspend fun setHidden(shareId: String, hidden: Boolean): FriendsResult<Unit> = error("unexpected")
        override suspend fun revokeSharesOf(memoryId: String): FriendsResult<Int> = error("unexpected")
    }
    private class Safety : SocialSafetyRepository {
        var values = SafetyLists()
        var loadFailed = false
        var writes = 0
        var pending: CompletableDeferred<FriendsResult<Unit>>? = null
        override suspend fun lists(): FriendsResult<SafetyLists> = if (loadFailed) FriendsResult.Failed(CloudFailure.Offline) else FriendsResult.Ok(values)
        private suspend fun write(): FriendsResult<Unit> { writes++; return pending?.await() ?: FriendsResult.Ok(Unit) }
        override suspend fun saveCloseFriends(selected: Set<String>) = write()
        override suspend fun block(friend: Friend) = write()
        override suspend fun unblock(uid: String) = write()
        override suspend fun report(targetUid: String, reason: ReportReason, shareId: String?) = write()
    }
    @Test fun mapVisibilityIsAtomicAndNeverCallsChatShare() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val c = Friend("a_c", "c", "C")
        val d = Friend("a_d", "d", "D")
        val people = People(listOf(person, c, d))
        val committed = mutableMapOf<String, String>()
        val sent = mutableListOf<String>()
        var offline = true
        val album = object : com.mori.memorymap.feature.map.MapAlbum {
            override suspend fun viewers(id: String) = FriendsResult.Ok(committed.values.toSet())
            override suspend fun publish(draft: ShareDraft, group: Audience, viewers: Set<String>): FriendsResult<Unit> {
                assertEquals("photo", draft.memoryId)
                if (offline) return FriendsResult.Failed(CloudFailure.Offline)
                committed.clear()
                for (uid in viewers) committed[uid] = uid
                sent += viewers
                return FriendsResult.Ok(Unit)
            }
        }
        var audience = Audience.Private
        val memories = object : MemoryRepository by UnconfiguredMemoryRepository {
            override suspend fun setAudience(id: String, audienceValue: Audience): Boolean {
                audience = audienceValue
                return true
            }
        }
        val vm = MemoryRecipients(people, Safety().apply { values = SafetyLists(close = setOf("b", "c")) }, memories,
            album, scope, Dispatchers.Unconfined)
        val memory = Memory("photo", 10, "cover.jpg", location = MemoryLocation(1.0, 2.0, null))
        vm.open(Audience.CloseFriends, null)
        assertEquals(listOf(person, c), vm.state.value.friends)
        assertTrue(vm.state.value.selected.isEmpty())
        vm.toggle("d"); vm.toggle("b"); vm.dismiss()
        assertTrue(committed.isEmpty())
        vm.open(Audience.CloseFriends, null)
        vm.toggle("b"); vm.toggle("c")
        var saves = 0
        vm.confirm(null) { saves++ }; vm.confirm(null) { saves++ }
        assertEquals(1, saves); assertTrue(sent.isEmpty())
        vm.saved(memory)
        assertEquals(CloudFailure.Offline, vm.state.value.failure)
        assertEquals(Audience.Private, audience)
        offline = false
        vm.confirm(memory) { fail() }
        assertEquals(listOf("b", "c"), sent)
        assertEquals(Audience.CloseFriends, audience)
        vm.open(Audience.Friends, memory.copy(audience = audience))
        assertEquals(listOf(person, c, d), vm.state.value.friends)
        assertEquals(setOf("b", "c"), vm.state.value.selected)
        vm.toggle("b")
        vm.confirm(memory.copy(audience = audience)) { fail() }
        assertEquals(setOf("c"), committed.values.toSet())
        vm.open(Audience.Private, memory.copy(audience = audience))
        vm.confirm(memory.copy(audience = audience)) { fail() }
        assertTrue(committed.isEmpty()); assertEquals(Audience.Private, audience)
        scope.cancel()
    }

    @Test fun loadFailureCannotOverwriteAnExistingCloseFriendsListWithEmptyData() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val repository = Safety().also { it.values = SafetyLists(close = setOf("b")); it.loadFailed = true }
        val vm = SafetyViewModel(SafetyPage.CloseFriends, repository, People(listOf(person)), scope = scope)
        vm.refresh(); vm.submit()
        assertFalse(vm.state.value.loaded); assertEquals(0, repository.writes)
        scope.cancel()
    }
    @Test fun pickingAndCancellingDoesNotPublishTheDraft() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val repository = Safety()
        val vm = SafetyViewModel(SafetyPage.CloseFriends, repository, People(listOf(person)), scope = scope)
        vm.refresh(); vm.pick("b")
        assertEquals(setOf("b"), vm.state.value.picked); assertEquals(0, repository.writes)
        val reopened = SafetyViewModel(SafetyPage.CloseFriends, repository, People(listOf(person)), scope = scope)
        reopened.refresh(); assertTrue(reopened.state.value.picked.isEmpty())
        scope.cancel()
    }
    @Test fun slowAndFailedSavesNeverShowSuccessOrSubmitTwiceAndCanRetry() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val repository = Safety().also { it.pending = CompletableDeferred() }
        val vm = SafetyViewModel(SafetyPage.CloseFriends, repository, People(listOf(person)), scope = scope)
        vm.refresh(); vm.pick("b"); vm.submit(); vm.submit(); vm.pick("b")
        assertTrue(vm.state.value.busy); assertEquals(SafetyStep.Edit, vm.state.value.step)
        assertEquals(setOf("b"), vm.state.value.picked); assertEquals(1, repository.writes)
        repository.pending!!.complete(FriendsResult.Failed(CloudFailure.Offline))
        assertFalse(vm.state.value.busy); assertEquals(SafetyStep.Edit, vm.state.value.step)
        repository.pending = null; vm.submit()
        assertEquals(SafetyStep.Done, vm.state.value.step); assertEquals(2, repository.writes)
        scope.cancel()
    }
    @Test fun reportsRequireAReasonAndReviewBeforeServerAcknowledgement() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val repository = Safety().also { it.pending = CompletableDeferred() }
        val vm = SafetyViewModel(SafetyPage.Report, repository, People(listOf(person)), "a_b", scope)
        vm.refresh(); vm.submit(); vm.reason(ReportReason.Spam); vm.submit()
        assertEquals(0, repository.writes)
        vm.review(); vm.submit(); vm.reason(ReportReason.Harassment)
        assertEquals(ReportReason.Spam, vm.state.value.reason); assertEquals(SafetyStep.Review, vm.state.value.step)
        repository.pending!!.complete(FriendsResult.Ok(Unit))
        assertEquals(SafetyStep.Done, vm.state.value.step)
        scope.cancel()
    }
    @Test fun aMissingFriendCannotBeBlockedUsingAnUnverifiedRouteArgument() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val repository = Safety()
        val vm = SafetyViewModel(SafetyPage.Block, repository, People(emptyList()), "a_b", scope)
        vm.refresh(); vm.submit(); assertEquals(0, repository.writes)
        scope.cancel()
    }
    @Test fun unblockingDoesNotRecreateTheFriendshipOrShareAnything() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val blocked = BlockedPerson("b", "Test")
        val repository = Safety().also { it.values = SafetyLists(blocked = listOf(blocked)) }
        val friends = People(emptyList())
        val vm = SafetyViewModel(SafetyPage.BlockedUsers, repository, friends, scope = scope)
        vm.refresh(); vm.selectBlocked(blocked); vm.submit()
        assertTrue(vm.state.value.lists.blocked.isEmpty()); assertEquals(0, friends.relationshipWrites)
        scope.cancel()
    }
}
