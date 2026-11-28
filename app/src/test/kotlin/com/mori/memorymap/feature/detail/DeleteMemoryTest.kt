package com.mori.memorymap.feature.detail

import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.friends.Friend
import com.mori.memorymap.feature.friends.FriendsOverview
import com.mori.memorymap.feature.friends.FriendsRepository
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.friends.Invite
import com.mori.memorymap.feature.friends.RedeemResult
import com.mori.memorymap.feature.friends.ShareDraft
import com.mori.memorymap.feature.friends.ShareRevocations
import com.mori.memorymap.feature.memory.CaptureStore
import com.mori.memorymap.feature.memory.LocalMemoryRepository
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryIndexCodec
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI17 C: deleting a memory is atomic, leaves no orphan, and queues the revocation of its shares. */
class DeleteMemoryTest {
    private val dir: File = Files.createTempDirectory("mori-delete").toFile()
    private val root = File(dir, "memories")

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun seeded(failWrites: () -> Boolean = { false }): LocalMemoryRepository {
        val list = listOf(Memory("a", 2, "a.jpg", title = "A", extraPhotos = listOf("a-1.jpg")), Memory("b", 1, "b.jpg"))
        File(root, "photos").mkdirs()
        File(root, "index.json").writeText(MemoryIndexCodec.encode(list))
        list.flatMap { it.photoFiles }.forEach { File(root, "photos/$it").writeText("jpeg") }
        return LocalMemoryRepository(root, CaptureStore(File(dir, "capture")), io = Dispatchers.Unconfined,
            replace = { part, target ->
                if (failWrites()) throw IOException("disk full")
                Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }).also { runBlocking { it.load() } }
    }

    @Test
    fun aDeletedMemoryAndAllItsPhotosAreGoneAfterARestart() = runBlocking {
        val repo = seeded()
        assertTrue(repo.delete("a"))
        assertEquals(listOf("b"), repo.memories.value!!.map { it.id })
        assertFalse(File(root, "photos/a.jpg").exists())
        assertFalse(File(root, "photos/a-1.jpg").exists())
        assertTrue(File(root, "photos/b.jpg").exists())
        val again = LocalMemoryRepository(root, CaptureStore(File(dir, "capture")), io = Dispatchers.Unconfined)
        again.load()
        assertEquals(listOf("b"), again.memories.value!!.map { it.id })
        assertFalse(repo.delete("a")) // already gone
        assertFalse(repo.delete("missing"))
    }

    @Test
    fun aFailedIndexWriteDeletesNothing() = runBlocking {
        var fail = false
        val repo = seeded { fail }
        fail = true
        assertFalse(repo.delete("a"))
        assertEquals(listOf("a", "b"), repo.memories.value!!.map { it.id })
        assertTrue(File(root, "photos/a.jpg").exists())
        assertTrue(File(root, "photos/a-1.jpg").exists())
        assertTrue(MemoryIndexCodec.decode(File(root, "index.json").readText()).any { it.id == "a" })
    }

    @Test
    fun theDetailAsksFirstDeletesThenLeaves() = runBlocking {
        val repo = seeded()
        val deleted = mutableListOf<String>()
        val vm = MemoryDetailViewModel("a", repo, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            afterDelete = { deleted += it })
        vm.confirmDelete() // not asked yet: nothing
        assertEquals(DeleteStep.Closed, vm.deletion.value)
        assertEquals(2, repo.memories.value!!.size)
        vm.askDelete()
        assertEquals(DeleteStep.Confirm, vm.deletion.value)
        vm.keep()
        assertEquals(DeleteStep.Closed, vm.deletion.value)
        vm.askDelete()
        vm.confirmDelete()
        assertEquals(DeleteStep.Deleted, vm.deletion.value)
        assertEquals(listOf("a"), deleted)
        assertEquals(MemoryDetailState.NotFound, vm.state.value)
    }

    @Test
    fun aFailedDeletionIsSaidAndCanBeRetried() = runBlocking {
        var fail = true
        val repo = seeded { fail }
        val deleted = mutableListOf<String>()
        val vm = MemoryDetailViewModel("a", repo, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            afterDelete = { deleted += it })
        vm.askDelete()
        vm.confirmDelete()
        assertEquals(DeleteStep.Failed, vm.deletion.value)
        assertTrue(deleted.isEmpty())
        fail = false
        vm.confirmDelete()
        assertEquals(DeleteStep.Deleted, vm.deletion.value)
    }

    private class Friends : FriendsRepository {
        var fail = false
        val revoked = mutableListOf<String>()
        override suspend fun createInvite() = FriendsResult.Ok(Invite("ABCDEFGH2345", 0))
        override suspend fun redeem(input: String) = RedeemResult.NotUsable
        override suspend fun overview() = FriendsResult.Ok(FriendsOverview())
        override suspend fun accept(pairId: String) = FriendsResult.Ok(Unit)
        override suspend fun remove(pairId: String) = FriendsResult.Ok(Unit)
        override suspend fun share(friend: Friend, draft: ShareDraft) = FriendsResult.Ok(Unit)
        override suspend fun revoke(shareId: String) = FriendsResult.Ok(Unit)
        override suspend fun setHidden(shareId: String, hidden: Boolean) = FriendsResult.Ok(Unit)
        override suspend fun revokeSharesOf(memoryId: String): FriendsResult<Int> =
            if (fail) FriendsResult.Failed(CloudFailure.Offline) else { revoked += memoryId; FriendsResult.Ok(1) }
    }

    @Test
    fun sharesOfADeletedMemoryAreRevokedEvenAfterOfflineAndRestart() = runBlocking {
        val file = File(dir, "cloud/pending-revocations")
        val friends = Friends().apply { fail = true }
        var signedIn = false
        val sleeps = mutableListOf<Long>()
        val queue = ShareRevocations(file, friends, canUse = { signedIn }, sleep = { sleeps += it })
        queue.add("a")
        queue.add("a") // once
        queue.add("../x") // never a path
        assertEquals(listOf("a"), queue.pending())
        assertEquals(0, queue.processOnce()) // no session that used Friends: nothing sent
        signedIn = true
        queue.process(attempts = 2) // offline: kept, retried with backoff
        assertEquals(listOf("a"), queue.pending())
        assertEquals(listOf(5_000L, 10_000L), sleeps)
        friends.fail = false
        val restarted = ShareRevocations(file, friends, canUse = { signedIn })
        assertEquals(listOf("a"), restarted.pending())
        restarted.process()
        assertTrue(restarted.pending().isEmpty())
        assertEquals(listOf("a"), friends.revoked)
    }
}
