package com.mori.memorymap.feature.friends

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriSheetButton
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.cloud.CloudStoreException
import com.mori.memorymap.feature.cloud.MoriFirestore
import com.mori.memorymap.feature.memory.rememberSharedPhoto
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One-to-one chat brought level with the group chat (owner 2026-12-03 "làm hết"): "Đã xem", "Đang nhập…", editing within
 * 15 minutes, forwarding, search, the photos sent, nicknames, and "Đang hoạt động" (which each person can switch off).
 * Data: conversations/{pair}/presence/{uid} {readAt, typingAt}, conversations/{pair}/nicknames/{uid}, presence/{uid}
 * {activeAt}; rules in firebase/firestore.rules.
 */
internal class ChatExtrasRepository(private val uid: () -> String?, private val firestore: () -> FirebaseFirestore = MoriFirestore::get) {
    private fun pair(pairId: String) = firestore().collection("conversations").document(pairId)

    /** The friend's markers: (readAt, typingAt) in millis. */
    fun markers(pairId: String, friend: String): Flow<Pair<Long?, Long?>> = callbackFlow {
        val listener = pair(pairId).collection("presence").document(friend).addSnapshotListener { doc, error ->
            if (error != null || doc == null) return@addSnapshotListener
            trySend(doc.getTimestamp("readAt")?.toDate()?.time to doc.getTimestamp("typingAt")?.toDate()?.time)
        }
        awaitClose { listener.remove() }
    }

    fun nicknames(pairId: String): Flow<Map<String, String>> = callbackFlow {
        val listener = pair(pairId).collection("nicknames").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            trySend(snapshot.documents.mapNotNull { d -> d.getString("nick")?.let { d.id to it } }.toMap())
        }
        awaitClose { listener.remove() }
    }

    /** When [friend] last had Mori open, null when unknown or switched off. */
    fun active(friend: String): Flow<Long?> = callbackFlow {
        val listener = firestore().collection("presence").document(friend).addSnapshotListener { doc, error ->
            trySend(if (error != null) null else doc?.getTimestamp("activeAt")?.toDate()?.time)
        }
        awaitClose { listener.remove() }
    }

    suspend fun stamp(pairId: String, field: String) = runCatching {
        val me = uid() ?: return@runCatching
        pair(pairId).collection("presence").document(me).set(mapOf(field to FieldValue.serverTimestamp()), SetOptions.merge()).await()
    }

    suspend fun heartbeat(on: Boolean) = runCatching {
        val me = uid() ?: return@runCatching
        val doc = firestore().collection("presence").document(me)
        if (on) doc.set(mapOf("activeAt" to FieldValue.serverTimestamp())).await() else doc.delete().await()
    }

    suspend fun nickname(pairId: String, member: String, nick: String?): FriendsResult<Unit> = result {
        val me = uid() ?: throw CloudStoreException(CloudFailure.PermissionDenied)
        val ref = pair(pairId).collection("nicknames").document(member)
        val clean = nick?.trim()?.take(40)?.takeIf { it.isNotEmpty() }
        if (clean == null) ref.delete().await()
        else ref.set(mapOf("nick" to clean, "by" to me, "at" to FieldValue.serverTimestamp())).await()
    }

    suspend fun edit(pairId: String, messageId: String, text: String): FriendsResult<Unit> = result {
        val body = chatSendable(text) ?: throw CloudStoreException(CloudFailure.Other)
        pair(pairId).collection("messages").document(messageId)
            .update(mapOf("text" to body, "editedAt" to FieldValue.serverTimestamp())).await()
    }

    private suspend fun result(block: suspend () -> Unit): FriendsResult<Unit> = try {
        MoriFirestore.call { block() }
        FriendsResult.Ok(Unit)
    } catch (failure: CloudStoreException) {
        FriendsResult.Failed(failure.failure)
    }
}

/** Where a message can be forwarded: a friend's chat or one of my groups. */
@Immutable
internal sealed interface ForwardTarget {
    val name: String
    data class Person(val friend: Friend) : ForwardTarget { override val name get() = friend.name }
    data class Room(val room: GroupRoom) : ForwardTarget { override val name get() = groupTitle(room) }
}

