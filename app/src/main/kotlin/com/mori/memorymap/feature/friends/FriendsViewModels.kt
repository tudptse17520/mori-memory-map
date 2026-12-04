package com.mori.memorymap.feature.friends

import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import com.mori.memorymap.feature.memory.awake
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The server's answer for a screen that reads the overview (UI16 E3): never shown as data before it arrived. */
@Immutable
sealed interface Loaded<out T> {
    data object Loading : Loaded<Nothing>
    data class Ready<T>(val value: T) : Loaded<T>
    data class Failed(val failure: CloudFailure) : Loaded<Nothing>
}

private fun defaultScope() = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** 31 Friends (UI16 E3): accepted friends, the count of requests to answer, what was shared both ways. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FriendsViewModel(private val repository: FriendsRepository, private val chat: ChatRepository? = null,
    scope: CoroutineScope = defaultScope(), private val options: ConversationOptionsStore? = null) : ViewModel(scope) {
    private val mutable = MutableStateFlow<Loaded<FriendsOverview>>(Loaded.Loading)
    val state: StateFlow<Loaded<FriendsOverview>> = mutable.asStateFlow()
    private val sync = MutableStateFlow(false)
    val reconnecting = sync.asStateFlow()
    private var refreshJob: kotlinx.coroutines.Job? = null

    val search = TextFieldState()
    private val inbox = MutableStateFlow(InboxFolder.Chats)
    val folder = inbox.asStateFlow()
    fun openFolder(folder: InboxFolder) { inbox.value = folder }

    private val overview = mutable.map { (it as? Loaded.Ready)?.value }
    // Listeners follow the set of friends, not every refresh: a resume that finds the same friends keeps them.
    private val live = overview.map { o -> o?.conversations?.map { it.uid to it.pairId }.orEmpty() }.distinctUntilChanged()
        .flatMapLatest { keys ->
            val profiles = repository.profiles(keys.map { it.first }.toSet()).onStart { emit(emptyMap()) }
            val messages = (chat?.lastMessages(keys.map { it.second }.toSet()) ?: flowOf(emptyMap())).onStart { emit(emptyMap()) }
            combine(profiles, messages) { p, m -> p to m }
        }

    /** The conversations, newest first, with live photos and last messages (owner 2026-11-16). */
    val rows: StateFlow<List<ConversationRow>> = combine(overview, live, ConversationOptionsStore.version) { o, (profiles, messages), _ ->
        if (o == null) emptyList() else conversationRows(o.conversations, profiles, messages, o.received + o.sent, java.time.LocalDate.now())
            .map { it.copy(options = options?.read(it.friend.pairId) ?: ConversationOptions()) }
            .filter { it.options.deletedAt == 0L || (it.atMillis ?: 0L) > it.options.deletedAt }
            .sortedByDescending { it.options.pinned }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun changeOption(row: ConversationRow, setting: InboxOption, set: Boolean) {
        val pair = row.friend.pairId
        val now = System.currentTimeMillis()
        if ((setting == InboxOption.Unread && !set) || setting == InboxOption.Delete)
            options?.markRead(pair, now)
        options?.change(pair, setting, set, maxOf(now, row.atMillis ?: 0))
    }

    fun openConversation(row: ConversationRow) { options?.markRead(row.friend.pairId, row.atMillis) }

    /** On every resume: friends may have accepted, shared or removed in the meantime. */
    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            var result = repository.overview()
            if (result is FriendsResult.Failed && result.failure == CloudFailure.Offline) {
                sync.value = true
                kotlinx.coroutines.delay(450)
                result = repository.overview()
            }
            when (result) {
                is FriendsResult.Ok -> { mutable.value = Loaded.Ready(result.value); sync.value = false }
                is FriendsResult.Failed -> {
                    val showOld = result.failure == CloudFailure.Offline && mutable.value is Loaded.Ready
                    sync.value = showOld
                    if (!showOld) mutable.value = Loaded.Failed(result.failure)
                }
            }
        }
    }
}

