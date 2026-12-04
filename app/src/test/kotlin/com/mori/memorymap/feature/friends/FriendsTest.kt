package com.mori.memorymap.feature.friends

import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryDraft
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.MemorySaveResult
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI16 E6: invite codes, thumbnails, the Friends view models and what their screens claim. */
class FriendsTest {
    private val module = File(System.getProperty("user.dir"))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Test
    fun codesAreLongRandomUnambiguousAndMatchTheRules() {
        val rules = File(module, "../firebase/firestore.rules").readText()
        assertTrue(rules.contains("code.matches('^[A-HJ-NP-Z2-9]{12}$')"))
        val pattern = Regex("^[A-HJ-NP-Z2-9]{12}$")
        var i = 0
        val code = InviteCodes.generate { bound -> (i++ * 7) % bound }
        assertTrue(code, pattern.matches(code))
        repeat(200) { assertTrue(pattern.matches(InviteCodes.generate())) }
        assertEquals(32, InviteCodes.ALPHABET.toSet().size)
        assertFalse(InviteCodes.ALPHABET.any { it in "01OI" })
        assertEquals("ABCDEF-GH2345", InviteCodes.display("ABCDEFGH2345"))
        assertEquals("ABCDEFGH2345", InviteCodes.normalize(" abcdef-gh2345 "))
        assertNull(InviteCodes.normalize("ABCDEFGH234")) // too short
        assertNull(InviteCodes.normalize("ABCDEFGH2340")) // 0 is never in a code
        assertNull(InviteCodes.normalize("a@example.com")) // never an email lookup
        assertEquals(7L * 24 * 3600 * 1000, InviteCodes.LIFETIME_MILLIS)
        assertEquals(pairOf("b", "a"), pairOf("a", "b"))
        assertEquals("a_b", pairOf("b", "a"))
    }

