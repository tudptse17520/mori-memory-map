package com.mori.memorymap.feature.capture

import com.mori.memorymap.feature.auth.AuthAccount
import com.mori.memorymap.feature.auth.AuthRepository
import com.mori.memorymap.feature.auth.AuthResult
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.friends.Friend
import com.mori.memorymap.feature.friends.FriendsOverview
import com.mori.memorymap.feature.friends.FriendsRepository
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.memory.CaptureStore
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryDraft
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.MemorySaveResult
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** UI17 G: the camera's top bar and "Lịch sử" badge read real data only (no number when it is not known). */
class CameraPeopleTest {
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    private class Memories(list: List<Memory>) : MemoryRepository {
        override val memories = MutableStateFlow<List<Memory>?>(list)
        override val saved = MutableSharedFlow<Memory>()
        override suspend fun save(draft: MemoryDraft): MemorySaveResult = MemorySaveResult.NotAvailable
        override fun photo(memory: Memory): File? = null
    }

    private class Auth(val session: Boolean) : AuthRepository {
        override suspend fun register(name: String, email: String, password: CharSequence) = AuthResult.Success
        override suspend fun signIn(email: String, password: CharSequence) = AuthResult.Success
        override suspend fun signInWithGoogle() = AuthResult.Success
        override suspend fun requestPasswordReset(email: String) = AuthResult.Success
        override fun hasActiveSession() = session
        override suspend fun account() = if (session) AuthAccount("Lan Anh Trần", "lan@example.test") else null
    }

    private class People(val result: FriendsResult<FriendsOverview>) : FriendsRepository {
        var asked = 0
        override suspend fun overview(): FriendsResult<FriendsOverview> { asked++; return result }
        override suspend fun createInvite() = error("unused")
        override suspend fun redeem(input: String) = error("unused")
        override suspend fun accept(pairId: String) = error("unused")
        override suspend fun remove(pairId: String) = error("unused")
        override suspend fun share(friend: Friend, draft: com.mori.memorymap.feature.friends.ShareDraft) = error("unused")
        override suspend fun revoke(shareId: String) = error("unused")
        override suspend fun setHidden(shareId: String, hidden: Boolean) = error("unused")
        override suspend fun revokeSharesOf(memoryId: String) = error("unused")
    }

    private fun camera(auth: AuthRepository?, friends: FriendsRepository?, list: List<Memory> = emptyList()) =
        CaptureViewModel(Memories(list), CaptureStore(Files.createTempDirectory("cap").toFile()),
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), Dispatchers.Unconfined, auth, friends,
            clock = { now })

    @Test
    fun signedInShowsTheInitialsAndTheRealFriendCount() {
        val friends = People(FriendsResult.Ok(FriendsOverview(friends = listOf(Friend("p1", "u1", "Bình"),
            Friend("p2", "u2", "Chi")))))
        val state = camera(Auth(true), friends).state.value
        assertEquals("LT", state.initials)
        assertEquals(2, state.friendCount)
        assertEquals(listOf("Bình", "Chi"), state.friends?.map { it.name }) // the drop-down list
    }

    @Test
    fun signedOutOrAFailedReadShowsNoNumberAndAsksNothing() {
        val friends = People(FriendsResult.Ok(FriendsOverview()))
        val guest = camera(Auth(false), friends).state.value
        assertNull(guest.friendCount)
        assertNull(guest.initials)
        assertEquals(0, friends.asked)
        val failed = camera(Auth(true), People(FriendsResult.Failed(CloudFailure.Offline))).state.value
        assertNull(failed.friendCount)
    }

    @Test
    fun theHistoryBadgeCountsMemoriesOfTheLastSevenDays() {
        val list = listOf(Memory("a", now - day, "a.jpg"), Memory("b", now - 3 * day, "b.jpg"),
            Memory("c", now - 30 * day, "c.jpg"))
        assertEquals(2, camera(null, null, list).state.value.recentCount)
    }
}
