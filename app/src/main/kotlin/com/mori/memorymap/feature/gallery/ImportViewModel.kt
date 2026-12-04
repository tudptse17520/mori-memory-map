package com.mori.memorymap.feature.gallery

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.memory.ImportDraft
import com.mori.memorymap.feature.memory.ImportResult
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.permission.PermissionGrant
import com.mori.memorymap.feature.permission.PermissionRules
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the C.3 → C.4 import is (one route, two Figma frames; Back on C.4 returns to C.3 like its Action/back). */
@Immutable
sealed interface ImportStep {
    /** C.3 Import Photos 32:1023. */
    data object Grid : ImportStep

    /** EXIF of the chosen photos being read (after "Tiếp tục"). */
    data object Reading : ImportStep

    /**
     * C.4 Suggested Memory 32:1095; [keepLocation]: the proposed location is kept (the user can remove it); [editing]:
     * "Chỉnh sửa" opened the name and note fields (UI17 L, after 985:283; shown on C.4 itself: inferred).
     */
    data class Suggest(val suggestion: ImportSuggestion, val chosen: List<LibraryPhoto>, val keepLocation: Boolean,
                       val editing: Boolean = false) : ImportStep

    /** "Tạo ký ức" → C.6 Saving Memory: the photos are being copied. */
    data class Saving(val suggest: Suggest) : ImportStep
}

/** Why the import could not finish (shown on C.4; nothing was saved). */
enum class ImportProblem { NothingReadable, StorageFailed }

@Immutable
data class ImportUiState(
    /** The photo-library grant as read on screen (null until read). */
    val access: PermissionGrant? = null,
    /** Every page loaded so far, newest first. */
    val photos: List<LibraryPhoto> = emptyList(),
    val loading: Boolean = false,
    val endReached: Boolean = false,
    val chip: TimeChip = TimeChip.All,
    val selection: PhotoSelection = PhotoSelection(),
    val step: ImportStep = ImportStep.Grid,
    val problem: ImportProblem? = null,
    /** Serial of a finished import (0: none): the host returns to the Memory Map, which shows "Đã lưu ký ức". */
    val saved: Int = 0,
    val savedMemory: com.mori.memorymap.feature.memory.Memory? = null,
    /** Photos left out of the saved memory because they could not be read. */
    val skipped: Int = 0,
    /** Who sees the memory being imported (2026-11-16). */
    val audience: com.mori.memorymap.feature.memory.Audience = com.mori.memorymap.feature.memory.Audience.Private,
) {
    val canBrowse: Boolean get() = access != null && PermissionRules.allowsContinue(access)
}

/**
 * C.3 → C.4 → C.6 (UI14 B, owner decision: the in-app library grid of Figma, several photos per memory). Photos are
 * listed page by page; the choice is kept (by MediaStore id) in the route [drafts], so rotation and process death
 * keep it. EXIF is read only after "Tiếp tục", and the location only when [proceed] is told location access was given.
 * Nothing goes to the network.
 */