@Immutable
data class InviteUiState(
    val invite: Invite? = null,
    val fromLink: Boolean = false,
    val creating: Boolean = false,
    val createFailed: CloudFailure? = null,
    val redeeming: Boolean = false,
    val redeemed: RedeemResult? = null,
)

/** 35 Invite Friends (UI16 E2): make and share a one-time code, or enter a friend's code. No lookup of people. */
class InviteViewModel(private val repository: FriendsRepository, scope: CoroutineScope = defaultScope(),
    private val drafts: com.mori.memorymap.feature.auth.DraftStore? = null) :
    ViewModel(scope) {
    val code = TextFieldState(drafts?.get("inviteCode").orEmpty())
    private val mutable = MutableStateFlow(InviteUiState(fromLink = code.text.isNotEmpty()))
    val state: StateFlow<InviteUiState> = mutable.asStateFlow()

    fun prefill(value: String) {
        val normalized = InviteCodes.normalize(value) ?: return
        val display = InviteCodes.display(normalized)
        code.edit { replace(0, length, display) }
        drafts?.set("inviteCode", display)
        mutable.update { it.copy(fromLink = true, redeemed = null) }
    }

    internal fun ensureInvite() {
        if (mutable.value.invite?.expiresAtMillis?.let { it > System.currentTimeMillis() } != true) createInvite()
    }

    fun createInvite() {
        if (mutable.value.creating) return
        mutable.update { it.copy(creating = true, createFailed = null) }
        viewModelScope.launch {
            val result = repository.createInvite()
            mutable.update {
                when (result) {
                    is FriendsResult.Ok -> it.copy(creating = false, invite = result.value)
                    is FriendsResult.Failed -> it.copy(creating = false, createFailed = result.failure)
                }
            }
        }
    }

    fun redeem() {
        if (mutable.value.redeeming) return
        mutable.update { it.copy(redeeming = true, redeemed = null) }
        viewModelScope.launch {
            val result = repository.redeem(code.text.toString())
            if (result is RedeemResult.Sent || result == RedeemResult.NotUsable) drafts?.set("inviteCode", "")
            mutable.update { it.copy(redeeming = false, redeemed = result) }
        }
    }

    /** Back from a result to the form (Invite expired 502:1170 "Mời bằng mã mới", or a new attempt). */
    fun clearResult() {
        mutable.update { it.copy(redeemed = null) }
    }
}

/** What a request screen shows after an answer (Friends / Accepted 165:384, Request rejected 502:1110). */
@Immutable
sealed interface RequestOutcome {
    data class Accepted(val name: String) : RequestOutcome
    data class Declined(val name: String) : RequestOutcome
    data class Failed(val failure: CloudFailure) : RequestOutcome
}

@Immutable
data class RequestsUiState(val requests: Loaded<List<FriendRequest>> = Loaded.Loading, val busy: Boolean = false,
    val outcome: RequestOutcome? = null)

/** Friends / Requests 165:355: only the inviter can accept (rules); either side can decline. */
class RequestsViewModel(private val repository: FriendsRepository, scope: CoroutineScope = defaultScope()) :
    ViewModel(scope) {
    private val mutable = MutableStateFlow(RequestsUiState())
    val state: StateFlow<RequestsUiState> = mutable.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            val result = repository.overview()
            mutable.update {
                it.copy(requests = when (result) {
                    is FriendsResult.Ok -> Loaded.Ready(result.value.requests)
                    is FriendsResult.Failed -> Loaded.Failed(result.failure)
                })
            }
        }
    }

    fun accept(request: FriendRequest) = answer(request) { repository.accept(it.pairId) to RequestOutcome.Accepted(it.name) }

    fun decline(request: FriendRequest) = answer(request) { repository.remove(it.pairId) to RequestOutcome.Declined(it.name) }

    private fun answer(request: FriendRequest, call: suspend (FriendRequest) -> Pair<FriendsResult<Unit>, RequestOutcome>) {
        if (mutable.value.busy) return
        mutable.update { it.copy(busy = true) }
        viewModelScope.launch {
            val (result, done) = call(request)
            mutable.update {
                it.copy(busy = false, outcome = when (result) {
                    is FriendsResult.Ok -> done
                    is FriendsResult.Failed -> RequestOutcome.Failed(result.failure)
                })
            }
            if (result is FriendsResult.Ok) refresh()
        }
    }

    fun clearOutcome() {
        mutable.update { it.copy(outcome = null) }
    }
}

