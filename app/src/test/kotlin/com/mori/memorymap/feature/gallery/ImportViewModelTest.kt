package com.mori.memorymap.feature.gallery

import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.memory.ImportDraft
import com.mori.memorymap.feature.memory.ImportResult
import com.mori.memorymap.feature.memory.ImportSource
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryDraft
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.MemorySaveResult
import com.mori.memorymap.feature.permission.PermissionGrant
import java.io.ByteArrayInputStream
import java.io.File
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI14 B: the C.3 → C.4 → save flow over a fake library and store (no Android). */
class ImportViewModelTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val now = 1_793_700_000_000L
    private val day = 86_400_000L

    private class Library(val all: List<LibraryPhoto>, val located: Map<Long, MemoryLocation>) : PhotoLibrary {
        val pages = mutableListOf<Int>()
        var locationAsked: Boolean? = null
        override suspend fun page(offset: Int, limit: Int): List<LibraryPhoto> { pages += offset; return all.drop(offset).take(limit) }
        override suspend fun facts(photo: LibraryPhoto, withLocation: Boolean): PhotoFacts {
            locationAsked = withLocation
            return PhotoFacts(null, if (withLocation) located[photo.id] else null)
        }
        override fun source(photo: LibraryPhoto) = ImportSource(photo.uri) { ByteArrayInputStream(byteArrayOf(1)) }
    }

    private class Store(var result: ImportResult? = null) : MemoryRepository {
        var draft: ImportDraft? = null
        override val memories = MutableStateFlow<List<Memory>?>(emptyList())
        override val saved = MutableSharedFlow<Memory>()
        override suspend fun save(draft: MemoryDraft): MemorySaveResult = MemorySaveResult.NotAvailable
        override fun photo(memory: Memory): File? = null
        override suspend fun import(draft: ImportDraft): ImportResult {
            this.draft = draft
            return result ?: ImportResult.Saved(Memory("m", draft.createdAtMillis, "m.jpg"), skipped = 0)
        }
    }

    private class Drafts : DraftStore {
        val values = mutableMapOf<String, String>()
        override fun get(field: String) = values[field]
        override fun set(field: String, value: String) { values[field] = value }
    }

    private val photos = (1L..130L).map { LibraryPhoto(it, "u$it", now - it * day) }
    private val here = MemoryLocation(11.94, 108.45, null)

    private fun viewModel(library: Library, store: Store = Store(), drafts: DraftStore? = null) =
        ImportViewModel(library, store, drafts, clock = { now }, zone = { zone },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), io = Dispatchers.Unconfined)

    @Test
    fun nothingIsListedWithoutAccessAndPagesLoadOnDemand() {
        val library = Library(photos, emptyMap())
        val vm = viewModel(library)
        vm.access(PermissionGrant.Denied)
        assertTrue(vm.state.value.photos.isEmpty())
        assertFalse(vm.state.value.canBrowse)
        vm.access(PermissionGrant.Full)
        assertEquals(120, vm.state.value.photos.size)
        assertFalse(vm.state.value.endReached)
        vm.loadMore()
        assertEquals(130, vm.state.value.photos.size)
        assertTrue(vm.state.value.endReached)
        vm.loadMore() // past the end: no new query
        assertEquals(listOf(0, 120), library.pages)
    }

    @Test
    fun chipsFilterTheGridAndTheChoiceSurvivesChipsAndProcessDeath() {
        val drafts = Drafts()
        val vm = viewModel(Library(photos, emptyMap()), drafts = drafts)
        vm.access(PermissionGrant.Full)
        vm.chip(TimeChip.ThisWeek)
        assertTrue(vm.shown().size in 1..7)
        vm.toggle(3); vm.toggle(1)
        vm.chip(TimeChip.All)
        assertEquals(listOf(3L, 1L), vm.state.value.selection.ids)
        assertEquals("3,1", drafts.values["selection"])
        val restored = viewModel(Library(photos, emptyMap()), drafts = drafts)
        assertEquals(listOf(3L, 1L), restored.state.value.selection.ids)
    }

    @Test
    fun continueReadsLocationOnlyWithAccessAndTheUserCanRemoveIt() {
        val library = Library(photos, mapOf(2L to here))
        val store = Store()
        val vm = viewModel(library, store)
        vm.access(PermissionGrant.Limited) // a partial grant is enough to browse
        vm.proceed(withLocation = true) // nothing chosen: ignored
        assertEquals(ImportStep.Grid, vm.state.value.step)
        vm.toggle(5); vm.toggle(2)
        vm.proceed(withLocation = true)
        val suggest = vm.state.value.step as ImportStep.Suggest
        assertEquals(true, library.locationAsked)
        assertEquals(2, suggest.suggestion.photos)
        assertEquals(here, suggest.suggestion.location)
        assertTrue(suggest.keepLocation)
        vm.keepLocation(false)
        vm.create()
        assertNull(store.draft!!.location) // removed before saving
        assertEquals(listOf("u5", "u2"), store.draft!!.sources.map { it.key }) // tap order: cover first
        assertEquals(photos[4].takenAtMillis, store.draft!!.createdAtMillis) // the earliest photo
        assertEquals(1, vm.state.value.saved)
        assertTrue(vm.state.value.selection.ids.isEmpty())
    }

    /** UI15 B1: each tap toggles exactly once; repeated, interleaved and paged taps keep "N ảnh đã chọn" = what is saved. */
    @Test
    fun theCountAlwaysMatchesThePhotosThatAreSaved() {
        val store = Store()
        val vm = viewModel(Library(photos, emptyMap()), store)
        vm.access(PermissionGrant.Full)
        vm.toggle(7); vm.toggle(7); vm.toggle(7) // three taps on one photo: chosen, not, chosen
        assertEquals(listOf(7L), vm.state.value.selection.ids)
        vm.toggle(9); vm.loadMore(); vm.toggle(125) // a photo of the next page
        vm.chip(TimeChip.Today); vm.toggle(1); vm.chip(TimeChip.All) // chosen under another chip
        assertEquals(4, vm.state.value.selection.count)
        vm.proceed(withLocation = false)
        assertEquals(4, (vm.state.value.step as ImportStep.Suggest).suggestion.photos)
        vm.create()
        assertEquals(listOf("u7", "u9", "u125", "u1"), store.draft!!.sources.map { it.key })
    }

    /** UI15 B1: a chosen photo that is no longer in the library (Limited selection changed) leaves the count too. */
    @Test
    fun aChosenPhotoThatLeftTheLibraryIsNoLongerCounted() {
        var all = photos.take(10)
        val library = object : PhotoLibrary {
            override suspend fun page(offset: Int, limit: Int) = all.drop(offset).take(limit)
            override suspend fun facts(photo: LibraryPhoto, withLocation: Boolean) = PhotoFacts(null, null)
            override fun source(photo: LibraryPhoto) = ImportSource(photo.uri) { ByteArrayInputStream(byteArrayOf(1)) }
        }
        val store = Store()
        val vm = ImportViewModel(library, store, null, clock = { now }, zone = { zone },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), io = Dispatchers.Unconfined)
        vm.access(PermissionGrant.Limited)
        vm.toggle(2); vm.toggle(4); vm.toggle(6)
        all = all.filter { it.id != 4L } // the user removed photo 4 from Mori's allowed photos
        vm.access(PermissionGrant.Limited) // read again on resume: listed again from the start
        assertEquals(listOf(2L, 6L), vm.state.value.selection.ids)
        vm.proceed(withLocation = false)
        vm.create()
        assertEquals(listOf("u2", "u6"), store.draft!!.sources.map { it.key })
    }

    @Test
    fun withoutLocationAccessNoLocationIsReadAndAFailedSaveStaysOnC4() {
        val library = Library(photos, mapOf(2L to here))
        val store = Store(result = ImportResult.NothingReadable)
        val vm = viewModel(library, store)
        vm.access(PermissionGrant.Full)
        vm.toggle(2)
        vm.proceed(withLocation = false)
        assertEquals(false, library.locationAsked)
        val suggest = vm.state.value.step as ImportStep.Suggest
        assertNull(suggest.suggestion.location)
        assertFalse(suggest.keepLocation)
        vm.create()
        assertEquals(ImportProblem.NothingReadable, vm.state.value.problem)
        assertTrue(vm.state.value.step is ImportStep.Suggest)
        assertEquals(0, vm.state.value.saved)
        vm.backToGrid()
        assertEquals(ImportStep.Grid, vm.state.value.step)
        assertEquals(listOf(2L), vm.state.value.selection.ids)
    }

    @Test
    fun editOnC4AddsTheNameAndNoteAndSavingClearsThem() {
        val store = Store()
        val vm = viewModel(Library(photos, emptyMap()), store, Drafts())
        vm.access(PermissionGrant.Full)
        vm.edit() // on C.3: ignored
        assertEquals(ImportStep.Grid, vm.state.value.step)
        vm.toggle(4); vm.toggle(6)
        vm.proceed(withLocation = false)
        assertFalse((vm.state.value.step as ImportStep.Suggest).editing)
        vm.edit()
        assertTrue((vm.state.value.step as ImportStep.Suggest).editing)
        vm.title.edit { replace(0, length, "Đà Lạt cuối tuần") }
        vm.note.edit { replace(0, length, "  Sương sớm  ") }
        vm.create()
        assertEquals("Đà Lạt cuối tuần", store.draft!!.title)
        assertEquals("  Sương sớm  ", store.draft!!.note) // trimmed by the repository
        assertEquals("", vm.title.text.toString())
        assertEquals("", vm.note.text.toString())
    }

    @Test
    fun c4PhotosCanBeReorderedAndTheFirstBecomesTheCover() {
        assertEquals(listOf(2, 1, 3), moved(listOf(1, 2, 3), 1, 0))
        assertEquals(listOf(1, 2, 3), moved(listOf(1, 2, 3), 5, 0)) // out of range: unchanged
        val store = Store()
        val drafts = Drafts()
        val vm = viewModel(Library(photos, emptyMap()), store, drafts)
        vm.access(PermissionGrant.Full)
        vm.toggle(4); vm.toggle(6); vm.toggle(8)
        vm.proceed(withLocation = false)
        vm.movePhoto(2, 0)
        assertEquals(listOf(8L, 4L, 6L), (vm.state.value.step as ImportStep.Suggest).chosen.map { it.id })
        assertEquals("8,4,6", drafts.values["selection"])
        vm.create()
        assertEquals(listOf("u8", "u4", "u6"), store.draft!!.sources.map { it.key }) // cover first
    }
}
