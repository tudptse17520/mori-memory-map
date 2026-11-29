package com.mori.memorymap.feature.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryGroup
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.PlaceNameRequester
import com.mori.memorymap.feature.memory.roundedMemoryLocation
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
sealed interface MemoryDetailState {
    /** The store cannot be read right now (not loaded, damaged index): no claim either way. */
    data object Unavailable : MemoryDetailState

    /** No memory with this id (deleted, or an unknown id from a restored entry). */
    data object NotFound : MemoryDetailState

    data class Ready(val memory: Memory) : MemoryDetailState
}

/** State of D.3 for [id] from the local store. Pure. */
internal fun detailStateOf(memories: List<Memory>?, id: String): MemoryDetailState = when {
    memories == null -> MemoryDetailState.Unavailable
    else -> memories.firstOrNull { it.id == id }?.let { MemoryDetailState.Ready(it) } ?: MemoryDetailState.NotFound
}

/**
 * Coordinates as shown on the detail: rounded to 3 decimals (about 100 m), with the accuracy the OS reported. The stored
 * value is not changed. Pure.
 */
internal fun formatRoundedLocation(location: MemoryLocation): String =
    roundedMemoryLocation(location)

/**
 * D.3 Memory Detail 32:1530 for one saved memory ([id] is the route argument; no session needed: memories stay on this
 * device). Follows the store, so a memory deleted elsewhere turns into [MemoryDetailState.NotFound].
 */
