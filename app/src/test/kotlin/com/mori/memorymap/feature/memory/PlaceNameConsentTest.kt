package com.mori.memorymap.feature.memory

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI17 D: no Geocoder call without the user's yes; asked once; the choice is kept and changeable. */
class PlaceNameConsentTest {
    private class Repo(list: List<Memory>) : MemoryRepository {
        override val memories: StateFlow<List<Memory>?> = MutableStateFlow(list)
        override val saved: SharedFlow<Memory> = MutableSharedFlow()
        val names = mutableMapOf<String, String>()
        override suspend fun save(draft: MemoryDraft) = MemorySaveResult.NotAvailable
        override fun photo(memory: Memory): File? = null
        override suspend fun setPlaceName(id: String, name: String): Boolean { names[id] = name; return true }
    }

    private class Store(var value: PlaceNameConsent = PlaceNameConsent.Unknown) : PlaceNameConsentStore {
        override fun get() = value
        override fun set(consent: PlaceNameConsent) { value = consent }
    }

    private val located = Memory("a", 1, "a.jpg", location = MemoryLocation(10.78, 106.7, 5f))
    private val named = Memory("b", 2, "b.jpg", location = MemoryLocation(21.0, 105.8, 5f), placeName = "Hoàn Kiếm")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Test
    fun nothingIsLookedUpBeforeTheAnswerAndTheQuestionComesOnce() {
        var calls = 0
        val repo = Repo(listOf(located, named))
        val store = Store()
        val namer = PlaceNamer(repo, { _, _ -> calls++; "Quận 1" }, scope, store = store)
        assertFalse(namer.asking.value)
        assertFalse(namer.request(located))
        assertEquals(0, calls)
        assertTrue(namer.asking.value) // the host shows the question
        namer.decide(true)
        assertFalse(namer.asking.value)
        assertEquals(PlaceNameConsent.Allowed, store.value)
        assertEquals(1, calls) // the waiting memory is looked up; the named one is left as it is
        assertEquals(mapOf("a" to "Quận 1"), repo.names)
    }

    @Test
    fun aNoMeansNoCallsAndSettingsCanChangeIt() {
        var calls = 0
        val repo = Repo(listOf(located))
        val store = Store()
        val namer = PlaceNamer(repo, { _, _ -> calls++; "Quận 1" }, scope, store = store)
        namer.request(located)
        namer.decide(false)
        assertEquals(PlaceNameConsent.Denied, namer.consent.value)
        assertFalse(namer.request(located))
        assertFalse("never asked again after an answer", namer.asking.value)
        assertEquals(0, calls)
        namer.decide(true) // Settings → Tên địa điểm
        assertEquals(1, calls)
        // A new process reads the stored choice.
        assertEquals(PlaceNameConsent.Allowed, PlaceNamer(repo, { _, _ -> null }, scope, store = store).consent.value)
    }

    @Test
    fun theChoiceIsKeptInAFile() {
        val dir = Files.createTempDirectory("mori-consent").toFile()
        try {
            val file = File(dir, "place-name-consent")
            assertEquals(PlaceNameConsent.Unknown, FilePlaceNameConsentStore(file).get())
            FilePlaceNameConsentStore(file).set(PlaceNameConsent.Denied)
            assertEquals(PlaceNameConsent.Denied, FilePlaceNameConsentStore(file).get())
            file.writeText("garbage")
            assertEquals(PlaceNameConsent.Unknown, FilePlaceNameConsentStore(file).get())
        } finally {
            dir.deleteRecursively()
        }
    }
}