    @Test
    fun aThumbnailFitsNinetyKilobytesOrIsLeftOut() {
        val tried = mutableListOf<Pair<Int, Int>>()
        val bytes = fitThumbnail { side, quality -> tried += side to quality; ByteArray(if (side > 480) 120_000 else 80_000) }
        assertEquals(80_000, bytes!!.size)
        assertEquals(listOf(640 to 80, 640 to 65, 480 to 65), tried)
        assertNull(fitThumbnail { _, _ -> ByteArray(MAX_THUMBNAIL_BYTES + 1) })
        assertNull(fitThumbnail { _, _ -> null }) // unreadable cover: no picture, never a guess
        assertEquals(92_160, MAX_THUMBNAIL_BYTES)
        // EXIF detection: a JPEG with an APP1 "Exif" segment versus one with only JFIF.
        val jfif = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 6) +
            "JFIF".toByteArray() + byteArrayOf(0xFF.toByte(), 0xDA.toByte(), 0, 2)
        val exif = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 0, 10) +
            "Exif".toByteArray() + byteArrayOf(0, 0, 0, 0, 0xFF.toByte(), 0xDA.toByte())
        assertFalse(jpegHasExif(jfif))
        assertTrue(jpegHasExif(exif))
    }

    /** A cloud stand-in: answers from lists, can fail, records what was sent. */
    private class Repo : FriendsRepository {
        var overview = FriendsOverview()
        var fail: CloudFailure? = null
        var redeemResult: RedeemResult = RedeemResult.NotUsable
        val calls = mutableListOf<String>()
        var shared: ShareDraft? = null

        private fun <T> answer(name: String, value: T): FriendsResult<T> {
            calls += name
            return fail?.let { FriendsResult.Failed(it) } ?: FriendsResult.Ok(value)
        }

        override suspend fun createInvite() = answer("create", Invite("ABCDEFGH2345", 99))
        override suspend fun redeem(input: String): RedeemResult { calls += "redeem:$input"; return redeemResult }
        override suspend fun overview() = answer("overview", overview)
        override suspend fun accept(pairId: String) = answer("accept:$pairId", Unit)
        override suspend fun remove(pairId: String) = answer("remove:$pairId", Unit)
        override suspend fun share(friend: Friend, draft: ShareDraft): FriendsResult<Unit> {
            shared = draft
            return answer("share:${friend.pairId}", Unit)
        }
        override suspend fun revoke(shareId: String) = answer("revoke:$shareId", Unit)
        override suspend fun setHidden(shareId: String, hidden: Boolean) = answer("hide:$shareId:$hidden", Unit)
        override suspend fun revokeSharesOf(memoryId: String) = answer("revokeOf:$memoryId", 0)
    }

    private val minh = Friend("a_m", "m", "Minh")
    private fun shared(id: String, incoming: Boolean) = SharedMemory(id, "a_m", incoming, "Minh", "Biển", null, 1,
        "Nha Trang", null, null, null, hidden = false)

    @Test
    fun theFriendsTabKeepsTheLastServerAnswerAndRecoversAfterAnOfflineRefresh() = runBlocking {
        val repo = Repo().apply { overview = FriendsOverview(friends = listOf(minh)) }
        val vm = FriendsViewModel(repo, scope = scope)
        assertEquals(Loaded.Loading, vm.state.value)
        vm.refresh()
        assertEquals(Loaded.Ready(FriendsOverview(friends = listOf(minh))), vm.state.value)
        repo.fail = CloudFailure.Offline
        vm.refresh()
        assertEquals(Loaded.Ready(FriendsOverview(friends = listOf(minh))), vm.state.value)
        assertTrue(vm.reconnecting.value)
        repo.overview = FriendsOverview()
        repo.fail = null
        withTimeout(5_000) { vm.reconnecting.first { !it } }
        assertEquals(Loaded.Ready(FriendsOverview()), vm.state.value)
    }

    @Test
    fun inviteLinkPrefillsTheCodeAndWaitsForConfirmation() {
        val code = "ABCDEFGH2345"
        assertEquals("https://demo-mori.web.app/invite.html#$code", InviteCodes.webLink("demo-mori", code))
        assertEquals("https://demo-mori.web.app/invite.html#$code/plus", InviteCodes.webLink("demo-mori", code, showPlus = true))
        assertEquals(code, InviteCodes.fromAppLink("mori://invite/$code"))
        listOf("mori://invite/$code/extra", "mori://other/$code", "mori://invite/123", "https://invite/$code").forEach {
            assertNull(InviteCodes.fromAppLink(it))
        }
        val repo = Repo()
        val vm = InviteViewModel(repo, scope)
        vm.prefill(code)
        assertEquals(InviteCodes.display(code), vm.code.text.toString())
        assertTrue(repo.calls.isEmpty())
        vm.redeem()
        assertEquals("redeem:" + InviteCodes.display(code), repo.calls.single())
    }

    @Test
    fun inviteCreatesASharedCodeAndRedeemsByCodeOnly() {
        val repo = Repo()
        val vm = InviteViewModel(repo, scope)
        vm.createInvite()
        assertEquals(Invite("ABCDEFGH2345", 99), vm.state.value.invite)
        assertEquals("Mã: ABCDEF-GH2345.", inviteMessage("ABCDEFGH2345", "Mã: %1\$s."))
        vm.code.edit { replace(0, length, "abcdef-gh2345") }
        repo.redeemResult = RedeemResult.Sent("Minh")
        vm.redeem()
        assertEquals(RedeemResult.Sent("Minh"), vm.state.value.redeemed)
        assertEquals("redeem:abcdef-gh2345", repo.calls.last())
        vm.clearResult()
        assertNull(vm.state.value.redeemed)
        repo.fail = CloudFailure.PermissionDenied
        val failing = InviteViewModel(repo, scope)
        failing.createInvite()
        assertEquals(CloudFailure.PermissionDenied, failing.state.value.createFailed)
        assertNull(failing.state.value.invite)
    }

    @Test
    fun onlyAnIncomingRequestIsAcceptedAndAnswersAreShown() {
        val incoming = FriendRequest("a_c", "Chiến", incoming = true)
        val repo = Repo().apply { overview = FriendsOverview(requests = listOf(incoming)) }
        val vm = RequestsViewModel(repo, scope)
        vm.refresh()
        assertEquals(Loaded.Ready(listOf(incoming)), vm.state.value.requests)
        vm.accept(incoming)
        assertEquals(RequestOutcome.Accepted("Chiến"), vm.state.value.outcome)
        assertTrue("accept:a_c" in repo.calls)
        vm.clearOutcome()
        vm.decline(incoming)
        assertEquals(RequestOutcome.Declined("Chiến"), vm.state.value.outcome)
        assertTrue("remove:a_c" in repo.calls)
        repo.fail = CloudFailure.Offline
        vm.accept(incoming)
        assertEquals(RequestOutcome.Failed(CloudFailure.Offline), vm.state.value.outcome)
    }

    @Test
    fun removingAFriendNeedsAConfirmation() {
        val repo = Repo().apply { overview = FriendsOverview(friends = listOf(minh)) }
        val vm = FriendManageViewModel(repo, "a_m", scope)
        vm.refresh()
        assertEquals(Loaded.Ready(minh), vm.state.value.friend)
        vm.remove() // not confirmed: nothing happens
        assertFalse(repo.calls.any { it.startsWith("remove") })
        vm.askRemove()
        vm.keep()
        assertEquals(ManageStep.Manage, vm.state.value.step)
        vm.askRemove()
        vm.remove()
        assertEquals(ManageStep.Removed, vm.state.value.step)
        assertEquals("remove:a_m", repo.calls.last())
        // Someone who is not (or no longer) a friend.
        val other = FriendManageViewModel(repo, "a_x", scope)
        other.refresh()
        assertEquals(Loaded.Ready(null), other.state.value.friend)
    }

    private class Memories(list: List<Memory>) : MemoryRepository {
        override val memories: StateFlow<List<Memory>?> = MutableStateFlow(list)
        override val saved: SharedFlow<Memory> = MutableSharedFlow()
        override suspend fun save(draft: MemoryDraft) = MemorySaveResult.NotAvailable
        override fun photo(memory: Memory): File? = null
    }

    @Test
    fun changingThePreviewNeverSendsThePreviousMemory() {
        val first = Memory("old", 1000, "old.jpg")
        val second = Memory("chosen", 2000, "chosen.jpg")
        val repo = Repo().apply { overview = FriendsOverview(friends = listOf(minh)) }
        val vm = ShareToFriendViewModel(repo, Memories(listOf(first, second)), "a_m", { null }, scope, Dispatchers.Unconfined)
        vm.refresh()
        vm.choose(first)
        assertTrue(vm.back())
        vm.choose(second)
        assertNull(repo.shared)
        vm.send()
        assertEquals(second.id, repo.shared?.memoryId)
    }

    @Test
    fun sharingPreviewsExactlyWhatIsSentWithPreciseLocationOffByDefault() {
        val beach = Memory("m1", 1_000, "m1.jpg", title = "Biển", note = "Chiều", location = MemoryLocation(12.2388,
            109.1967, 5f), placeName = "Nha Trang")
        val repo = Repo().apply { overview = FriendsOverview(friends = listOf(minh)) }
        val vm = ShareToFriendViewModel(repo, Memories(listOf(beach)), "a_m", thumbnail = { ByteArray(10) }, scope,
            io = Dispatchers.Unconfined)
        vm.refresh()
        assertEquals(listOf(beach), vm.state.value.memories)
        vm.send() // nothing chosen yet
        assertNull(repo.shared)
        vm.choose(beach)
        val draft = vm.state.value.draft!!
        assertEquals(ShareStep.Preview, vm.state.value.step)
        assertFalse(draft.preciseLocation)
        assertFalse(draft.sendsLocation)
        assertEquals("Nha Trang", draft.placeName)
        vm.setPrecise(true)
        assertTrue(vm.state.value.draft!!.sendsLocation)
        vm.setPrecise(false)
        vm.send()
        assertEquals(ShareStep.Sent, vm.state.value.step)
        assertFalse("location only when turned on", repo.shared!!.sendsLocation)
        assertEquals(10, repo.shared!!.thumbnail!!.size)
        // A failed send stays on the preview and says why.
        repo.fail = CloudFailure.PermissionDenied
        val again = ShareToFriendViewModel(repo, Memories(listOf(beach)), "a_m", thumbnail = { null }, scope,
            io = Dispatchers.Unconfined)
        repo.fail = null
        again.refresh()
        repo.fail = CloudFailure.PermissionDenied
        again.choose(beach)
        again.send()
        assertEquals(ShareStep.Preview, again.state.value.step)
        assertEquals(CloudFailure.PermissionDenied, again.state.value.failure)
        assertTrue(again.back())
        assertEquals(ShareStep.Choose, again.state.value.step)
    }

    @Test
    fun aRecipientHidesASenderRevokesAndNeitherDoesTheOther() {
        val received = shared("s1", incoming = true)
        val sent = shared("s2", incoming = false)
        val repo = Repo().apply { overview = FriendsOverview(received = listOf(received), sent = listOf(sent)) }
        val inbox = SharedMemoryViewModel(repo, "s1", scope)
        inbox.refresh()
        inbox.askRevoke() // not the sender: no revoke
        assertEquals(SharedStep.View, inbox.state.value.step)
        inbox.setHidden(true)
        assertTrue((inbox.state.value.share as Loaded.Ready).value!!.hidden)
        assertEquals("hide:s1:true", repo.calls.last())
        val outbox = SharedMemoryViewModel(repo, "s2", scope)
        outbox.refresh()
        outbox.setHidden(true) // the sender cannot hide (only the recipient)
        assertFalse(repo.calls.contains("hide:s2:true"))
        outbox.revoke() // not confirmed
        assertFalse(repo.calls.any { it.startsWith("revoke") })
        outbox.askRevoke()
        outbox.revoke()
        assertEquals(SharedStep.Revoked, outbox.state.value.step)
        assertEquals("revoke:s2", repo.calls.last())
        // Revoked or friendship removed: the share cannot be read any more.
        val gone = SharedMemoryViewModel(Repo(), "s9", scope)
        gone.refresh()
        assertEquals(Loaded.Ready(null), gone.state.value.share)
    }

    @Test
    fun theScreensClaimNothingThisBuildDoesNotDo() {
        val strings = File(module, "src/main/res/values/strings.xml").readText()
        val friends = Regex("""<string name="friends_[^"]+">([^<]*)</string>""").findAll(strings).map { it.groupValues[1] }
            .toList()
        assertTrue(friends.size > 80)
        for (forbidden in listOf("email", "Email", "QR", "Tìm tên", "gợi ý", "thông báo đẩy")) {
            assertFalse(forbidden, friends.any { it.contains(forbidden) })
        }
        assertTrue(strings.contains("Bạn bè chỉ thấy những ký ức bạn chia sẻ với họ."))
        assertTrue(strings.contains("Kết bạn bằng mã hoặc liên kết"))
        assertTrue(strings.contains("dưới 90 KB, không kèm thông tin vị trí trong ảnh"))
        assertTrue(strings.contains("<string name=\"friends_precise_off\">Chỉ gửi tên địa điểm</string>"))
        assertEquals(com.mori.memorymap.R.string.friends_redeem_not_usable_body, redeemText(RedeemResult.NotUsable))
        assertEquals(com.mori.memorymap.R.string.friends_failure_offline,
            redeemText(RedeemResult.Failed(CloudFailure.Offline)))
    }
}
