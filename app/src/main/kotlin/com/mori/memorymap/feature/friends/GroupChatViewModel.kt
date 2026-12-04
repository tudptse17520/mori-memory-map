package com.mori.memorymap.feature.friends

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.cloud.CloudFailure
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Short notices the group screens show for a moment (a messenger's toasts). */
internal enum class GroupNotice { Copied, Forwarded, NeedsServer, PhotoUnreadable, Saved }

@Immutable
internal data class GroupChatUi(
    // Inbox
    val rooms: List<GroupRoom> = emptyList(),
    val invitations: List<GroupInvitation> = emptyList(),
    val previews: Map<String, GroupMessage> = emptyMap(),
    val pinnedRooms: Set<String> = emptySet(),
    val readUpTo: Map<String, Long> = emptyMap(),
    val unreadMarks: Set<String> = emptySet(),
    // Conversation
    val room: GroupRoom? = null,
    val messages: List<GroupMessage> = emptyList(),
    val reads: Map<String, Long> = emptyMap(),
    val nicknames: Map<String, String> = emptyMap(),
    val profiles: Map<String, FriendProfile> = emptyMap(),
    val hidden: Set<String> = emptySet(),
    val forwardTargets: List<GroupRoom>? = null,
    // Shared
    val contacts: List<Friend>? = null,
    val loading: Boolean = true,
    val busy: Boolean = false,
    val failure: CloudFailure? = null,
    val writeFailure: CloudFailure? = null,
    val opened: String? = null,
    val left: Boolean = false,
    val message: String = "",
    val quote: GroupMessage? = null,
    val editing: GroupMessage? = null,
    val sentInvitations: Int? = null,
    val addedMembers: Int? = null,
    val notice: GroupNotice? = null,
    val noticeSerial: Int = 0,
) {
    /** A member as the group calls them: the nickname, then the name they joined with, then the message's author. */
    fun nameOf(uid: String, fallback: String = "Mori"): String =
        nicknames[uid] ?: room?.members?.firstOrNull { it.uid == uid }?.name ?: fallback

    /** What I see in the conversation: the feed without what I removed for myself. */
    val visible: List<GroupMessage> get() = if (hidden.isEmpty()) messages else messages.filter { it.id !in hidden }
}

/**
 * The group screens' state (owner 2026-12-03: group chat redesigned after a messenger's whole group flow): the inbox with
 * previews, pins and unread; the conversation with replies, reactions, photos, polls, "Đã xem", nicknames and the group's
 * theme; and every group setting. Messages I send show at once as "Đang gửi" until the server has them.
 */
internal class GroupChatViewModel(
    private val groupId: String?,
    private val group: GroupChatRepository,
    private val people: FriendsRepository,
    private val drafts: DraftStore,
    private val local: GroupLocalStore? = null,
) : ViewModel() {
    private val mutable = MutableStateFlow(GroupChatUi(message = drafts["draft"].orEmpty()))
    val state = mutable.asStateFlow()
    private var observers: List<Job> = emptyList()
    private var feedJob: Job? = null
    private var feedKey: Any? = null
    private var feed: List<GroupMessage> = emptyList()
    private var outbox: List<GroupMessage> = emptyList()
    private var profilesJob: Job? = null
    private var profileKey: Set<String>? = null
    private val previewJobs = HashMap<String, Pair<Any, Job>>()
    private var contactsJob: Job? = null
    private var createdId = groupChatId()
    private var messageId = groupChatId()
    private var markedAt = 0L

    init {
        refresh()
        viewModelScope.launch { GroupLocalStore.version.collect { readLocal() } }
        viewModelScope.launch {
            (people.myProfile() as? FriendsResult.Ok)?.value?.let { me ->
                mutable.update { it.copy(profiles = it.profiles + (me.uid to me)) }
            }
        }
    }

    private fun readLocal() {
        val store = local ?: return
        mutable.update { ui ->
            ui.copy(pinnedRooms = store.pinned(), unreadMarks = store.unreadMarks(),
                readUpTo = ui.rooms.associate { it.id to store.lastRead(it.id) },
                hidden = groupId?.let(store::hidden).orEmpty())
        }
    }

    fun refresh() {
        observers.forEach(Job::cancel)
        feedJob?.cancel(); feedKey = null
        mutable.update { it.copy(loading = true, failure = null) }
        observers = if (groupId == null) listOf(
            viewModelScope.launch {
                group.groups().collect { result ->
                    when (result) {
                        is FriendsResult.Ok -> {
                            mutable.update { it.copy(rooms = result.value, loading = false, failure = null) }
                            syncPreviews(result.value)
                            syncProfiles(result.value.flatMap { room -> room.members.filter { it.uid != room.mine }.take(2) }
                                .mapTo(hashSetOf()) { it.uid }.take(60).toSet())
                            readLocal()
                        }
                        is FriendsResult.Failed -> mutable.update { it.copy(rooms = emptyList(), loading = false, failure = result.failure) }
                    }
                }
            },
            viewModelScope.launch {
                group.incoming().collect { result ->
                    when (result) {
                        is FriendsResult.Ok -> mutable.update { it.copy(invitations = result.value) }
                        is FriendsResult.Failed -> mutable.update { it.copy(invitations = emptyList()) }
                    }
                }
            },
        ) else listOf(
            viewModelScope.launch {
                group.room(groupId).collect { result ->
                    when (result) {
                        is FriendsResult.Ok -> {
                            mutable.update { it.copy(room = result.value, loading = false, failure = null) }
                            ensureFeed(result.value)
                            syncProfiles(result.value.members.mapTo(hashSetOf()) { it.uid } - result.value.mine)
                        }
                        is FriendsResult.Failed -> {
                            feedJob?.cancel(); feedKey = null; feed = emptyList()
                            mutable.update { it.copy(room = null, messages = emptyList(), loading = false, failure = result.failure) }
                        }
                    }
                }
            },
            viewModelScope.launch { group.reads(groupId).collect { reads -> mutable.update { it.copy(reads = reads) } } },
            viewModelScope.launch { group.nicknames(groupId).collect { names -> mutable.update { it.copy(nicknames = names) } } },
        )
        readLocal()
    }

    /** One message listener per room and visibility; settings changes (theme, photo, name) do not restart it. */
    private fun ensureFeed(room: GroupRoom) {
        val joined = room.members.firstOrNull { it.uid == room.mine }?.joinedAt
        val key = Triple(room.id, room.showHistory, joined)
        if (key == feedKey) return
        feedKey = key
        feedJob?.cancel()
        feed = emptyList()
        publish()
        feedJob = viewModelScope.launch {
            group.messages(room).collect { result ->
                when (result) {
                    is FriendsResult.Ok -> { feed = result.value; publish(); mutable.update { it.copy(failure = null) } }
                    is FriendsResult.Failed -> mutable.update { it.copy(failure = result.failure) }
                }
            }
        }
    }

    private fun publish() {
        val arrived = feed.mapTo(hashSetOf()) { it.id }
        outbox = outbox.filter { it.id !in arrived }
        mutable.update { it.copy(messages = feed + outbox) }
    }

    private fun syncPreviews(rooms: List<GroupRoom>) {
        val keep = rooms.associateBy { it.id }
        previewJobs.keys.filter { it !in keep }.forEach { id -> previewJobs.remove(id)?.second?.cancel() }
        for (room in rooms) {
            val key = Triple(room.showHistory, room.members.firstOrNull { it.uid == room.mine }?.joinedAt, room.mine)
            if (previewJobs[room.id]?.first == key) continue
            previewJobs[room.id]?.second?.cancel()
            previewJobs[room.id] = key to viewModelScope.launch {
                group.latest(room).collect { latest ->
                    mutable.update { ui -> ui.copy(previews = if (latest == null) ui.previews - room.id else ui.previews + (room.id to latest)) }
                }
            }
        }
    }

    private fun syncProfiles(uids: Set<String>) {
        if (uids == profileKey) return
        profileKey = uids
        profilesJob?.cancel()
        if (uids.isEmpty()) return
        profilesJob = viewModelScope.launch {
            people.profiles(uids).collect { found -> mutable.update { ui -> ui.copy(profiles = ui.profiles + found) } }
        }
    }

    /** The conversation's newest message is on screen: remember it as read here and tell the group ("Đã xem"). */
    fun seen() {
        val roomId = groupId ?: return
        val latest = feed.lastOrNull() ?: return
        if (latest.sentAt <= markedAt) return
        markedAt = latest.sentAt
        local?.markRead(roomId, latest.sentAt)
        viewModelScope.launch { group.markRead(roomId) }
    }

    fun loadContacts() {
        contactsJob?.cancel()
        mutable.update { it.copy(contacts = null, writeFailure = null) }
        contactsJob = viewModelScope.launch {
            when (val result = people.overview()) {
                is FriendsResult.Ok -> mutable.update { it.copy(contacts = result.value.friends) }
                is FriendsResult.Failed -> mutable.update { it.copy(writeFailure = result.failure) }
            }
        }
    }

    /** Creates the group; with no name typed it is named after the first friends chosen, as a messenger does. */
    fun create(title: String, selected: Set<String>) {
        val id = createdId
        val targets = mutable.value.contacts.orEmpty().filter { it.uid in selected && it.chatAccess == ChatAccess.Open }
        val first = targets.firstOrNull() ?: return
        val name = title.trim().ifEmpty { targets.take(3).joinToString(", ") { it.name } }.take(60)
        runWrite {
            val made = group.create(id, name, first)
            if (made is FriendsResult.Failed) return@runWrite made
            when (val loaded = group.load(id)) {
                is FriendsResult.Failed -> loaded
                is FriendsResult.Ok -> {
                    val added = addEach(loaded.value, targets)
                    if (added is FriendsResult.Ok) {
                        createdId = groupChatId()
                        mutable.update { it.copy(opened = id) }
                    }
                    added
                }
            }
        }
    }

    fun respond(invite: GroupInvitation, accept: Boolean) = runWrite {
        group.reply(invite, accept).also {
            if (accept && it is FriendsResult.Ok) mutable.update { current -> current.copy(opened = invite.roomId) }
        }
    }

    fun opened() = mutable.update { it.copy(opened = null) }
    fun clearNotice() = mutable.update { it.copy(writeFailure = null, sentInvitations = null, addedMembers = null) }
    fun notify(notice: GroupNotice) = mutable.update { it.copy(notice = notice, noticeSerial = it.noticeSerial + 1) }

    fun updateMessage(value: String) {
        if (value.length > 2000) return
        if (mutable.value.message != value) messageId = groupChatId()
        if (mutable.value.editing == null) drafts["draft"] = value
        mutable.update { it.copy(message = value) }
    }

    fun reply(message: GroupMessage) = mutable.update { it.copy(quote = message, editing = null,
        message = if (it.editing == null) it.message else drafts["draft"].orEmpty()) }
    fun edit(message: GroupMessage) = mutable.update { it.copy(editing = message, quote = null, message = message.body) }
    fun clearQuote() = mutable.update {
        it.copy(quote = null, editing = null, message = if (it.editing == null) it.message else drafts["draft"].orEmpty())
    }

    fun send() {
        val current = mutable.value
        val room = current.room?.takeIf(GroupRoom::canWrite) ?: return
        val text = chatSendable(current.message) ?: return
        val editing = current.editing
        if (editing != null) {
            runWrite {
                group.edit(room.id, editing.id, text).also { result ->
                    if (result is FriendsResult.Ok) mutable.update { it.copy(message = drafts["draft"].orEmpty(), editing = null) }
                }
            }
            return
        }
        val reply = current.quote?.id
        drafts["draft"] = ""
        mutable.update { it.copy(message = "", quote = null) }
        enqueue(room, text, reply, restore = current.message) { id -> group.send(room.id, id, text, reply) }
    }

    /** The group's quick reaction (the send button while the field is empty), sent in one tap. */
    fun sendQuick() {
        val room = mutable.value.room?.takeIf(GroupRoom::canWrite) ?: return
        enqueue(room, room.quick, null) { id -> group.send(room.id, id, room.quick, null) }
    }

    /** A sticker (owner 2026-12-03): its emoji, shown big like a sticker. */
    fun sendSticker(text: String) {
        val room = mutable.value.room?.takeIf(GroupRoom::canWrite) ?: return
        enqueue(room, text, null) { id -> group.send(room.id, id, text, null) }
    }

    fun sendPhoto(bytes: ByteArray) {
        val room = mutable.value.room?.takeIf(GroupRoom::canWrite) ?: return
        val reply = mutable.value.quote?.id
        mutable.update { it.copy(quote = null) }
        enqueue(room, "", reply, photo = bytes, extra = true) { id -> group.send(room.id, id, "", reply, photo = bytes) }
    }

    fun photoFailed() = notify(GroupNotice.PhotoUnreadable)

    fun sendPoll(question: String, options: List<String>, multi: Boolean) {
        val room = mutable.value.room?.takeIf(GroupRoom::canWrite) ?: return
        val text = chatSendable(question) ?: return
        val poll = GroupPoll(options.map { it.trim().take(80) }.filter(String::isNotEmpty).distinct().take(GROUP_POLL_MAX_OPTIONS), multi)
        if (poll.options.size < 2) return
        enqueue(room, text, null, poll = poll, extra = true) { id -> group.send(room.id, id, text, null, poll = poll) }
    }

    private fun enqueue(room: GroupRoom, text: String, reply: String?, photo: ByteArray? = null, poll: GroupPoll? = null,
        extra: Boolean = false, restore: String? = null, write: suspend (String) -> FriendsResult<Unit>) {
        val id = messageId
        messageId = groupChatId()
        val me = room.members.firstOrNull { it.uid == room.mine }?.name.orEmpty()
        outbox = outbox + GroupMessage(id, room.mine, me, text, reply, false, emptyMap(), System.currentTimeMillis(),
            photo, poll, emptyMap(), pending = true)
        publish()
        viewModelScope.launch {
            val result = write(id)
            if (result is FriendsResult.Failed) {
                outbox = outbox.filter { it.id != id }
                publish()
                if (restore != null && mutable.value.message.isEmpty()) updateMessage(restore)
                failed(result.failure, extra)
            }
        }
    }

    private fun failed(failure: CloudFailure, extra: Boolean) {
        // New group features stay closed until the owner publishes the matching server rules.
        if (extra && failure == CloudFailure.PermissionDenied) notify(GroupNotice.NeedsServer)
        else mutable.update { it.copy(writeFailure = failure) }
    }

    fun invite(users: Set<String>) {
        val room = mutable.value.room ?: return
        val members = room.members.mapTo(hashSetOf()) { it.uid }
        val selected = mutable.value.contacts.orEmpty().filter { it.uid in users && it.uid !in members }
        if (selected.isNotEmpty()) runWrite { inviteEach(room, selected) }
    }

    fun add(users: Set<String>) {
        val room = mutable.value.room ?: return
        val selected = mutable.value.contacts.orEmpty().filter { it.uid in users && it.chatAccess == ChatAccess.Open }
        if (selected.isNotEmpty()) runWrite { addEach(room, selected) }
    }

    private suspend fun addEach(room: GroupRoom, targets: List<Friend>): FriendsResult<Unit> {
        val members = room.members.mapTo(hashSetOf()) { it.uid }
        var error: CloudFailure? = null
        var added = 0
        for (friend in targets.filter { it.uid !in members }) {
            when (val result = group.addFriend(room.id, friend)) {
                is FriendsResult.Failed -> error = result.failure
                is FriendsResult.Ok -> added++
            }
        }
        if (added > 0) mutable.update { it.copy(addedMembers = added) }
        return error?.let { FriendsResult.Failed(it) } ?: FriendsResult.Ok(Unit)
    }

    private suspend fun inviteEach(room: GroupRoom, targets: List<Friend>): FriendsResult<Unit> {
        var error: CloudFailure? = null
        var sent = 0
        for (friend in targets) {
            when (val result = group.invite(room, friend)) {
                is FriendsResult.Failed -> error = result.failure
                is FriendsResult.Ok -> sent++
            }
        }
        if (sent > 0) mutable.update { it.copy(sentInvitations = sent) }
        return error?.let { FriendsResult.Failed(it) } ?: FriendsResult.Ok(Unit)
    }

    /** Reactions and votes do not wait for other writes: each is its own small change. */
    fun react(message: GroupMessage, emoji: String?) {
        val room = mutable.value.room ?: return
        if (message.pending) return
        val next = emoji?.takeUnless { message.reactions[room.mine] == it }
        viewModelScope.launch {
            (group.react(room.id, message.id, next) as? FriendsResult.Failed)?.let { failed(it.failure, false) }
        }
    }

    fun vote(message: GroupMessage, option: Int) {
        val room = mutable.value.room ?: return
        val poll = message.poll ?: return
        if (message.pending) return
        val next = nextVote(message.votes[room.mine].orEmpty(), option, poll.multi)
        viewModelScope.launch {
            (group.vote(room.id, message.id, next) as? FriendsResult.Failed)?.let { failed(it.failure, true) }
        }
    }

    fun forward(message: GroupMessage, target: GroupRoom) {
        if (message.poll != null) return
        runWrite {
            group.send(target.id, groupChatId(), message.body, null, photo = message.photo).also {
                if (it is FriendsResult.Ok) notify(GroupNotice.Forwarded)
            }
        }
    }

    fun loadForwardTargets() {
        mutable.update { it.copy(forwardTargets = null) }
        viewModelScope.launch {
            val rooms = withTimeoutOrNull(10_000) { group.groups().filterIsInstance<FriendsResult.Ok<List<GroupRoom>>>().first().value }
            mutable.update { ui -> ui.copy(forwardTargets = rooms.orEmpty().filter { it.id != groupId && it.canWrite }) }
        }
    }

    fun hideForMe(message: GroupMessage) {
        val roomId = groupId ?: return
        local?.hide(roomId, message.id)
    }

    fun pin(message: GroupMessage) = settings(mapOf("pinnedMessage" to message.id))
    fun unpin() = settings(mapOf("pinnedMessage" to null))
    fun delete(message: GroupMessage) = onRoom { group.removeMessage(it.id, message.id) }
    fun settings(changes: Map<String, Any?>) = onRoom { group.settings(it.id, changes) }
    fun rename(name: String) {
        val clean = name.trim().take(60)
        if (clean.isNotEmpty() && clean != mutable.value.room?.name) settings(mapOf("name" to clean))
    }
    fun theme(id: String) = restyle(mapOf("theme" to chatTheme(id).id))
    fun quick(emoji: String) = restyle(mapOf("quick" to emoji.take(16)))
    fun photo(bytes: ByteArray?) = restyle(mapOf("photo" to bytes))
    private fun restyle(changes: Map<String, Any?>) = onRoom(extra = true) { group.restyle(it.id, changes) }
    fun nickname(member: GroupMember, nick: String?) = onRoom(extra = true) { group.nickname(it.id, member.uid, nick) }
    fun moderator(member: GroupMember) = onRoom { group.toggleModerator(it.id, member.uid) }
    fun transfer(member: GroupMember) = onRoom { group.transfer(it.id, member.uid) }
    fun remove(member: GroupMember) = onRoom { group.removeMember(it.id, member.uid) }
    fun leave(blockReadd: Boolean) = onRoom { room ->
        group.removeMember(room.id, room.mine, blockReadd).also {
            if (it is FriendsResult.Ok) mutable.update { it.copy(left = true) }
        }
    }
    /** The owner leaves and hands the group to [heir]; alone, the owner deletes the group instead. */
    fun ownerLeave(heir: GroupMember?) = onRoom { room ->
        (if (heir == null) group.deleteAlone(room.id) else group.ownerLeave(room.id, heir.uid)).also {
            if (it is FriendsResult.Ok) mutable.update { it.copy(left = true) }
        }
    }

    // Inbox choices kept on this phone.
    fun togglePin(room: GroupRoom) = local?.setPinned(room.id, room.id !in mutable.value.pinnedRooms)
    fun markUnread(room: GroupRoom, unread: Boolean) {
        val store = local ?: return
        if (unread) store.setUnread(room.id, true)
        else store.markRead(room.id, mutable.value.previews[room.id]?.sentAt ?: System.currentTimeMillis())
    }
    fun leaveFromInbox(room: GroupRoom) {
        if (room.mine == room.owner) return
        runWrite { group.removeMember(room.id, room.mine) }
    }

    private fun onRoom(extra: Boolean = false, action: suspend (GroupRoom) -> FriendsResult<Unit>) {
        val room = mutable.value.room ?: return
        runWrite(extra) { action(room) }
    }

    private fun runWrite(extra: Boolean = false, action: suspend () -> FriendsResult<Unit>) {
        if (mutable.value.busy) return
        mutable.update { it.copy(busy = true, writeFailure = null, sentInvitations = null, addedMembers = null) }
        viewModelScope.launch {
            val failure = (action() as? FriendsResult.Failed)?.failure
            mutable.update { it.copy(busy = false) }
            if (failure != null) failed(failure, extra)
        }
    }
}