class ImportViewModel(
    private val library: PhotoLibrary,
    private val repository: MemoryRepository,
    private val drafts: DraftStore? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val io: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
    /** The default from Quyền riêng tư; a choice made here is kept with the drafts. */
    defaultAudience: com.mori.memorymap.feature.memory.Audience = com.mori.memorymap.feature.memory.Audience.Private,
    placeNames: com.mori.memorymap.feature.memory.PlaceNamer? = null,
) : ViewModel(scope) {
    private val local = MutableStateFlow(ImportUiState(selection = PhotoSelection(decode(drafts?.get(SELECTION))),
        audience = defaultAudience))

    /** The import's audience badge ("Chỉ mình tôi" / "Bạn thân" / "Bạn bè"). */
    fun setAudience(audience: com.mori.memorymap.feature.memory.Audience) {
        drafts?.set(AUDIENCE, audience.name)
        local.update { it.copy(audience = audience) }
    }
    val state: StateFlow<ImportUiState> = local.asStateFlow()
    internal val placeLookup = placeNames?.preview(state.map {
        (it.step as? ImportStep.Suggest)?.let { step -> step.suggestion.location?.takeIf { step.keepLocation } }
    })?.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), com.mori.memorymap.feature.memory.PlaceLookup.Unavailable)
        ?: MutableStateFlow<com.mori.memorymap.feature.memory.PlaceLookup>(
            com.mori.memorymap.feature.memory.PlaceLookup.Unavailable,
        ).asStateFlow()

    /** C.4 "Chỉnh sửa" (UI17 L): the memory's name and note, kept in [drafts] like C.5's. */
    val title = TextFieldState(drafts?.get(TITLE).orEmpty())
    val note = TextFieldState(drafts?.get(NOTE).orEmpty())

    init {
        if (drafts != null) {
            viewModelScope.launch { snapshotFlow { title.text.toString() }.collect { drafts[TITLE] = it } }
            viewModelScope.launch { snapshotFlow { note.text.toString() }.collect { drafts[NOTE] = it } }
        }
    }

    /** C.4 "Chỉnh sửa": shows the name and note fields (they stay open until the memory is saved or C.3 is shown). */
    fun edit() = local.update { state ->
        val step = state.step as? ImportStep.Suggest ?: return@update state
        state.copy(step = step.copy(editing = true))
    }

    /** The photos of the chosen time chip (C.3 Filters 32:1034), in library order. */
    fun shown(state: ImportUiState = local.value): List<LibraryPhoto> = filterByTime(state.photos, state.chip, clock(), zone())

    /** The grant read on every resume; a usable one starts (or keeps) the listing. */
    fun access(grant: PermissionGrant) {
        val wasUsable = local.value.canBrowse
        local.update { it.copy(access = grant) }
        if (!PermissionRules.allowsContinue(grant)) return
        // A changed grant (Limited → Full, or a new selection) is listed again from the start.
        if (!wasUsable || grant != PermissionGrant.Full) local.update { it.copy(photos = emptyList(), endReached = false) }
        if (local.value.photos.isEmpty()) loadMore()
    }

    fun loadMore() {
        val now = local.value
        if (now.loading || now.endReached || !now.canBrowse) return
        local.update { it.copy(loading = true) }
        viewModelScope.launch {
            val page = withContext(io) { library.page(now.photos.size, PAGE) }
            local.update { it.copy(photos = it.photos + page, loading = false, endReached = page.size < PAGE) }
            // The whole library is listed: a chosen photo that is not in it any more (deleted, or no longer among the
            // photos a Limited grant allows) leaves the choice, so "N ảnh đã chọn" is what "Tiếp tục" uses (UI15 B).
            val listed = local.value
            if (listed.endReached) {
                val kept = listed.selection.retain(listed.photos.mapTo(HashSet()) { it.id })
                if (kept != listed.selection) select(kept)
            }
        }
    }

    private fun select(selection: PhotoSelection) {
        local.update { it.copy(selection = selection) }
        drafts?.set(SELECTION, selection.ids.joinToString(","))
    }

    fun chip(chip: TimeChip) = local.update { it.copy(chip = chip) }

    fun toggle(id: Long) = select(local.value.selection.toggle(id))

    /** "Tiếp tục" (enabled only with a choice): reads the chosen photos' EXIF, then shows C.4. */
    fun proceed(withLocation: Boolean) {
        val now = local.value
        if (now.step != ImportStep.Grid || !now.selection.canContinue) return
        val byId = now.photos.associateBy { it.id }
        val chosen = now.selection.ids.mapNotNull(byId::get)
        if (chosen.isEmpty()) return
        local.update { it.copy(step = ImportStep.Reading, problem = null) }
        viewModelScope.launch {
            val facts = withContext(io) { chosen.associate { it.id to library.facts(it, withLocation) } }
            val suggestion = suggestionOf(chosen, facts, zone())
            local.update {
                it.copy(step = if (suggestion == null) ImportStep.Grid
                else ImportStep.Suggest(suggestion, chosen, keepLocation = suggestion.location != null))
            }
        }
    }

    /** The inferred "Bỏ vị trí" / "Giữ vị trí" control on C.4 (UI14 B5: the user sees and can remove the location). */
    fun keepLocation(keep: Boolean) = local.update { state ->
        val step = state.step as? ImportStep.Suggest ?: return@update state
        state.copy(step = step.copy(keepLocation = keep && step.suggestion.location != null))
    }

    /**
     * C.4 photo order (owner request 2026-11-04, Reorderable drag or the accessibility actions): moves a chosen photo;
     * the first one becomes the cover. The choice in [drafts] follows, so a restored C.3 keeps the order.
     */
    fun movePhoto(from: Int, to: Int) = local.update { state ->
        val step = state.step as? ImportStep.Suggest ?: return@update state
        val chosen = moved(step.chosen, from, to)
        if (chosen == step.chosen) return@update state
        val selection = state.selection.move(from, to)
        drafts?.set(SELECTION, selection.ids.joinToString(","))
        state.copy(step = step.copy(chosen = chosen), selection = selection)
    }

    /** C.4 Action/back → C.3 with the same choice. */
    fun backToGrid() = local.update { if (it.step is ImportStep.Suggest) it.copy(step = ImportStep.Grid, problem = null) else it }

    /** C.4 "Tạo ký ức": one memory with the chosen photos (cover: the first chosen), the location only if kept. */
    fun create() {
        val step = local.value.step as? ImportStep.Suggest ?: return
        local.update { it.copy(step = ImportStep.Saving(step), problem = null) }
        viewModelScope.launch {
            val draft = ImportDraft(step.chosen.map(library::source), step.suggestion.createdAtMillis,
                title = title.text.toString(), location = step.suggestion.location?.takeIf { step.keepLocation },
                note = note.text.toString(), audience = local.value.audience)
            when (val result = repository.import(draft)) {
                is ImportResult.Saved -> {
                    drafts?.set(SELECTION, "")
                    title.clearText(); note.clearText()
                    local.update { it.copy(saved = it.saved + 1, savedMemory = result.memory, skipped = result.skipped, selection = PhotoSelection()) }
                }
                ImportResult.NothingReadable -> local.update { it.copy(step = step, problem = ImportProblem.NothingReadable) }
                ImportResult.StorageFailed, ImportResult.NotAvailable ->
                    local.update { it.copy(step = step, problem = ImportProblem.StorageFailed) }
            }
        }
    }

    private companion object {
        const val PAGE = 120
        const val SELECTION = "selection"
        const val TITLE = "title"
        const val NOTE = "note"
        const val AUDIENCE = "audience"

        fun decode(saved: String?): List<Long> =
            saved.orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }.distinct()
    }
}
