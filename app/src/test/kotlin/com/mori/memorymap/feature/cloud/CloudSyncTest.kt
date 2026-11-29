package com.mori.memorymap.feature.cloud

import com.mori.memorymap.feature.memory.CaptureStore
import com.mori.memorymap.feature.memory.LocalMemoryRepository
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryIndexCodec
import com.mori.memorymap.feature.memory.MemoryLocation
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI16 C6: mapping, rounding, the sync policy, retries, and "off means no Firestore request". */
class CloudSyncTest {
    private val dir: File = Files.createTempDirectory("mori-cloud").toFile()
    private val root = File(dir, "memories")
    private val uid = "uidA"

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    /** In-memory stand-in for Firestore: counts every call, can fail on demand. */
    private class FakeStore : CloudMemoryStore {
        val docs = linkedMapOf<String, CloudMemory>()
        var calls = 0
        var failWith: CloudFailure? = null

        private fun call() {
            calls++
            failWith?.let { throw CloudStoreException(it) }
        }

        override suspend fun list(uid: String): List<CloudMemory> { call(); return docs.values.toList() }
        override suspend fun put(uid: String, memory: CloudMemory) { call(); docs[memory.id] = memory }
        override suspend fun delete(uid: String, id: String) { call(); docs.remove(id) }
        override suspend fun deleteAll(uid: String) { call(); docs.clear() }
    }

    private fun memory(id: String, created: Long, updated: Long? = null, title: String = id, photos: Int = 1) = Memory(
        id = id, createdAtMillis = created, photoFile = "$id.jpg", title = title,
        location = MemoryLocation(10.7769, 106.7009, 5f), placeName = "Quận 1",
        extraPhotos = (1 until photos).map { "$id-$it.jpg" }, updatedAtMillis = updated,
    )

    private fun repository(vararg memories: Memory): LocalMemoryRepository {
        root.mkdirs()
        File(root, "index.json").writeText(MemoryIndexCodec.encode(memories.toList()))
        File(root, "photos").mkdirs()
        memories.flatMap { it.photoFiles }.forEach { File(root, "photos/$it").writeText("jpeg") }
        return LocalMemoryRepository(root, CaptureStore(File(dir, "capture")), io = Dispatchers.Unconfined)
            .also { runBlocking { it.load() } }
    }

    private fun state() = CloudLocalState(File(dir, "cloud"))

    private fun sync(repo: LocalMemoryRepository, store: () -> CloudMemoryStore, local: CloudLocalState = state(),
        account: String? = uid, sleeps: MutableList<Long> = mutableListOf()) =
        CloudSync(repo, store, local, { account }, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            clock = { 42L }, sleep = { sleeps += it })

    @Test
    fun onlyRoundedMetadataLeavesTheDevice() {
        val cloud = memory("m1", 100, photos = 3).toCloud()
        assertEquals(10.78, cloud.latitude!!, 0.0)
        assertEquals(106.7, cloud.longitude!!, 0.0)
        assertEquals(3, cloud.photoCount)
        assertEquals("m1.jpg", cloud.coverPhotoId)
        assertEquals(100L, cloud.localUpdatedAt)
        val fields = cloud.toFields()
        assertEquals(setOf("title", "note", "capturedAt", "location", "placeName", "photoCount", "coverPhotoId",
            "version", "localUpdatedAt"), fields.keys)
        assertEquals(mapOf("lat" to 10.78, "lon" to 106.7), fields["location"])
        assertFalse("no accuracy, no photo bytes", fields.values.any { it is ByteArray })
        assertEquals(-10.78, roundCoordinate(-10.7769), 0.0)
        assertEquals(0.01, roundCoordinate(0.005), 0.0)
        // Without a location, no location field at all.
        assertFalse("location" in memory("m2", 1).copy(location = null, placeName = null).toCloud().toFields())
        // Round trip; another version or a missing field is not read as a memory.
        assertEquals(cloud, cloudMemoryOf("m1", fields))
        assertNull(cloudMemoryOf("m1", fields + ("version" to 2L)))
        assertNull(cloudMemoryOf("m1", fields - "capturedAt"))
    }