@Immutable
internal data class ChatExtrasUi(
    val friendRead: Long? = null,
    val friendTyping: Long? = null,
    val nicknames: Map<String, String> = emptyMap(),
    val friendActive: Long? = null,
    val showActive: Boolean = true,
    val targets: List<ForwardTarget>? = null,
    val forwarded: Set<String> = emptySet(),
    val notice: Int? = null,
    val noticeSerial: Int = 0,
)

/** Whether a "typing" stamp at [typingAt] still shows at [now]: within six seconds and after their last message. Pure. */
internal fun stillTyping(typingAt: Long?, now: Long, theirLatest: Long?): Boolean =
    typingAt != null && now - typingAt in -2_000L..6_000L && (theirLatest == null || typingAt > theirLatest)

/** The last message the friend has read when it is mine ("Đã xem" sits under it); null otherwise. Pure. */
internal fun seenMessage(messages: List<ChatMessage>, readAt: Long?): String? {
    if (readAt == null) return null
    val last = messages.lastOrNull { !it.pending && (it.sentAtMillis ?: Long.MAX_VALUE) <= readAt } ?: return null
    return last.id.takeIf { last.fromMe }
}

/** "Đang hoạt động" within two minutes, else minutes or hours ago (up to a day); null beyond. Pure. */
internal fun activeMinutes(activeAt: Long?, now: Long): Long? {
    if (activeAt == null) return null
    val minutes = (now - activeAt).coerceAtLeast(0) / 60_000
    return minutes.takeIf { it < 24 * 60 }
}

internal class ChatExtrasViewModel(
    private val pairId: String,
    private val me: String?,
    private val repository: ChatExtrasRepository,
    private val chat: ChatRepository,
    private val friends: FriendsRepository,
    private val groups: GroupChatRepository,
    context: Context,
) : ViewModel() {
    private val prefs = context.applicationContext.getSharedPreferences("mori-chat-extras", Context.MODE_PRIVATE)
    private val friend = pairId.split('_').firstOrNull { it != me }
    private val mutable = MutableStateFlow(ChatExtrasUi(showActive = prefs.getBoolean("$me/showActive", true)))
    val state = mutable.asStateFlow()
    private var lastTyping = 0L
    private var lastRead = 0L
    private var heartbeat: Job? = null
    private var activeJob: Job? = null

    init {
        val other = friend
        if (other != null && me != null) {
            viewModelScope.launch {
                repository.markers(pairId, other).collect { (read, typing) -> mutable.update { it.copy(friendRead = read, friendTyping = typing) } }
            }
            viewModelScope.launch { repository.nicknames(pairId).collect { names -> mutable.update { it.copy(nicknames = names) } } }
            watchActive()
        }
    }

    private fun watchActive() {
        activeJob?.cancel()
        val other = friend ?: return
        if (!mutable.value.showActive) { mutable.update { it.copy(friendActive = null) }; return }
        activeJob = viewModelScope.launch { repository.active(other).collect { at -> mutable.update { it.copy(friendActive = at) } } }
    }

    fun friendName(fallback: String?): String? = friend?.let { mutable.value.nicknames[it] } ?: fallback

    /** I am typing: tell the friend at most every three seconds. */
    fun typing() {
        val now = System.currentTimeMillis()
        if (now - lastTyping < 3_000) return
        lastTyping = now
        viewModelScope.launch { repository.stamp(pairId, "typingAt") }
    }

    /** The newest message on screen is from [at]: say I have read up to it. */
    fun read(at: Long?) {
        if (at == null || at <= lastRead) return
        lastRead = at
        viewModelScope.launch { repository.stamp(pairId, "readAt") }
    }

    /** While the chat is open: "Đang hoạt động" every minute (when I allow it). */
    fun visible(on: Boolean) {
        heartbeat?.cancel()
        if (!on || !mutable.value.showActive) return
        heartbeat = viewModelScope.launch {
            while (true) { repository.heartbeat(true); delay(60_000) }
        }
    }

    fun setShowActive(on: Boolean) {
        prefs.edit().putBoolean("$me/showActive", on).apply()
        mutable.update { it.copy(showActive = on) }
        heartbeat?.cancel()
        viewModelScope.launch { repository.heartbeat(on) }
        watchActive()
        if (on) visible(true)
    }

    fun nickname(member: String, nick: String?) = viewModelScope.launch {
        val result = repository.nickname(pairId, member, nick)
        notice(if (result is FriendsResult.Ok) R.string.groups_saved else R.string.chat_extra_failed)
    }

    fun edit(message: ChatMessage, text: String) = viewModelScope.launch {
        val result = repository.edit(pairId, message.id, text)
        notice(if (result is FriendsResult.Ok) R.string.groups_saved else R.string.chat_edit_failed)
    }

    fun loadTargets() {
        mutable.update { it.copy(targets = null, forwarded = emptySet()) }
        viewModelScope.launch {
            val people = (friends.overview() as? FriendsResult.Ok)?.value?.friends.orEmpty()
                .filter { it.pairId != pairId && it.chatAccess == ChatAccess.Open }.map { ForwardTarget.Person(it) }
            val rooms = withTimeoutOrNull(8_000) {
                groups.groups().filterIsInstance<FriendsResult.Ok<List<GroupRoom>>>().first().value
            }.orEmpty().filter { it.canWrite }.map { ForwardTarget.Room(it) }
            mutable.update { it.copy(targets = people + rooms) }
        }
    }

    fun forward(message: ChatMessage, target: ForwardTarget) {
        val key = when (target) { is ForwardTarget.Person -> target.friend.pairId; is ForwardTarget.Room -> target.room.id }
        mutable.update { it.copy(forwarded = it.forwarded + key) }
        viewModelScope.launch {
            val result = when (target) {
                is ForwardTarget.Person -> chat.send(target.friend.pairId, message.text, null, null, message.photo)
                is ForwardTarget.Room -> groups.send(target.room.id, groupChatId(), message.text, null, photo = message.photo)
            }
            if (result is FriendsResult.Failed) {
                mutable.update { it.copy(forwarded = it.forwarded - key) }
                notice(R.string.chat_extra_failed)
            }
        }
    }

    /** A sticker from the sticker sheet: sent as its emoji, shown big like a sticker. */
    fun sendSticker(text: String) {
        viewModelScope.launch {
            if (chat.send(pairId, text) is FriendsResult.Failed) notice(R.string.chat_extra_failed)
        }
    }

    fun notice(text: Int) = mutable.update { it.copy(notice = text, noticeSerial = it.noticeSerial + 1) }

    override fun onCleared() {
        heartbeat?.cancel()
    }
}

