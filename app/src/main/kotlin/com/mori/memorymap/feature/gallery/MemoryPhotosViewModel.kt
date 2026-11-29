package com.mori.memorymap.feature.gallery

import com.mori.memorymap.feature.memory.awake
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.PlaceNameRequester
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@Immutable
data class MemoryPhoto(val name: String, val file: File?)
@Immutable
data class MemoryPhotosState(val loading: Boolean = true, val available: Boolean = true, val memory: Memory? = null,
    val photos: List<MemoryPhoto> = emptyList(), val selected: String? = null, val busy: Boolean = false, val failed: Boolean = false)

/** Only names from this memory are selectable. Missing media keeps its position and shows a recoverable placeholder. */
fun selectedPhotoName(saved: String?, names: List<String>): String? = saved?.takeIf { it in names } ?: names.firstOrNull()

class MemoryPhotosViewModel(
    private val id: String, private val repository: MemoryRepository, private val drafts: DraftStore,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val placeNames: PlaceNameRequester? = null,
) : ViewModel(scope) {
    private val mutable = MutableStateFlow(MemoryPhotosState())
    val state: StateFlow<MemoryPhotosState> = mutable.asStateFlow()
    private var askedPlace = false
    init { viewModelScope.launch { repository.memories.collectLatest { load(it?.awake()) } } }

    private suspend fun load(memories: List<Memory>?) {
        val memory = memories?.firstOrNull { it.id == id }
        // The viewer shows the address too: ask for one once per opening, as the Detail screen does.
        if (memory != null && memory.placeDetail == null && !askedPlace) {
            askedPlace = true
            placeNames?.request(memory)
        }
        val photos = withContext(io) {
            if (memory == null) emptyList() else {
                val files = repository.photos(memory).associateBy { it.name }
                memory.photoFiles.distinct().map { MemoryPhoto(it, files[it]) }
            }
        }
        mutable.update { it.copy(loading = false, available = memories != null, memory = memory, photos = photos,
            selected = selectedPhotoName(it.selected ?: drafts.get("photo"), photos.map { p -> p.name })) }
    }
    fun recheck() { viewModelScope.launch { load(repository.memories.value?.awake()) } }
    fun select(name: String) {
        if (mutable.value.photos.none { it.name == name }) return
        drafts.set("photo", name)
        mutable.update { it.copy(selected = name) }
    }
    fun favorite() {
        val s = mutable.value; val memory = s.memory ?: return
        if (s.busy) return
        mutable.update { it.copy(busy = true, failed = false) }
        viewModelScope.launch {
            val saved = repository.setFavorite(id, !memory.favorite)
            mutable.update { it.copy(busy = false, failed = !saved) }
        }
    }
}