    @Test
    fun aCloudVersionKeepsLocalPhotosAndExactPointOrComesWithoutPhotos() {
        val local = memory("m1", 100, photos = 2)
        val newer = local.toCloud().copy(title = "Đổi tên", localUpdatedAt = 200)
        val merged = newer.toLocal(local)
        assertEquals("Đổi tên", merged.title)
        assertEquals(local.photoFiles, merged.photoFiles)
        assertEquals(local.location, merged.location) // same rounded point: the exact one is kept
        assertEquals(200L, merged.updatedAtMillis)
        val elsewhere = newer.copy(id = "m9").toLocal(null)
        assertEquals("m1.jpg", elsewhere.photoFile) // a file this device does not have: placeholder
        assertEquals(MemoryLocation(10.78, 106.7, null), elsewhere.location)
    }

    @Test
    fun theNewerVersionWinsAndNothingLocalIsDeletedByTheCloud() {
        val a = memory("a", 10)
        val b = memory("b", 10, updated = 50)
        val c = memory("c", 10)
        val remote = listOf(
            b.toCloud().copy(localUpdatedAt = 40), // older in the cloud: upload b
            c.toCloud().copy(localUpdatedAt = 60, title = "c2"), // newer in the cloud: apply locally
            memory("d", 5).toCloud(), // made elsewhere, never synced here: add locally
            memory("e", 5).toCloud(), // synced before, gone locally: delete in the cloud
        )
        val actions = planSync(listOf(a, b, c), remote, synced = mapOf("e" to 5L, "z" to 1L))
        assertEquals(listOf("Upload a", "Upload b", "ApplyLocal c", "ApplyLocal d", "DeleteRemote e"),
            actions.map { "${it::class.simpleName} ${it.id}" })
        assertEquals(c, (actions[2] as SyncAction.ApplyLocal).overwritten)
        assertNull((actions[3] as SyncAction.ApplyLocal).overwritten)
        // A memory missing from the cloud after a sync is uploaded again, never deleted here.
        assertEquals(listOf("Upload a"), planSync(listOf(a), emptyList(), mapOf("a" to 10L)).map { "Upload ${it.id}" })
        assertEquals(emptyList<SyncAction>(), planSync(listOf(a), listOf(a.toCloud()), emptyMap()))
        assertEquals(mapOf("a" to 10L, "b" to 50L, "c" to 60L, "d" to 5L), ledgerAfter(listOf(a, b, c), actions))
    }

    @Test
    fun retriesBackOffFromFiveSecondsToFifteenMinutes() {
        assertEquals(listOf(0L, 5_000L, 10_000L, 20_000L, 40_000L),
            (0..4).map(::retryDelayMillis))
        assertEquals(15 * 60_000L, retryDelayMillis(9))
        assertEquals(15 * 60_000L, retryDelayMillis(1_000))
    }

    @Test
    fun offMeansFirestoreIsNeverCreatedAndNeverCalled() = runBlocking {
        var created = 0
        val store = FakeStore()
        val repo = repository(memory("a", 1))
        val engine = sync(repo, { created++; store })
        engine.start()
        engine.poke()
        assertNull(engine.syncOnce())
        assertEquals(SyncStatus.Off, engine.status.value)
        assertEquals(0, created)
        assertEquals(0, store.calls)
        // Signed out: cannot be turned on, still nothing created.
        val guest = sync(repo, { created++; store }, account = null)
        assertFalse(guest.setEnabled(true))
        assertNull(guest.syncOnce())
        assertEquals(0, created)
        assertEquals(0, store.calls)
    }

    @Test
    fun onUploadsPullsLogsConflictsAndSavesTheLedger() = runBlocking {
        val store = FakeStore()
        store.docs["c"] = memory("c", 10).toCloud().copy(title = "từ máy khác", localUpdatedAt = 99)
        store.docs["n"] = memory("n", 7).toCloud()
        val local = state()
        val repo = repository(memory("a", 10), memory("c", 10))
        val engine = sync(repo, { store }, local)
        assertTrue(engine.setEnabled(true))
        assertNull(engine.syncOnce())
        assertEquals(SyncStatus.Synced(42L), engine.status.value)
        assertEquals(setOf("a", "c", "n"), store.docs.keys)
        val here = repo.memories.value!!.associateBy { it.id }
        assertEquals("từ máy khác", here.getValue("c").title)
        assertEquals(listOf("c.jpg"), here.getValue("c").photoFiles) // photos kept
        assertEquals(setOf("a", "c", "n"), here.keys)
        assertEquals(1, local.conflicts(uid).size) // the replaced local "c" is kept in the log
        assertTrue(local.conflicts(uid).single().contains("\"title\":\"c\""))
        assertEquals(mapOf("a" to 10L, "c" to 99L, "n" to 7L), local.ledger(uid))
        // A second pass has nothing to do but read once.
        val before = store.calls
        assertNull(engine.syncOnce())
        assertEquals(before + 1, store.calls)
    }