enum class ManageStep { Manage, ConfirmRemove, Removed }

@Immutable
data class ManageUiState(val friend: Loaded<Friend?> = Loaded.Loading, val step: ManageStep = ManageStep.Manage,
    val busy: Boolean = false, val failure: CloudFailure? = null,
    /** The friend's live profile: photo, current name, birthday they show to friends (owner 2026-11-16). */
    val profile: FriendProfile? = null)

/** Friend / Manage 502:907 → Remove confirmation 502:957 → Removed 502:980, for the friendship [pairId]. */
class FriendManageViewModel(private val repository: FriendsRepository, private val pairId: String,
    scope: CoroutineScope = defaultScope()) : ViewModel(scope) {
    private val mutable = MutableStateFlow(ManageUiState())
    val state: StateFlow<ManageUiState> = mutable.asStateFlow()

    private var watching: String? = null

    fun refresh() {
        if (mutable.value.step == ManageStep.Removed) return
        viewModelScope.launch {
            val result = repository.overview()
            val friend = (result as? FriendsResult.Ok)?.value?.friends?.firstOrNull { f -> f.pairId == pairId }
            mutable.update {
                it.copy(friend = when (result) {
                    is FriendsResult.Ok -> Loaded.Ready(friend)
                    is FriendsResult.Failed -> Loaded.Failed(result.failure)
                })
            }
            if (friend != null && watching != friend.uid) {
                watching = friend.uid
                viewModelScope.launch {
                    repository.profiles(setOf(friend.uid)).collect { p -> mutable.update { it.copy(profile = p[friend.uid]) } }
                }
            }
        }
    }

    fun askRemove() {
        mutable.update { it.copy(step = ManageStep.ConfirmRemove, failure = null) }
    }

    fun keep() {
        mutable.update { it.copy(step = ManageStep.Manage, failure = null) }
    }

    fun remove() {
        if (mutable.value.busy || mutable.value.step != ManageStep.ConfirmRemove) return
        mutable.update { it.copy(busy = true, failure = null) }
        viewModelScope.launch {
            val result = repository.remove(pairId)
            mutable.update {
                when (result) {
                    is FriendsResult.Ok -> it.copy(busy = false, step = ManageStep.Removed)
                    is FriendsResult.Failed -> it.copy(busy = false, failure = result.failure)
                }
            }
        }
    }
}

enum class ShareStep { Choose, Preview, Sent }

@Immutable
data class ShareUiState(
    val friend: Loaded<Friend?> = Loaded.Loading,
    val memories: List<Memory> = emptyList(),
    val step: ShareStep = ShareStep.Choose,
    val draft: ShareDraft? = null,
    val preparing: Boolean = false,
    val sending: Boolean = false,
    val failure: CloudFailure? = null,
)

/** The preview's draft of [memory]: the exact point is kept for the switch, off by default. */
fun draftOf(memory: Memory, thumbnail: ByteArray?): ShareDraft = ShareDraft(
    memoryId = memory.id, title = memory.title, note = memory.note, capturedAt = memory.createdAtMillis,
    placeName = memory.placeName, latitude = memory.location?.latitude, longitude = memory.location?.longitude,
    preciseLocation = false, thumbnail = thumbnail,
)

