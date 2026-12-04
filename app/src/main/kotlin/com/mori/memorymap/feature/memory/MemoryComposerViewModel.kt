package com.mori.memorymap.feature.memory

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.auth.DraftStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why attaching a location did not happen (B.5 location row). */
enum class LocationProblem { PermissionDenied, Unavailable }

@Immutable
data class MemoryComposerUiState(
    /** Capture time (the pending file's time); null when the capture is gone (B.4/B.5 go back to the camera). */
    val capturedAtMillis: Long?,
    val location: MemoryLocation? = null,
    val locating: Boolean = false,
    val locationProblem: LocationProblem? = null,
    /** B.6 Saving Memory is shown while true. */
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    /** Set once the memory is durably saved: the host leaves for Memory Map (B.7). */
    val saved: Memory? = null,
    /** "Bạn từng ở đây" (Figma 37, UI20 5): a memory saved near the attached location before. */
    val familiar: FamiliarPlace? = null,
    /** Who will see it (owner 2026-11-16); starts at the default from Quyền riêng tư. */
    val audience: Audience = Audience.Private,
)

/**
 * B.4 Photo Preview and B.5 Create Memory for one pending capture [captureFile]. Title and note are drafts (kept
 * across process death in the entry's saved state, like the auth drafts); the location is attached only on the user's
 * request and only from the OS. Saving shows B.6 for exactly as long as the write takes; success only after
 * [MemoryRepository.save] confirms. A retake or close deletes the pending capture.
 */
class MemoryComposerViewModel(
    private val captureFile: String,
    private val captures: CaptureStore,
    private val memories: MemoryRepository,
    private val drafts: DraftStore,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    /**
     * A photo capture was durably saved as this memory, with the time it was taken (Photo Streak counts these only).
     * Not called for a video (state contract: video does not count; audit B2, 2026-11-18).
     */
    private val onCaptureSaved: (Memory) -> Unit = {},
    /** How long a clip runs (Android: read from the file). */
    private val clipLength: (java.io.File) -> Long? = { null },
    defaultAudience: Audience = Audience.Private,
    private val capturePlace: suspend (Long) -> MemoryLocation? = { null },
    placeNames: PlaceNamer? = null,
    /**
     * Where the photo was taken, sharpened over a few seconds (owner 2026-12-03: the exact house and street); each
     * clearly better fix replaces the automatic one. Null: the single answer of [capturePlace].
     */
    private val capturePlaceUpdates: ((Long) -> kotlinx.coroutines.flow.Flow<MemoryLocation>)? = null,
) : ViewModel(scope) {
    val title = TextFieldState(drafts[TITLE].orEmpty())
    val note = TextFieldState(drafts[NOTE].orEmpty())
    private val mutable = MutableStateFlow(MemoryComposerUiState(captures.existing(captureFile)?.lastModified(),
        audience = defaultAudience))
    val state: StateFlow<MemoryComposerUiState> = mutable.asStateFlow()
    internal val placeLookup = placeNames?.preview(state.map { it.location })
        ?.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), PlaceLookup.Unavailable)
        ?: MutableStateFlow<PlaceLookup>(PlaceLookup.Unavailable).asStateFlow()

    private var useCapturePlace = drafts["omitCapturePlace"] != "true"
    private val placeJob = viewModelScope.launch {
        val at = mutable.value.capturedAtMillis ?: return@launch
        if (!useCapturePlace) return@launch
        val updates = capturePlaceUpdates?.invoke(at) ?: kotlinx.coroutines.flow.flow { capturePlace(at)?.let { emit(it) } }
        var automatic: MemoryLocation? = null
        updates.collect { location ->
            // Only the automatic place is sharpened: a place the person fetched or removed is theirs.
            val current = mutable.value.location
            if (useCapturePlace && (current == null || current == automatic)) {
                automatic = location
                locationResult(location, null)
            }
        }
    }

    init {
        mirror(title, TITLE)
        mirror(note, NOTE)
    }

    private fun mirror(field: TextFieldState, key: String) {
        viewModelScope.launch { snapshotFlow { field.text.toString() }.collect { drafts[key] = it } }
    }

    fun photo() = captures.existing(captureFile)

    /** The clip when this capture is a video (its photo is the first frame), else null. */
    fun video() = captures.videoFor(captureFile)

    /** The photo file of a saved [memory] (the familiar-place card). */
    fun photoOf(memory: Memory) = memories.photo(memory)

    fun locating() = mutable.update { it.copy(locating = true, locationProblem = null) }

    fun locationResult(location: MemoryLocation?, problem: LocationProblem?) = mutable.update {
        val attached = location ?: it.location
        it.copy(locating = false, location = attached, locationProblem = problem,
            familiar = familiarPlace(memories.memories.value, attached))
    }

    /** Who will see the memory; kept with the drafts, so it survives the app being closed. */
    fun setAudience(audience: Audience) {
        drafts[AUDIENCE] = audience.name
        mutable.update { it.copy(audience = audience) }
    }

    fun removeLocation() {
        useCapturePlace = false
        drafts["omitCapturePlace"] = "true"
        mutable.update { it.copy(location = null, locationProblem = null, familiar = null) }
    }

    /** B.4 "Lưu" (photo only) or B.5 "Tạo ký ức" ([withDetails]: title, note, location). Ignored while saving. */
    fun save(withDetails: Boolean) {
        val current = mutable.value
        val at = current.capturedAtMillis ?: return
        if (current.saving || current.saved != null) return
        mutable.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            placeJob.join()
            val clip = video()
            val draft = MemoryDraft(captureFile, at,
                title = if (withDetails) title.text.toString() else null,
                note = if (withDetails) note.text.toString() else null,
                location = mutable.value.location,
                videoFile = clip?.name, videoMillis = clip?.let(clipLength), audience = current.audience)
            when (val result = memories.save(draft)) {
                is MemorySaveResult.Saved -> {
                    if (result.memory.videoFile == null) onCaptureSaved(result.memory)
                    mutable.update { it.copy(saving = false, saved = result.memory) }
                }
                MemorySaveResult.CaptureMissing -> mutable.update { it.copy(saving = false, capturedAtMillis = null) }
                else -> mutable.update { it.copy(saving = false, saveFailed = true) }
            }
        }
    }

    /** "Chụp lại" / back to the camera: the pending capture is discarded. */
    fun discard() {
        if (!mutable.value.saving) captures.delete(captureFile)
    }

    private companion object {
        const val TITLE = "title"
        const val NOTE = "note"
        const val AUDIENCE = "audience"
    }
}