    @Test
    fun refusedOrOfflineKeepsLocalDataAndRetriesWithBackoff() = runBlocking {
        val store = FakeStore().apply { failWith = CloudFailure.PermissionDenied }
        val sleeps = mutableListOf<Long>()
        val repo = repository(memory("a", 10), memory("b", 11))
        val engine = sync(repo, { store }, sleeps = sleeps)
        engine.setEnabled(true)
        assertEquals(CloudFailure.PermissionDenied, engine.syncOnce())
        assertEquals(SyncStatus.Waiting(CloudFailure.PermissionDenied, 0), engine.status.value)
        assertEquals(2, repo.memories.value!!.size)
        // The loop: two failures (refused, then offline), then success; waits 5 s then 10 s.
        var failuresLeft = 2
        val flaky = object : CloudMemoryStore by store {
            override suspend fun list(uid: String): List<CloudMemory> {
                if (failuresLeft-- > 0) throw CloudStoreException(if (failuresLeft == 1) CloudFailure.PermissionDenied
                    else CloudFailure.Offline)
                store.failWith = null
                return store.list(uid)
            }
        }
        val looping = sync(repo, { flaky }, sleeps = sleeps)
        looping.start()
        looping.poke()
        assertEquals(listOf(5_000L, 10_000L), sleeps)
        assertTrue(looping.status.value is SyncStatus.Synced)
        assertEquals(setOf("a", "b"), store.docs.keys)
        assertEquals(2, repo.memories.value!!.size)
    }

    @Test
    fun turningOffStopsAndADeletedMemoryLeavesTheCloud() = runBlocking {
        val store = FakeStore()
        val repo = repository(memory("a", 10), memory("b", 11))
        val local = state()
        val engine = sync(repo, { store }, local)
        engine.setEnabled(true)
        engine.syncOnce()
        assertEquals(setOf("a", "b"), store.docs.keys)
        // "b" deleted on this device (the index rewritten without it): the next pass deletes the cloud copy.
        File(root, "index.json").writeText(MemoryIndexCodec.encode(listOf(memory("a", 10))))
        repo.load()
        engine.syncOnce()
        assertEquals(setOf("a"), store.docs.keys)
        assertTrue(engine.setEnabled(false))
        val calls = store.calls
        engine.syncOnce()
        assertEquals(SyncStatus.Off, engine.status.value)
        assertEquals(calls, store.calls)
        assertFalse(local.isEnabled(uid))
        assertTrue("the account used the cloud: account deletion must clean it", local.wasUsed(uid))
    }

    @Test
    fun theIndexKeepsTheChangeTimeAndAnUnchangedIndexIsUnchanged() {
        val plain = memory("a", 10)
        assertFalse(MemoryIndexCodec.encode(listOf(plain)).contains("updatedAt"))
        val changed = plain.copy(updatedAtMillis = 77)
        assertEquals(listOf(changed), MemoryIndexCodec.decode(MemoryIndexCodec.encode(listOf(changed))))
        assertEquals(10L, plain.localUpdatedAt)
        assertEquals(77L, changed.localUpdatedAt)
        val repo = LocalMemoryRepository(File(dir, "m2"), CaptureStore(File(dir, "c2")), io = Dispatchers.Unconfined,
            now = { 500L })
        runBlocking {
            File(dir, "m2").mkdirs()
            File(dir, "m2/index.json").writeText(MemoryIndexCodec.encode(listOf(plain.copy(placeName = null))))
            repo.load()
            assertTrue(repo.setPlaceName("a", "Quận 1"))
        }
        assertEquals(500L, repo.memories.value!!.single().updatedAtMillis)
    }
}