/** What a bubble deep in the list needs from the extras (edit, forward), without threading every parameter down. */
internal class ChatBubbleHooks(val onEdit: (ChatMessage) -> Unit, val onForward: (ChatMessage) -> Unit, val onCopied: () -> Unit,
    val onSticker: ((String) -> Unit)? = null)

internal val LocalChatBubbleHooks = staticCompositionLocalOf<ChatBubbleHooks?> { null }

/** Whether [message] can still be edited by me now (text, mine, within 15 minutes, not voice or recalled). Pure. */
internal fun canEdit(message: ChatMessage, now: Long): Boolean = message.fromMe && !message.recalled && !message.pending &&
    !message.hasVoice && message.text.isNotEmpty() && message.sentAtMillis != null && now - message.sentAtMillis < 15 * 60_000L

/** Three dots that rise in turn while the friend types (stops as soon as they stop). */
@Composable
internal fun TypingBubble(theme: ChatTheme) {
    val dots = List(3) { remember { Animatable(0f) } }
    dots.forEachIndexed { i, dot ->
        LaunchedEffect(Unit) {
            delay(i * 140L)
            while (true) {
                dot.animateTo(1f, tween(280))
                dot.animateTo(0f, tween(280))
                delay(420)
            }
        }
    }
    val label = stringResource(R.string.chat_typing)
    Row(Modifier.padding(top = 6.dp).clip(RoundedCornerShape(20.dp)).background(theme.panelSurface)
        .clearAndSetSemantics { contentDescription = label }.padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        dots.forEach { dot ->
            Box(Modifier.size(8.dp).graphicsLayer { translationY = -5.dp.toPx() * dot.value; alpha = .45f + .55f * dot.value }
                .background(theme.panelInk.copy(alpha = .7f), CircleShape))
        }
    }
}

