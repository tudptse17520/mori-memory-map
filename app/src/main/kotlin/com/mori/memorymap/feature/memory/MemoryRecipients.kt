package com.mori.memorymap.feature.memory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.friends.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class RecipientState(
    val group: Audience? = null,
    val friends: List<Friend> = emptyList(),
    val selected: Set<String> = emptySet(),
    val loading: Boolean = false,
    val ready: Boolean = false,
    val waitingForSave: Boolean = false,
    val sending: Boolean = false,
    val failure: CloudFailure? = null,
)

internal class MemoryRecipients(
    private val friends: FriendsRepository,
    private val safety: SocialSafetyRepository,
    private val memories: MemoryRepository,
    private val album: com.mori.memorymap.feature.map.MapAlbum,
    scope: kotlinx.coroutines.CoroutineScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main.immediate),
    private val io: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
) : ViewModel(scope) {
    private val mutable = MutableStateFlow(RecipientState())
    val state = mutable.asStateFlow()
    private var loading: Job? = null

    fun open(group: Audience, memory: Memory?) {
        if (mutable.value.sending || mutable.value.waitingForSave) return
        loading?.cancel()
        mutable.value = RecipientState(group = group, loading = true)
        loading = viewModelScope.launch {
            try {
                val list = if (group == Audience.Private) emptyList() else {
                    val accepted = friends.overview().valueOrThrow().friends
                    val close = if (group == Audience.CloseFriends) safety.lists().valueOrThrow().close else null
                    accepted.filter { close == null || it.uid in close }
                }
                val existing = memory?.let { album.viewers(it.id).valueOrThrow() }.orEmpty()
                mutable.update { it.copy(friends = list, selected = list.map { f -> f.uid }.intersect(existing),
                    ready = true, loading = false) }
            } catch (e: Exception) { failure(e) }
        }
    }

    fun toggle(uid: String) = mutable.update { s ->
        if (!s.ready || s.sending || s.waitingForSave || s.friends.none { it.uid == uid }) s
        else s.copy(selected = if (uid in s.selected) s.selected - uid else s.selected + uid)
    }

    fun toggleAll() = mutable.update { s ->
        if (!s.ready || s.sending || s.waitingForSave) s else {
            val all = s.friends.mapTo(mutableSetOf()) { it.uid }
            s.copy(selected = if (all == s.selected) emptySet() else all)
        }
    }

    fun dismiss() {
        if (mutable.value.sending || mutable.value.waitingForSave) return
        loading?.cancel()
        mutable.value = RecipientState()
    }

    fun confirm(memory: Memory?, save: () -> Unit) {
        val s = mutable.value
        if (!s.ready || s.sending || s.waitingForSave || s.group == null ||
            (s.group != Audience.Private && s.selected.isEmpty())) return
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
                val thumbnail = if (group == Audience.Private) null else withContext(io) { thumbnailOf(memories.photo(memory)) }
                album.publish(draftOf(memory, thumbnail), group, s.selected).valueOrThrow()
                if (memory.audience != group && !memories.setAudience(memory.id, group)) throw ShareFailure(CloudFailure.Other)
                mutable.value = RecipientState()
            } catch (e: Exception) { failure(e) }
        }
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