/**
 * Chat / Share Memory 160:406 "Chọn điều muốn kể" for one friend (UI16 E3): choose one of your memories, see exactly
 * what will be sent (precise location off unless turned on), send. [thumbnail] makes the ≤ 90 KB JPEG of a cover.
 */
class ShareToFriendViewModel(
    private val repository: FriendsRepository,
    private val memories: MemoryRepository,
    private val pairId: String,
    private val thumbnail: (Memory) -> ByteArray?,
    scope: CoroutineScope = defaultScope(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel(scope) {
    private val mutable = MutableStateFlow(ShareUiState())
    val state: StateFlow<ShareUiState> = mutable.asStateFlow()

    init {
        viewModelScope.launch {
            memories.memories.collect { list -> mutable.update { it.copy(memories = list.orEmpty().awake()) } }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val result = repository.overview()
            mutable.update {
                it.copy(friend = when (result) {
                    is FriendsResult.Ok -> Loaded.Ready(result.value.friends.firstOrNull { f -> f.pairId == pairId })
                    is FriendsResult.Failed -> Loaded.Failed(result.failure)
                })
            }
        }
    }

    fun choose(memory: Memory) {
        if (mutable.value.preparing) return
        mutable.update { it.copy(preparing = true, failure = null) }
        viewModelScope.launch {
            val bytes = withContext(io) { thumbnail(memory) }
            mutable.update { it.copy(preparing = false, step = ShareStep.Preview, draft = draftOf(memory, bytes)) }
        }
    }

    /** "Lời nhắn địa điểm" (Mori+): locked to its place; that needs the exact point, so it turns it on too. */
    fun setPlaceLock(on: Boolean) {
        mutable.update { state -> state.copy(draft = state.draft?.copy(placeLock = on, preciseLocation = on || state.draft.preciseLocation)) }
    }

    fun setPrecise(on: Boolean) {
        mutable.update { state -> state.copy(draft = state.draft?.copy(preciseLocation = on)) }
    }

    fun back(): Boolean {
        if (mutable.value.step != ShareStep.Preview) return false
        mutable.update { it.copy(step = ShareStep.Choose, draft = null, failure = null) }
        return true
    }

    fun send() {
        val current = mutable.value
        val friend = (current.friend as? Loaded.Ready)?.value ?: return
        val draft = current.draft ?: return
        if (current.sending || current.step != ShareStep.Preview) return
        mutable.update { it.copy(sending = true, failure = null) }
        viewModelScope.launch {
            val result = repository.share(friend, draft)
            mutable.update {
                when (result) {
                    is FriendsResult.Ok -> it.copy(sending = false, step = ShareStep.Sent)
                    is FriendsResult.Failed -> it.copy(sending = false, failure = result.failure)
                }
            }
        }
    }
}

enum class SharedStep { View, ConfirmRevoke, Revoked }

@Immutable
data class SharedUiState(val share: Loaded<SharedMemory?> = Loaded.Loading, val step: SharedStep = SharedStep.View,
    val busy: Boolean = false, val failure: CloudFailure? = null,
    /** Reactions to this share, live (owner request 2026-11-12). */
    val reactions: List<ShareReaction> = emptyList(),
    /** A reaction was just chosen: its emoji and a serial, for the burst. */
    val burst: Pair<String, Int>? = null,
    /** The reply is on its way / was sent (a serial for the "Đã gửi" note). */
    val replying: Boolean = false,
    val replied: Int = 0)

/**
 * 34 Shared Memory for one share (UI16 E3/E5): the recipient reads it and can hide it; the sender can revoke it
 * (Shared content / Delete confirmation 534:1062 frame). A share the reader can no longer read (revoked, friendship
 * removed) is "not found".
 */
class SharedMemoryViewModel(private val repository: FriendsRepository, private val shareId: String,
    scope: CoroutineScope = defaultScope(),
    /** Replies go to the chat with the other person (owner request 2026-11-12). */
    private val chat: ChatRepository? = null) : ViewModel(scope) {
    private val mutable = MutableStateFlow(SharedUiState())
    val state: StateFlow<SharedUiState> = mutable.asStateFlow()
    /** The reply being written. */
    val reply = androidx.compose.foundation.text.input.TextFieldState()

    init {
        viewModelScope.launch { repository.reactions(shareId).collect { list -> mutable.update { it.copy(reactions = list) } } }
    }

    /** Chooses [emoji] as my reaction; the same one again takes it back. Shown at once, confirmed by the server. */
    fun react(emoji: String) {
        val before = mutable.value.reactions
        val mine = before.firstOrNull { it.mine }?.emoji
        val next = if (mine == emoji) null else emoji
        mutable.update { state ->
            val others = state.reactions.filterNot { it.mine }
            state.copy(reactions = if (next == null) others else others + ShareReaction("me", next, true), failure = null,
                burst = next?.let { it to ((state.burst?.second ?: 0) + 1) } ?: state.burst)
        }
        viewModelScope.launch {
            val result = repository.react(shareId, next)
            if (result is FriendsResult.Failed) mutable.update { it.copy(reactions = before, failure = result.failure) }
        }
    }

    /** Sends the reply to the chat with the other person, naming this share. */
    fun sendReply() {
        val share = (mutable.value.share as? Loaded.Ready)?.value ?: return
        val text = chatSendable(reply.text.toString()) ?: return
        val chat = chat ?: return
        if (mutable.value.replying) return
        mutable.update { it.copy(replying = true, failure = null) }
        viewModelScope.launch {
            val result = chat.send(share.pairId, text, shareId, share.title, null)
            mutable.update {
                when (result) {
                    is FriendsResult.Ok -> it.copy(replying = false, replied = it.replied + 1)
                    is FriendsResult.Failed -> it.copy(replying = false, failure = result.failure)
                }
            }
            if (result is FriendsResult.Ok) reply.edit { replace(0, length, "") }
        }
    }

    fun refresh() {
        if (mutable.value.step == SharedStep.Revoked) return
        viewModelScope.launch {
            val result = repository.overview()
            mutable.update {
                it.copy(share = when (result) {
                    is FriendsResult.Ok -> Loaded.Ready((result.value.received + result.value.sent)
                        .firstOrNull { s -> s.id == shareId })
                    is FriendsResult.Failed -> Loaded.Failed(result.failure)
                })
            }
        }
    }

    fun setHidden(hidden: Boolean) {
        val share = (mutable.value.share as? Loaded.Ready)?.value ?: return
        if (!share.incoming || mutable.value.busy) return
        mutable.update { it.copy(busy = true, failure = null) }
        viewModelScope.launch {
            val result = repository.setHidden(shareId, hidden)
            mutable.update {
                when (result) {
                    is FriendsResult.Ok -> it.copy(busy = false, share = Loaded.Ready(share.copy(hidden = hidden)))
                    is FriendsResult.Failed -> it.copy(busy = false, failure = result.failure)
                }
            }
        }
    }

    fun askRevoke() {
        val share = (mutable.value.share as? Loaded.Ready)?.value ?: return
        if (!share.incoming) mutable.update { it.copy(step = SharedStep.ConfirmRevoke, failure = null) }
    }

    fun keep() {
        mutable.update { it.copy(step = SharedStep.View, failure = null) }
    }

    fun revoke() {
        if (mutable.value.busy || mutable.value.step != SharedStep.ConfirmRevoke) return
        mutable.update { it.copy(busy = true, failure = null) }
        viewModelScope.launch {
            val result = repository.revoke(shareId)
            mutable.update {
                when (result) {
                    is FriendsResult.Ok -> it.copy(busy = false, step = SharedStep.Revoked)
                    is FriendsResult.Failed -> it.copy(busy = false, failure = result.failure)
                }
            }
        }
    }
}