/** The chat's "⋯" menu: search, photos sent, nicknames, and showing my active status. */
@Composable
internal fun ChatExtrasMenu(extras: ChatExtrasUi, onSearch: () -> Unit, onMedia: () -> Unit, onNicknames: () -> Unit,
    onActive: (Boolean) -> Unit, close: () -> Unit) {
    val theme = LocalChatTheme.current
    ChatPanel(close, "chat-extras") {
        Text(stringResource(R.string.chat_extras_title), color = theme.panelInk, style = MoriTypography.h2)
        ChatAction(stringResource(R.string.groups_search)) { close(); onSearch() }
        ChatAction(stringResource(R.string.groups_media)) { close(); onMedia() }
        ChatAction(stringResource(R.string.groups_nicknames)) { close(); onNicknames() }
        GroupSwitch(R.string.chat_show_active, extras.showActive, true, theme.panelInk, onActive)
        Text(stringResource(R.string.chat_show_active_hint), color = theme.panelInk.copy(alpha = .7f), style = MoriTypography.caption)
        ChatAction(stringResource(android.R.string.cancel), onClick = close)
    }
}

/** Nicknames of the two people in this chat. */
@Composable
internal fun ChatNicknamesPanel(me: String?, friend: String?, friendName: String, extras: ChatExtrasUi,
    onSave: (String, String?) -> Unit, close: () -> Unit) {
    val theme = LocalChatTheme.current
    var editing by remember { mutableStateOf<String?>(null) }
    ChatPanel(close, "chat-nicknames") {
        Text(stringResource(R.string.groups_nicknames), color = theme.panelInk, style = MoriTypography.h2)
        Text(stringResource(R.string.chat_nicknames_hint), color = theme.panelInk.copy(alpha = .7f), style = MoriTypography.secondary)
        val target = editing
        if (target == null) {
            listOfNotNull(friend?.let { it to friendName }, me?.let { it to "" }).forEach { (uid, name) ->
                val nick = extras.nicknames[uid]
                val label = if (uid == me) stringResource(R.string.groups_you) else name
                ChatAction(if (nick != null) "$label · $nick" else "$label · " + stringResource(R.string.groups_set_nickname)) { editing = uid }
            }
        } else {
            var text by remember(target) { mutableStateOf(extras.nicknames[target].orEmpty()) }
            GroupTextField(text, { if (it.length <= 40) text = it }, R.string.groups_nickname, ink = theme.panelInk,
                fill = theme.panelInk.copy(alpha = .06f))
            MoriSheetButton(stringResource(R.string.chat_style_save), { onSave(target, text); editing = null }, Modifier.fillMaxWidth(),
                enabled = text.isNotBlank(), prominent = true)
            if (extras.nicknames[target] != null) ChatAction(stringResource(R.string.groups_nickname_remove)) { onSave(target, null); editing = null }
        }
        ChatAction(stringResource(R.string.recipient_done), onClick = close)
    }
}

/** Every photo in the loaded chat, newest first; a tap opens it. */
@Composable
internal fun ChatMediaPanel(messages: List<ChatMessage>, close: () -> Unit) {
    val theme = LocalChatTheme.current
    val photos = remember(messages) { messages.filter { it.photo != null && !it.recalled }.asReversed() }
    var viewing by remember { mutableStateOf<ByteArray?>(null) }
    ChatPanel(close, "chat-media") {
        Text(stringResource(R.string.groups_media), color = theme.panelInk, style = MoriTypography.h2)
        if (photos.isEmpty()) Text(stringResource(R.string.groups_media_empty), color = theme.panelInk, style = MoriTypography.secondary)
        else LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().heightIn(max = 460.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(photos, key = { it.id }) { post ->
                val image = rememberSharedPhoto(checkNotNull(post.photo))
                val label = stringResource(R.string.chat_photo)
                Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(theme.panelInk.copy(alpha = .08f))
                    .clickable(role = Role.Image) { viewing = post.photo }.semantics { contentDescription = label }) {
                    if (image != null) Image(image, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                }
            }
        }
        ChatAction(stringResource(R.string.recipient_done), onClick = close)
    }
    viewing?.let { ChatPhotoViewer(it) { viewing = null } }
}

/** Editing a message I sent (within 15 minutes). */
@Composable
internal fun ChatEditPanel(message: ChatMessage, onSave: (String) -> Unit, close: () -> Unit) {
    val theme = LocalChatTheme.current
    var text by remember(message.id) { mutableStateOf(message.text) }
    ChatPanel(close, "chat-edit") {
        Text(stringResource(R.string.groups_editing), color = theme.panelInk, style = MoriTypography.h2)
        GroupTextField(text, { if (it.length <= CHAT_MAX_CHARS) text = it }, R.string.groups_edit, ink = theme.panelInk,
            fill = theme.panelInk.copy(alpha = .06f))
        MoriSheetButton(stringResource(R.string.chat_style_save), { onSave(text); close() }, Modifier.fillMaxWidth(),
            enabled = chatSendable(text) != null && text.trim() != message.text, prominent = true)
        ChatAction(stringResource(android.R.string.cancel), onClick = close)
    }
}

