package com.mori.memorymap.feature.more

import com.mori.memorymap.feature.auth.AuthAccount
import com.mori.memorymap.feature.auth.AuthError
import com.mori.memorymap.feature.auth.AuthRepository
import com.mori.memorymap.feature.auth.AuthResult
import com.mori.memorymap.feature.memory.CaptureStore
import com.mori.memorymap.feature.memory.LocalMemoryRepository
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryDraft
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.MemorySaveResult
import java.io.File
import java.nio.file.Files
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner request 2026-11-04: the screens behind buttons that did nothing yet. */
class MoreScreensTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun at(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 9, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun yearStatisticsCountOnlyThatYear() {
        val list = listOf(
            Memory("a", at(2026, 3, 1), "a.jpg", placeName = "Quận 1", location = MemoryLocation(10.77, 106.7, null),
                extraPhotos = listOf("a-1.jpg"), favorite = true),
            Memory("b", at(2026, 3, 20), "b.jpg", location = MemoryLocation(21.02, 105.85, null)),
            Memory("c", at(2026, 7, 4), "c.jpg"),
            Memory("d", at(2025, 7, 4), "d.jpg"),
        )
        val stats = yearStats(list, 2026, zone)
        assertEquals(3, stats.memories)
        assertEquals(4, stats.photos)
        assertEquals(2, stats.places) // a place name and a rounded location; c has neither
        assertEquals(2, stats.activeMonths)
        assertEquals(3, stats.busiestMonth)
        assertEquals(1, stats.favorites)
        assertEquals(2, stats.perMonth[2])
        assertNull(yearStats(list, 2024, zone).busiestMonth)
    }

    @Test
    fun onThisDayIsTheSameDayInEarlierYearsNewestFirst() {
        val list = listOf(Memory("old", at(2024, 11, 4), "o.jpg"), Memory("last", at(2025, 11, 4), "l.jpg"),
            Memory("today", at(2026, 11, 4), "t.jpg"), Memory("other", at(2025, 11, 5), "x.jpg"))
        assertEquals(listOf("last", "old"), onThisDay(list, at(2026, 11, 4), zone).map { it.id })
    }

    @Test
    fun favouritesAreKeptOnDiskAndListedNewestFirst() = runBlocking {
        val dir = Files.createTempDirectory("fav").toFile()
        val captures = CaptureStore(File(dir, "capture"))
        var n = 0
        val repo = LocalMemoryRepository(File(dir, "m"), captures, newId = { "m${++n}" }, io = Dispatchers.Unconfined)
        repo.load()
        repeat(2) { i ->
            val file = captures.newFile().apply { writeText("photo$i") }
            assertTrue(repo.save(MemoryDraft(file.name, 1_000L + i)) is MemorySaveResult.Saved)
        }
        assertTrue(repo.setFavorite("m1", true))
        val again = LocalMemoryRepository(File(dir, "m"), captures, io = Dispatchers.Unconfined).also { it.load() }
        assertEquals(listOf("m1"), savedMemories(again.memories.value).map { it.id })
        assertTrue(repo.setFavorite("m1", false))
        assertTrue(savedMemories(repo.memories.value).isEmpty())
        assertFalse(repo.setFavorite("missing", true))
    }

    @Test
    fun aCaptureJoinsAnExistingMemoryAsItsLastPhoto() = runBlocking {
        val dir = Files.createTempDirectory("add").toFile()
        val captures = CaptureStore(File(dir, "capture"))
        val repo = LocalMemoryRepository(File(dir, "m"), captures, newId = { "m1" }, io = Dispatchers.Unconfined)
        repo.load()
        val first = captures.newFile().apply { writeText("cover") }
        repo.save(MemoryDraft(first.name, 1_000L))
        val second = captures.newFile().apply { writeText("second") }
        assertTrue(repo.addPhoto("m1", second.name))
        val memory = repo.memories.value!!.single()
        assertEquals(listOf("m1.jpg", "m1-1.jpg"), memory.photoFiles)
        assertEquals(listOf("cover", "second"), repo.photos(memory).map { it.readText() })
        assertFalse(second.exists()) // the pending capture moved into the memory
        assertFalse(repo.addPhoto("m1", "gone.jpg"))
    }

    @Test
    fun aDisplayNameIsSavedOnlyWhenValidAndConfirmed() {
        assertEquals(NameProblem.Empty, nameProblem("   "))
        assertEquals(NameProblem.TooLong, nameProblem("x".repeat(61)))
        assertNull(nameProblem(" Lan "))
        val auth = object : AuthRepository {
            var saved: String? = null
            var fail = false
            override suspend fun register(name: String, email: String, password: CharSequence) = AuthResult.Success
            override suspend fun signIn(email: String, password: CharSequence) = AuthResult.Success
            override suspend fun signInWithGoogle() = AuthResult.Success
            override suspend fun requestPasswordReset(email: String) = AuthResult.Success
            override fun hasActiveSession() = true
            override suspend fun account() = AuthAccount("Lan", "lan@example.test")
            override suspend fun updateDisplayName(name: String): AuthResult =
                if (fail) AuthResult.Failure(AuthError.NotConfigured) else AuthResult.Success.also { saved = name }
        }
        val vm = EditProfileViewModel(auth, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        assertEquals("Lan", vm.name.text.toString())
        vm.name.edit { replace(0, length, "") }
        vm.save()
        assertEquals(NameProblem.Empty, vm.state.value.problem)
        auth.fail = true
        vm.name.edit { replace(0, length, " Lan Anh ") }
        vm.save()
        assertEquals(EditProfileStep.Failed, vm.state.value.step)
        auth.fail = false
        vm.save()
        assertEquals(EditProfileStep.Saved, vm.state.value.step)
        assertEquals("Lan Anh", auth.saved)
    }
}