class MemoryDetailViewModel(
    private val id: String,
    private val repository: MemoryRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    placeNames: PlaceNameRequester? = null,
    /** After a deletion on this device (UI17 C): its cloud copy and shares follow ([com.mori.memorymap.feature.cloud.CloudServices]). */
    private val afterDelete: (String) -> Unit = {},
) : ViewModel(scope) {
    val state: StateFlow<MemoryDetailState> = repository.memories.map { detailStateOf(it, id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, detailStateOf(repository.memories.value, id))

    init {
        // A located memory still without an exact address (saved offline, or before this existed) gets one more lookup per opening
        // of this screen: at most once for this ViewModel, never in a loop (UI10 D3).
        if (placeNames != null) {
            viewModelScope.launch {
                val ready = state.first { it is MemoryDetailState.Ready } as MemoryDetailState.Ready
                if (ready.memory.location != null && ready.memory.placeDetail == null) placeNames.request(ready.memory)
            }
        }
    }

    private val photoChecks = MutableStateFlow(0)

    /**
     * The memory's photo file, or null when it is missing or unreadable. Looked up again on every [recheckPhoto] (the
     * screen calls it each time it comes back to the foreground, UI08 D), so a file that came back (or went away) while
     * the detail stayed open shows up without reopening it.
     */
    val photo: StateFlow<File?> = combine(state, photoChecks) { current, _ ->
        (current as? MemoryDetailState.Ready)?.memory?.let(repository::photo)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, (state.value as? MemoryDetailState.Ready)?.memory?.let(repository::photo))

    /** The clip of a video memory (owner request 2026-11-12: tapping the memory plays its video), else null. */
    val video: StateFlow<File?> = combine(state, photoChecks) { current, _ ->
        (current as? MemoryDetailState.Ready)?.memory?.let(repository::video)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, (state.value as? MemoryDetailState.Ready)?.memory?.let(repository::video))

    fun recheckPhoto() {
        photoChecks.update { it + 1 }
    }

    private val deletionStep = MutableStateFlow(DeleteStep.Closed)
    private val groupEditStep = MutableStateFlow(GroupEditStep.Idle)
    val groupEdit: StateFlow<GroupEditStep> = groupEditStep

    /** Assign/remove one group without optimistic success or overlapping index writes. */
    fun toggleGroup(group: MemoryGroup) {
        if (groupEditStep.value == GroupEditStep.Saving || deletionStep.value != DeleteStep.Closed) return
        val memory = repository.memories.value?.firstOrNull { it.id == id } ?: return
        val groups = if (group in memory.groups) memory.groups - group else memory.groups + group
        groupEditStep.value = GroupEditStep.Saving
        viewModelScope.launch {
            groupEditStep.value = if (repository.setGroups(id, groups)) GroupEditStep.Idle else GroupEditStep.Failed
        }
    }

    /**
     * "Lưu vào yêu thích" / "Bỏ khỏi yêu thích" (owner request 2026-11-04, Detail → Tuỳ chọn khác): shown as changed only
     * after the index was written; reuses the group edit's guard so two index writes never overlap.
     */
    /** Who sees this memory (owner 2026-11-16); friends get it or lose it through AudienceSync right after. */
    fun setAudience(audience: com.mori.memorymap.feature.memory.Audience) {
        if (deletionStep.value != DeleteStep.Closed) return
        viewModelScope.launch {
            if (!repository.setAudience(id, audience)) groupEditStep.value = GroupEditStep.Failed
        }
    }

    fun toggleFavorite() {
        if (groupEditStep.value == GroupEditStep.Saving || deletionStep.value != DeleteStep.Closed) return
        val memory = repository.memories.value?.firstOrNull { it.id == id } ?: return
        groupEditStep.value = GroupEditStep.Saving
        viewModelScope.launch {
            groupEditStep.value = if (repository.setFavorite(id, !memory.favorite)) GroupEditStep.Idle else GroupEditStep.Failed
        }
    }

    /** "Viên nang thời gian" (Mori+): seals this memory until [opensAt] (a day) or a return to its place. */
    fun seal(opensAt: Long?, atPlace: Boolean) {
        viewModelScope.launch {
            repository.setCapsule(id, com.mori.memorymap.feature.memory.Capsule(System.currentTimeMillis(), opensAt, atPlace))
        }
    }

    /** Opens the capsule (the memory wakes; when it was opened is kept). */
    fun openCapsule() {
        val capsule = repository.memories.value?.firstOrNull { it.id == id }?.capsule ?: return
        viewModelScope.launch { repository.setCapsule(id, capsule.copy(openedAtMillis = System.currentTimeMillis())) }
    }

    /** Takes the memory out of its capsule without the opening. */
    fun cancelCapsule() {
        viewModelScope.launch { repository.setCapsule(id, null) }
    }

    /** "Nhật ký giọng nói" (Mori+): the spoken note's file, to play. */
    fun voiceFile(memory: Memory): java.io.File? = repository.voice(memory)

    /** Keeps a finished recording as this memory's spoken note (null removes it); [done] says whether it was kept. */
    fun setVoice(recording: java.io.File?, millis: Long, wave: String, done: (Boolean) -> Unit = {}) {
        viewModelScope.launch { done(repository.setVoice(id, recording, millis, wave)) }
    }

    /** UI17 C: "Xoá ký ức" → confirm → deleting → gone (the screen leaves) or failed (said, nothing deleted). */
    val deletion: StateFlow<DeleteStep> = deletionStep

    fun askDelete() {
        if (groupEditStep.value != GroupEditStep.Saving && state.value is MemoryDetailState.Ready &&
            deletionStep.value == DeleteStep.Closed) deletionStep.value = DeleteStep.Confirm
    }

    fun keep() {
        if (deletionStep.value != DeleteStep.Deleting) deletionStep.value = DeleteStep.Closed
    }

    fun confirmDelete() {
        val memory = (state.value as? MemoryDetailState.Ready)?.memory ?: return
        if (deletionStep.value != DeleteStep.Confirm && deletionStep.value != DeleteStep.Failed) return
        deletionStep.value = DeleteStep.Deleting
        viewModelScope.launch {
            if (repository.delete(memory.id)) {
                afterDelete(memory.id)
                deletionStep.value = DeleteStep.Deleted
            } else {
                deletionStep.value = DeleteStep.Failed
            }
        }
    }
}

/** UI17 C: the deletion of one memory from its detail. */
enum class DeleteStep { Closed, Confirm, Deleting, Failed, Deleted }

enum class GroupEditStep { Idle, Saving, Failed }