/** Forwarding one message to a friend or a group; each row turns into "Đã gửi". */
@Composable
internal fun ChatForwardPanel(message: ChatMessage, extras: ChatExtrasUi, onSend: (ForwardTarget) -> Unit, close: () -> Unit) {
    val theme = LocalChatTheme.current
    ChatPanel(close, "chat-forward") {
        Text(stringResource(R.string.groups_forward), color = theme.panelInk, style = MoriTypography.h2)
        Text(message.text.ifEmpty { stringResource(R.string.chat_photo) }, color = theme.panelInk.copy(alpha = .75f),
            style = MoriTypography.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val targets = extras.targets
        when {
            targets == null -> GroupLoading()
            targets.isEmpty() -> Text(stringResource(R.string.groups_forward_none), color = theme.panelInk, style = MoriTypography.secondary)
            else -> targets.forEach { target ->
                val key = when (target) { is ForwardTarget.Person -> target.friend.pairId; is ForwardTarget.Room -> target.room.id }
                val done = key in extras.forwarded
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (target) {
                        is ForwardTarget.Person -> FriendAvatar(target.name, null, 0L, 38.dp)
                        is ForwardTarget.Room -> GroupAvatar(target.room, emptyMap(), 38.dp, ring = theme.panelSurface)
                    }
                    Text(target.name, Modifier.weight(1f), color = theme.panelInk, style = MoriTypography.body, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    MoriSheetButton(stringResource(if (done) R.string.groups_forward_sent else R.string.chat_send), { onSend(target) },
                        enabled = !done, prominent = !done)
                }
            }
        }
        ChatAction(stringResource(R.string.recipient_done), onClick = close)
    }
}

internal fun copyChatText(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Mori", text))
}

/** Holding a message: copy, forward, edit (mine, 15 minutes), then the existing recall / remove choices. */
@Composable
internal fun ChatMessageOptions(message: ChatMessage, canRecall: Boolean, dismiss: () -> Unit, remove: (Boolean) -> Unit) {
    val hooks = LocalChatBubbleHooks.current
    val context = LocalContext.current
    var removing by remember { mutableStateOf(false) }
    if (removing || hooks == null) {
        ChatRemovalSheet(canRecall, true, false, dismiss, remove)
        return
    }
    val theme = LocalChatTheme.current
    ChatPanel(dismiss, "chat-message-menu") {
        Text(stringResource(R.string.chat_options), color = theme.panelInk, style = MoriTypography.h2)
        if (message.text.isNotEmpty() && !message.recalled) ChatAction(stringResource(R.string.groups_copy)) {
            copyChatText(context, message.text); hooks.onCopied(); dismiss()
        }
        if (!message.recalled && !message.hasVoice) ChatAction(stringResource(R.string.groups_forward)) { dismiss(); hooks.onForward(message) }
        if (canEdit(message, System.currentTimeMillis())) ChatAction(stringResource(R.string.groups_edit_short)) { dismiss(); hooks.onEdit(message) }
        ChatAction(stringResource(R.string.chat_remove_choices), danger = true) { removing = true }
        ChatAction(stringResource(android.R.string.cancel), onClick = dismiss)
    }
}

/** A short notice (saved, copied, could not save) rising at the bottom for two seconds. */
@Composable
internal fun BoxScope.ChatExtrasToast(extras: ChatExtrasUi) {
    var shown by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(extras.noticeSerial) {
        if (extras.notice == null) return@LaunchedEffect
        shown = extras.notice
        delay(2_000)
        shown = null
    }
    androidx.compose.animation.AnimatedVisibility(shown != null, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp),
        enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut()) {
        val text = shown ?: extras.notice
        if (text != null) Text(stringResource(text), Modifier.background(androidx.compose.ui.graphics.Color(0xEE2B2530), RoundedCornerShape(22.dp))
            .padding(horizontal = 18.dp, vertical = 11.dp), color = androidx.compose.ui.graphics.Color.White, style = MoriTypography.secondary)
    }
}
