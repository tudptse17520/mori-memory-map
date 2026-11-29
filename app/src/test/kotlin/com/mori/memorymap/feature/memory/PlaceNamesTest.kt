package com.mori.memorymap.feature.memory

import com.mori.memorymap.feature.detail.MemoryDetailViewModel
import com.mori.memorymap.feature.search.SearchOutcome
import com.mori.memorymap.feature.search.searchMemories
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaceNamesTest {
    @get:Rule val temp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val located = Memory("m1", 1_793_145_600_000, "m1.jpg", location = MemoryLocation(10.85, 106.77, 4f))
    @After fun close() { scope.cancel() }

    private class Store(initial: List<Memory>?) : MemoryRepository {
        override val memories = MutableStateFlow(initial)
        override val saved = MutableSharedFlow<Memory>(extraBufferCapacity = 8)
        val writes = mutableListOf<Pair<String, String>>()
        var failWrite = false
        override suspend fun save(draft: MemoryDraft) = MemorySaveResult.NotAvailable
        override fun photo(memory: Memory): File? = null
        override suspend fun setPlaceName(id: String, name: String): Boolean {
            if (failWrite) throw IOException("test storage failure")
            writes += id to name
            memories.value = memories.value?.map { if (it.id == id) it.copy(placeName = name) else it }
            return true
        }
    }

    @Test fun administrativeNamesUseTwoDistinctNonBlankPartsInOrder() {
        assertEquals("Linh Xuân, Thủ Đức", placeNameOf(PlaceParts(" Linh Xuân ", "Thủ Đức", "Thủ Đức", "Hồ Chí Minh")))
        assertEquals("Thủ Đức, Hồ Chí Minh", placeNameOf(PlaceParts(" ", "Thủ Đức", "THỦ ĐỨC", "Hồ Chí Minh")))
        assertEquals("Hồ Chí Minh", placeNameOf(PlaceParts(adminArea = "Hồ Chí Minh")))
        assertNull(placeNameOf(PlaceParts()))
    }

    @Test fun legacyIndexWithoutPlaceNameStillReadsAndWritesTheSameEntryAsVersion2() {
        val old = """{"version":1,"memories":[{"id":"m1","createdAt":1,"photo":"m1.jpg","title":null,"note":null,"audience":"Private","latitude":10.85,"longitude":106.77}]}"""
        val memory = MemoryIndexCodec.decode(old).single()
        assertNull(memory.placeName)
        // UI14 B: the schema is now version 2; a single-photo entry is otherwise written byte for byte as before.
        assertEquals(old.replace("\"version\":1", "\"version\":2"), MemoryIndexCodec.encode(listOf(memory)))
    }

    @Test fun namedIndexRoundTripsUnicodeEscapingAndExactCoordinates() {
        val memory = located.copy(placeName = "Phường \"Linh Xuân\", Thủ Đức")
        val json = MemoryIndexCodec.encode(listOf(memory))
        assertTrue(json.contains("\"placeName\":"))
        assertEquals(listOf(memory), MemoryIndexCodec.decode(json))
        assertFalse(MemoryIndexCodec.encode(listOf(located.copy(location = null, placeName = "ignored"))).contains("placeName"))
    }

    @Test fun searchIncludesFoldedPlaceNameAndPreservesAllWordsSubstringRule() {
        val memory = located.copy(title = "Biển", placeName = "Phường Linh Xuân, Thủ Đức")
        assertEquals(SearchOutcome.Results(listOf(memory)), searchMemories(listOf(memory), "bien thu duc"))
        assertEquals(SearchOutcome.Results(listOf(memory)), searchMemories(listOf(memory), "linh xua"))
        assertEquals(SearchOutcome.Results(emptyList()), searchMemories(listOf(memory), "linh ha noi"))
        assertEquals(SearchOutcome.Results(emptyList()), searchMemories(listOf(located), "thu duc"))
    }

    @Test fun successWritesOnceAndStartIsSubscribedBeforeFirstSaveEvent() = runBlocking {
        val store = Store(listOf(located))
        var calls = 0
        val namer = PlaceNamer(store, PlaceNameSource { _, _ -> calls++; "Thủ Đức" }, scope)
        namer.start(); namer.start()
        store.saved.emit(located)
        assertEquals(1, calls)
        assertEquals(listOf("m1" to "Thủ Đức"), store.writes)
    }

    @Test fun inFlightRequestsAreCoalescedAndKnownOrUnlocatedMemoriesAreSkipped() = runBlocking {
        val result = CompletableDeferred<String?>()
        var calls = 0
        val namer = PlaceNamer(Store(listOf(located)), PlaceNameSource { _, _ -> calls++; result.await() }, scope)
        assertFalse(namer.request(located.copy(location = null)))
        assertFalse(namer.request(located.copy(placeName = "Thủ Đức", placeDetail = "123 Võ Văn Ngân, Linh Chiểu")))
        assertTrue(namer.request(located))
        assertFalse(namer.request(located))
        assertEquals(1, calls)
        result.complete(null)
        Unit
    }

    /** Owner request 2026-11-09: a memory that has only its area name is asked for the address once per run. */
    @Test fun aNamedMemoryIsAskedForItsAddressOncePerRun() = runBlocking {
        var calls = 0
        val named = located.copy(placeName = "Thủ Đức")
        val namer = PlaceNamer(Store(listOf(named)), PlaceNameSource { _, _ -> calls++; null }, scope)
        assertTrue(namer.request(named))
        assertFalse(namer.request(named))
        assertEquals(1, calls)
    }

    @Test fun nullAndExceptionLeaveTheNameUnknownAndPermitAnExplicitLaterRetry() {
        for (source in listOf(PlaceNameSource { _, _ -> null }, PlaceNameSource { _, _ -> throw IOException() })) {
            val store = Store(listOf(located))
            val namer = PlaceNamer(store, source, scope)
            assertTrue(namer.request(located))
            assertTrue(namer.request(located))
            assertTrue(store.writes.isEmpty())
            assertNull(store.memories.value!!.single().placeName)
        }
    }

    @Test fun timeoutCancelsLookupWithoutWritingOrShowingFailure() = runBlocking {
        val cancelled = CompletableDeferred<Unit>()
        val store = Store(listOf(located))
        val namer = PlaceNamer(store, PlaceNameSource { _, _ ->
            try { awaitCancellation() } finally { cancelled.complete(Unit) }
        }, scope, timeoutMillis = 20)
        assertTrue(namer.request(located))
        withTimeout(2_000) { cancelled.await() }
        assertTrue(store.writes.isEmpty())
        assertNull(store.memories.value!!.single().placeName)
    }

    @Test fun metadataStorageExceptionDoesNotEscapeBackgroundRequest() {
        val store = Store(listOf(located)).apply { failWrite = true }
        val failures = mutableListOf<Throwable>()
        val worker = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + CoroutineExceptionHandler { _, e -> failures += e })
        try {
            assertTrue(PlaceNamer(store, PlaceNameSource { _, _ -> "Thủ Đức" }, worker).request(located))
            assertTrue(failures.isEmpty())
            assertNull(store.memories.value!!.single().placeName)
        } finally { worker.cancel() }
    }

    private fun local(): Pair<LocalMemoryRepository, CaptureStore> {
        val captures = CaptureStore(temp.newFolder("capture"))
        return LocalMemoryRepository(temp.newFolder("memories"), captures, io = Dispatchers.Unconfined) to captures
    }
    private fun draft(captures: CaptureStore, at: Long = 1): MemoryDraft {
        val file = captures.newFile().apply { writeText("test-photo") }
        return MemoryDraft(file.name, at, location = located.location)
    }

    @Test fun durableSaveReturnsWhileGeocoderIsStillWaiting() = runBlocking {
        val (repo, captures) = local(); repo.load()
        val entered = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<String?>()
        PlaceNamer(repo, PlaceNameSource { _, _ -> entered.complete(Unit); answer.await() }, scope).start()
        val saved = withTimeout(2_000) { repo.save(draft(captures)) } as MemorySaveResult.Saved
        withTimeout(2_000) { entered.await() }
        assertFalse(answer.isCompleted)
        assertTrue(repo.photo(saved.memory)!!.isFile)
        assertNull(repo.memories.value!!.single().placeName)
        answer.complete("Thủ Đức")
        assertEquals("Thủ Đức", repo.memories.value!!.single().placeName)
    }

    @Test fun atomicPlaceUpdateSurvivesReloadAndPreservesOtherMemoriesAndCoordinates() = runBlocking {
        val (repo, captures) = local(); repo.load()
        val first = (repo.save(draft(captures)) as MemorySaveResult.Saved).memory
        val second = (repo.save(draft(captures, 2)) as MemorySaveResult.Saved).memory
        assertTrue(repo.setPlaceName(first.id, " Thủ Đức "))
        assertFalse(repo.setPlaceName(first.id, "Overwrite"))
        assertFalse(repo.setPlaceName("missing", "Unknown"))
        repo.load()
        // UI16 C4: the change time is recorded for cloud sync; everything else is as saved.
        val changedAt = repo.memories.value!![1].updatedAtMillis
        assertTrue(changedAt != null && changedAt >= first.createdAtMillis)
        assertEquals(listOf(second, first.copy(placeName = "Thủ Đức", updatedAtMillis = changedAt)), repo.memories.value)
        assertFalse(File(temp.root, "memories/index.json.part").exists())
    }

    @Test fun failedAtomicUpdateLeavesIndexAndPublishedStateUnchanged() = runBlocking {
        val (repo, captures) = local(); repo.load()
        val saved = (repo.save(draft(captures)) as MemorySaveResult.Saved).memory
        val index = File(temp.root, "memories/index.json")
        val before = index.readBytes()
        // A nonempty directory at the temporary-file path makes FileOutputStream fail without changing index.json.
        File(temp.root, "memories/index.json.part").mkdir()
        File(temp.root, "memories/index.json.part/blocker").writeText("test")
        assertFalse(repo.setPlaceName(saved.id, "Thủ Đức"))
        assertArrayEquals(before, index.readBytes())
        assertEquals(listOf(saved), repo.memories.value)
    }

    @Test fun detailRequestsOncePerOpeningDespiteUpdatesAndResume() {
        val store = Store(null)
        var requests = 0
        val requester = PlaceNameRequester { requests++; true }
        val first = MemoryDetailViewModel("m1", store, scope, requester)
        assertEquals(0, requests)
        store.memories.value = listOf(located)
        assertEquals(1, requests)
        store.memories.value = listOf(located.copy(note = "updated"))
        repeat(3) { first.recheckPhoto() }
        assertEquals(1, requests)
        MemoryDetailViewModel("m1", store, scope, requester)
        assertEquals(2, requests)
    }

    @Test fun detailDoesNotRequestForKnownPlaceOrNoLocation() {
        var requests = 0
        val requester = PlaceNameRequester { requests++; true }
        for (memory in listOf(located.copy(placeName = "Thủ Đức", placeDetail = "123 Võ Văn Ngân, Linh Chiểu"), located.copy(location = null))) {
            MemoryDetailViewModel("m1", Store(listOf(memory)), scope, requester)
        }
        assertEquals(0, requests)
    }

    @Test fun legacyBlockingCallCannotDelayTimeoutOrQueueMoreRequests() = runBlocking {
        val executor = Executors.newSingleThreadExecutor()
        val release = CountDownLatch(1)
        val started = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        val lookup = BlockingPlaceLookup(executor)
        try {
            val pending = async { withTimeoutOrNull(100) { lookup.lookup {
                calls.incrementAndGet(); started.complete(Unit); release.await(); "late"
            } } }
            withTimeout(2_000) { started.await() }
            assertNull(withTimeout(2_000) { pending.await() })
            repeat(10) { assertNull(lookup.lookup { calls.incrementAndGet(); "must not run" }) }
            assertEquals(1, calls.get())
        } finally { release.countDown(); executor.shutdownNow() }
    }
}
