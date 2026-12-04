package com.mori.memorymap.feature.memory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.friends.*
import com.mori.memorymap.feature.map.MapAlbum
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class RecipientDraft(val group: Audience, val viewers: Set<String>, val includeLocation: Boolean)

internal data class RecipientState(
    val group: Audience? = null,
    val friends: List<Friend> = emptyList(),
    val selected: Set<String> = emptySet(),
    val includeLocation: Boolean = false,
    val loading: Boolean = false,
    val ready: Boolean = false,
    val waitingForSave: Boolean = false,
    val sending: Boolean = false,
    val failure: CloudFailure? = null,
    val draft: RecipientDraft? = null,
) {
    val busy get() = sending || waitingForSave
    val canConfirm get() = ready && !busy && group != null &&
        (group == Audience.Private || selected.isNotEmpty())
}

internal class MemoryRecipients(
    private val friends: FriendsRepository,
    private val memories: MemoryRepository,
    private val album: MapAlbum,
    scope: kotlinx.coroutines.CoroutineScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main.immediate),
    private val io: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
) : ViewModel(scope) {
    private val mutable = MutableStateFlow(RecipientState())
    val state = mutable.asStateFlow()
    private var loading: Job? = null

    fun open(group: Audience, memory: Memory?) {
        if (mutable.value.busy) return
        loading?.cancel()
        val draft = mutable.value.draft
        mutable.value = RecipientState(group = group, loading = true, draft = draft)
        loading = viewModelScope.launch {
            try {
                val list = eligible(group)
                val published = memory?.takeUnless { group == Audience.Private }?.let {
                    album.publication(it.id).valueOrThrow()
                }
                val prior = draft?.takeIf { it.group == group }
                val selected = list.map { it.uid }.intersect(prior?.viewers ?: published?.viewers.orEmpty())
                mutable.update { it.copy(friends = list, selected = selected,
                    includeLocation = prior?.includeLocation ?: (published?.hasLocation == true && memory?.location != null),
                    ready = true, loading = false) }
            } catch (e: Exception) { failure(e) }
        }
    }

    fun toggle(uid: String) = mutable.update { s ->
        if (!s.ready || s.busy || s.friends.none { it.uid == uid }) s
        else s.copy(selected = if (uid in s.selected) s.selected - uid else s.selected + uid)
    }

    fun includeLocation(include: Boolean) = mutable.update { s ->
        if (!s.ready || s.busy || s.group == Audience.Private) s else s.copy(includeLocation = include)
    }

    fun toggleAll() = mutable.update { s ->
        if (!s.ready || s.busy) s else {
            val all = s.friends.mapTo(mutableSetOf()) { it.uid }
            s.copy(selected = if (all == s.selected) emptySet() else all)
        }
    }

    fun dismiss() {
        if (mutable.value.busy) return
        loading?.cancel()
        mutable.update { RecipientState(draft = it.draft) }
    }

    fun keepPrivate() {
        if (mutable.value.busy) return
        loading?.cancel()
        mutable.value = RecipientState()
    }

    fun finishPicking(hasPlace: Boolean) = mutable.update { state ->
        val group = state.group
        if (!state.canConfirm || group == null || group == Audience.Private) state
        else RecipientState(draft = RecipientDraft(group, state.selected, hasPlace && state.includeLocation))
    }

    fun sendDraft(hasPlace: Boolean, save: () -> Unit) {
        val state = mutable.value
        val draft = state.draft ?: return
        if (state.group != null || state.busy || draft.viewers.isEmpty()) return
        mutable.value = state.copy(group = draft.group, selected = draft.viewers,
            includeLocation = hasPlace && draft.includeLocation, ready = true)
        confirm(memory = null, save = save)
    }

    fun confirm(memory: Memory?, save: () -> Unit) {
        val s = mutable.value
        if (!s.canConfirm) return
        if (memory == null) {
            mutable.update { it.copy(waitingForSave = true, failure = null) }
            save()
        } else send(memory)
    }

    fun saved(memory: Memory) { if (mutable.value.waitingForSave) send(memory) }
    fun saveFailed() {
        if (mutable.value.waitingForSave) mutable.update { it.copy(waitingForSave = false, failure = CloudFailure.Other) }
    }

    private fun send(memory: Memory) {
        val s = mutable.value
        val group = s.group ?: return
        mutable.update { it.copy(waitingForSave = false, sending = true, failure = null) }
        viewModelScope.launch {
            try {
                if (group != Audience.Private) {
                    val allowed = eligible(group)
                    val selected = allowed.map { it.uid }.intersect(s.selected)
                    mutable.update { it.copy(friends = allowed, selected = selected) }
                    if (selected != s.selected) throw ShareFailure(CloudFailure.PermissionDenied)
                }
                val thumbnail = if (group == Audience.Private) null else withContext(io) { thumbnailOf(memories.photo(memory)) }
                val draft = draftOf(memory, thumbnail)
                album.publish(if (s.includeLocation) draft else draft.copy(latitude = null, longitude = null, placeName = null),
                    group, s.selected).valueOrThrow()
                if (memory.audience != group && !memories.setAudience(memory.id, group)) throw ShareFailure(CloudFailure.Other)
                mutable.value = RecipientState()
            } catch (e: Exception) { failure(e) }
        }
    }

    private suspend fun eligible(group: Audience): List<Friend> =
        if (group == Audience.Private) emptyList() else friends.overview().valueOrThrow().friends.filter {
            it.chatAccess == ChatAccess.Open && (group != Audience.CloseFriends || it.closeFriend)
        }

    private fun failure(error: Exception) {
        if (error is CancellationException) throw error
        mutable.update { it.copy(loading = false, sending = false, failure = (error as? ShareFailure)?.reason ?: CloudFailure.Other) }
    }

    private class ShareFailure(val reason: CloudFailure) : Exception()
    private fun <T> FriendsResult<T>.valueOrThrow(): T = when (this) {
        is FriendsResult.Ok -> value
        is FriendsResult.Failed -> throw ShareFailure(failure)
    }
}
