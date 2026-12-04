package com.mori.memorymap.feature.friends

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.cloud.CloudStoreException
import com.mori.memorymap.feature.cloud.MoriFirestore
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Text messages between two accepted friends (owner request 2026-11-04: tap a friend to message them). Data:
 * conversations/{pairId}/messages/{id} = {fromUid, text 1–2000, createdAt (server)}; no edits; the sender may delete
 * theirs. Rules in firebase/firestore.rules (UI17 L design) — they must be **published again** before this works on
 * the real project; until then the screen says the service refused. Text only: photos in chat need Storage.
 */
data class ChatMessage(
    val id: String,
    val fromMe: Boolean,
    val text: String,
    val sentAtMillis: Long?,
    val pending: Boolean,
    /** A reply to a shared memory (owner request 2026-11-12): which share, and its title as it was then. */
    val shareId: String? = null,
    val shareTitle: String? = null,
    /** A photo sent in the chat: a small JPEG (≤ 90 KB, owner decision 2026-11-09: thumbnails through Firestore). */
    val photo: ByteArray? = null,
    /** Reactions to this message: uid → emoji. */
    val reactions: Map<String, String> = emptyMap(),
    /** The emoji I reacted with, if any. */
    val myReaction: String? = null,
    val replyTo: String? = null,
    val recalled: Boolean = false,
    val voice: ByteArray? = null,
    val voiceMillis: Long = 0,
    val voiceParts: Long = 0,
    val voiceOwner: String? = null,
    /** Owner 2026-12-03: the sender changed the text after sending ("Đã chỉnh sửa"). */
    val edited: Boolean = false,
) {
    val hasVoice: Boolean get() = voice != null || voiceParts > 0

    override fun equals(other: Any?): Boolean = other is ChatMessage && other.id == id && other.text == text &&
        other.pending == pending && other.sentAtMillis == sentAtMillis && other.reactions == reactions &&
        other.voiceMillis == voiceMillis && other.edited == edited && other.recalled == recalled && other.replyTo == replyTo && other.shareId == shareId && (other.photo == null) == (photo == null)
    override fun hashCode(): Int = id.hashCode()
}

data class MessageExcerpt(val text: String, val fromMe: Boolean, val voice: Boolean = false, val atMillis: Long? = null)

/** Largest chat photo the rules accept (bytes). */
const val CHAT_VOICE_MAX_BYTES = 160_000
private const val LEGACY_INLINE_MILLIS = 45_000L
const val CHAT_PHOTO_MAX_BYTES = 92_160

/** What the chat screen shows. [messages] oldest first. */
sealed interface ChatFeed {
    data object Loading : ChatFeed
    data class Ready(val messages: List<ChatMessage>) : ChatFeed
    data class Failed(val failure: CloudFailure) : ChatFeed
}

interface ChatRepository {
    /** Live messages of [pairId] (the last [limit]), oldest first. */
    fun messages(pairId: String, limit: Long = 200): Flow<ChatFeed>

    /** Sends [text] (trimmed, 1–2000 characters). */
    suspend fun send(pairId: String, text: String): FriendsResult<Unit>

    /** Replies to share [shareId] ([shareTitle] shown in the chat), or sends a [photo]; text may be empty with a photo. */
    suspend fun send(pairId: String, text: String, shareId: String?, shareTitle: String?, photo: ByteArray?): FriendsResult<Unit> =
        send(pairId, text)

    /** Reads the original in this conversation when it has scrolled beyond the live feed. */
    fun quotedMessage(pairId: String, id: String): Flow<MessageExcerpt?> = kotlinx.coroutines.flow.flowOf(null)

    /** Number of recent messages needed to include this visible original. */
    suspend fun windowForMessage(pairId: String, id: String): Long? = null

    suspend fun sendReply(pairId: String, id: String, target: String, text: String, photo: ByteArray?): FriendsResult<Unit> =
        FriendsResult.Failed(CloudFailure.Other)

    suspend fun sendMemoryReply(pairId: String, id: String, source: String, title: String?, text: String,
        photo: ByteArray? = null): FriendsResult<Unit> = send(pairId, text, source, title, photo)

    suspend fun sendVoice(pairId: String, id: String, file: File, duration: Long, replyTo: String?): FriendsResult<Unit> =
        FriendsResult.Failed(CloudFailure.Other)

    suspend fun loadVoice(pairId: String, message: ChatMessage, target: File): Unit = error("Voice unavailable")

    /** Sets my reaction to message [messageId] to [emoji], or removes it (null). */
    suspend fun react(pairId: String, messageId: String, emoji: String?): FriendsResult<Unit> = FriendsResult.Failed(CloudFailure.Other)

    suspend fun removeMessage(pairId: String, messageId: String, forEveryone: Boolean): FriendsResult<Unit> =
        FriendsResult.Failed(CloudFailure.Other)

    /** The newest message of each of [pairIds], live (the Friends list shows it under each friend). */
    fun lastMessages(pairIds: Set<String>): Flow<Map<String, ChatMessage>> = kotlinx.coroutines.flow.flowOf(emptyMap())

    /** Deletes the signed-in user's own messages in [pairId] (account deletion). */
    suspend fun deleteMine(pairId: String): FriendsResult<Unit> = FriendsResult.Ok(Unit)
}

/** Longest message the rules accept. */
const val CHAT_MAX_CHARS = 2000

/** The text that would be sent for [draft], or null when it cannot be sent (empty or too long). Pure. */
fun chatSendable(draft: String): String? = draft.trim().takeIf { it.isNotEmpty() && it.length <= CHAT_MAX_CHARS }

internal const val MapReplyPrefix = "mappin_"
internal const val MemoryDraftPrefix = "s:"
internal fun mapReplyMemoryId(id: String): String? = id.removePrefix(MapReplyPrefix)
    .takeIf { id.startsWith(MapReplyPrefix) && it.matches(Regex("[A-Za-z0-9_-]{1,57}")) }

class FirestoreChatRepository(
    private val uid: () -> String?,
    private val firestore: () -> FirebaseFirestore = MoriFirestore::get,
) : ChatRepository {
    private fun collection(pairId: String) =
        firestore().collection("conversations").document(pairId).collection("messages")

    private fun hiddenCollection(me: String) = firestore().collection("users").document(me).collection("hiddenMessages")

    private fun hiddenIds(me: String, pairId: String): Flow<Set<String>> = callbackFlow {
        val listener = hiddenCollection(me).whereEqualTo("pairId", pairId)
            .addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { docs, error ->
            if (error != null) close(error)
            else trySend(docs?.documents.orEmpty().filterNot { it.metadata.hasPendingWrites() }
                .mapNotNull { it.getString("messageId") }.toSet())
        }
        awaitClose { listener.remove() }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun messages(pairId: String, limit: Long): Flow<ChatFeed> {
        val me = uid() ?: return flowOf(ChatFeed.Failed(CloudFailure.PermissionDenied))
        return hiddenIds(me, pairId).flatMapLatest { hidden ->
            callbackFlow<ChatFeed> {
                val registration = collection(pairId).orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(limit + hidden.size).addSnapshotListener { snapshot, error ->
                        if (error != null) close(error)
                        else if (snapshot != null) {
                            val visible = snapshot.documents.asSequence().filterNot { it.id in hidden }
                                .mapNotNull { message(it, me) }.take(limit.toInt()).toList()
                            trySend(ChatFeed.Ready(visible.asReversed()))
                        }
                    }
                awaitClose { registration.remove() }
            }
        }.catch { emit(ChatFeed.Failed(if ((it as? FirebaseFirestoreException)?.code ==
            FirebaseFirestoreException.Code.PERMISSION_DENIED) CloudFailure.PermissionDenied else CloudFailure.Offline)) }
    }

    private fun message(doc: com.google.firebase.firestore.DocumentSnapshot, me: String): ChatMessage? {
        if (doc.getBoolean("recalled") == true) {
            return ChatMessage(doc.id, doc.getString("fromUid") == me, "", doc.getTimestamp("createdAt")?.toDate()?.time,
                doc.metadata.hasPendingWrites(), recalled = true)
        }
        val text = doc.getString("text") ?: return null
        @Suppress("UNCHECKED_CAST")
        val reactions = (doc.get("reactions") as? Map<String, Any?>).orEmpty()
            .mapNotNull { (uid, value) -> (value as? String)?.let { uid to it } }.toMap()
        return ChatMessage(doc.id, doc.getString("fromUid") == me, text,
            doc.getTimestamp("createdAt")?.toDate()?.time, doc.metadata.hasPendingWrites(),
            replyTo = doc.getString("replyTo"), shareId = doc.getString("shareId"), shareTitle = doc.getString("shareTitle"),
            voiceParts = doc.getLong("voiceParts") ?: 0, voiceOwner = doc.getString("fromUid"),
            voice = doc.getBlob("voice")?.toBytes(), voiceMillis = doc.getLong("voiceMillis") ?: 0L,
            photo = doc.getBlob("photo")?.toBytes(), reactions = reactions, myReaction = reactions[me],
            edited = doc.getTimestamp("editedAt") != null)
    }

    override fun lastMessages(pairIds: Set<String>): Flow<Map<String, ChatMessage>> {
        if (pairIds.isEmpty()) return flowOf(emptyMap())
        return combine(pairIds.map { pair ->
            messages(pair, 1).map { feed -> pair to (feed as? ChatFeed.Ready)?.messages?.lastOrNull() }
        }) { entries -> buildMap { for ((pair, last) in entries) if (last != null) put(pair, last) } }
    }

    override suspend fun send(pairId: String, text: String): FriendsResult<Unit> {
        val body = chatSendable(text) ?: return FriendsResult.Failed(CloudFailure.Other)
        return try {
            val me = uid() ?: throw CloudStoreException(CloudFailure.PermissionDenied)
            MoriFirestore.call {
                collection(pairId).document(UUID.randomUUID().toString().replace("-", ""))
                    .set(mapOf("fromUid" to me, "text" to body, "createdAt" to FieldValue.serverTimestamp())).await()
            }
            FriendsResult.Ok(Unit)
        } catch (failure: CloudStoreException) {
            FriendsResult.Failed(failure.failure)
        }
    }

    override suspend fun send(pairId: String, text: String, shareId: String?, shareTitle: String?, photo: ByteArray?): FriendsResult<Unit> {
        val body = text.trim()
        if (body.length > CHAT_MAX_CHARS || (body.isEmpty() && photo == null)) return FriendsResult.Failed(CloudFailure.Other)
        if (photo != null && photo.size > CHAT_PHOTO_MAX_BYTES) return FriendsResult.Failed(CloudFailure.Other)
        return try {
            val me = uid() ?: throw CloudStoreException(CloudFailure.PermissionDenied)
            val data = buildMap<String, Any> {
                put("fromUid", me)
                put("text", body)
                put("createdAt", FieldValue.serverTimestamp())
                shareId?.let { put("shareId", it) }
                shareTitle?.take(200)?.let { put("shareTitle", it) }
                photo?.let { put("photo", com.google.firebase.firestore.Blob.fromBytes(it)) }
            }
            MoriFirestore.call { collection(pairId).document(UUID.randomUUID().toString().replace("-", "")).set(data).await() }
            FriendsResult.Ok(Unit)
        } catch (failure: CloudStoreException) {
            FriendsResult.Failed(failure.failure)
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun quotedMessage(pairId: String, id: String): Flow<MessageExcerpt?> {
        val me = uid() ?: return flowOf(null)
        return hiddenIds(me, pairId).flatMapLatest { hidden ->
            if (id in hidden) flowOf(null) else callbackFlow<MessageExcerpt?> {
                val registration = collection(pairId).document(id).addSnapshotListener { doc, _ ->
                    trySend(doc?.getString("text")?.let { MessageExcerpt(it, doc.getString("fromUid") == me,
                        doc.contains("voice") || doc.contains("voiceParts"), doc.getTimestamp("createdAt")?.toDate()?.time) })
                }
                awaitClose { registration.remove() }
            }
        }.catch { emit(null) }
    }

    override suspend fun windowForMessage(pairId: String, id: String): Long? {
        val me = uid() ?: return null
        return try {
            MoriFirestore.call {
                val source = com.google.firebase.firestore.Source.SERVER
                val doc = collection(pairId).document(id).get(source).await()
                val time = doc.getTimestamp("createdAt") ?: return@call null
                if (doc.getBoolean("recalled") == true || hiddenCollection(me).document("$pairId:$id").get(source).await().exists())
                    return@call null
                collection(pairId).whereGreaterThanOrEqualTo("createdAt", time).count()
                    .get(com.google.firebase.firestore.AggregateSource.SERVER).await().count + 24L
            }
        } catch (_: CloudStoreException) { null }
    }

    override suspend fun removeMessage(pairId: String, messageId: String, forEveryone: Boolean): FriendsResult<Unit> {
        val me = uid() ?: return FriendsResult.Failed(CloudFailure.PermissionDenied)
        return try {
            MoriFirestore.call {
                if (forEveryone) {
                    val ref = collection(pairId).document(messageId)
                    ref.firestore.runTransaction { tx ->
                        val old = tx.get(ref)
                        if (old.getBoolean("recalled") != true) tx.set(ref, mapOf(
                            "fromUid" to me, "createdAt" to old.getTimestamp("createdAt"), "recalled" to true))
                        (old.getLong("voiceParts") ?: 0) > 0
                    }.await().let { hadParts ->
                        if (hadParts) {
                            val parts = voiceCollection(me).whereEqualTo("messageId", messageId)
                            while (true) {
                                val rows = parts.limit(100).get(com.google.firebase.firestore.Source.SERVER).await().documents
                                if (rows.isEmpty()) break
                                ref.firestore.batch().apply { rows.forEach { delete(it.reference) } }.commit().await()
                            }
                        }
                    }
                } else {
                    hiddenCollection(me).document("${pairId}:${messageId}")
                        .set(mapOf("pairId" to pairId, "messageId" to messageId)).await()
                }
            }
            FriendsResult.Ok(Unit)
        } catch (failure: CloudStoreException) { FriendsResult.Failed(failure.failure) }
    }

    override suspend fun sendReply(pairId: String, id: String, target: String, text: String, photo: ByteArray?): FriendsResult<Unit> {
        return sendLinkedReply(pairId, id, mapOf("replyTo" to target), text, photo)
    }

    override suspend fun sendMemoryReply(pairId: String, id: String, source: String, title: String?, text: String,
        photo: ByteArray?): FriendsResult<Unit> = sendLinkedReply(pairId, id, buildMap {
        put("shareId", source)
        title?.take(200)?.let { put("shareTitle", it) }
    }, text, photo)

    private suspend fun sendLinkedReply(pairId: String, id: String, reference: Map<String, String>, text: String,
        photo: ByteArray?): FriendsResult<Unit> {
        if (text.length > CHAT_MAX_CHARS || (text.isBlank() && photo == null) || (photo?.size ?: 0) > CHAT_PHOTO_MAX_BYTES)
            return FriendsResult.Failed(CloudFailure.Other)
        val me = uid() ?: return FriendsResult.Failed(CloudFailure.PermissionDenied)
        val data = buildMap<String, Any> {
            put("fromUid", me)
            put("text", text)
            putAll(reference)
            put("createdAt", FieldValue.serverTimestamp())
            photo?.let { put("photo", com.google.firebase.firestore.Blob.fromBytes(it)) }
        }
        return try {
            val ref = collection(pairId).document(id)
            MoriFirestore.call {
                ref.firestore.runTransaction { tx ->
                    // A timeout can race a commit. A retry of the same reply observes its existing document.
                    if (!tx.get(ref).exists()) tx.set(ref, data)
                    Unit
                }.await()
            }
            FriendsResult.Ok(Unit)
        } catch (failure: CloudStoreException) {
            FriendsResult.Failed(failure.failure)
        }
    }

    override suspend fun sendVoice(pairId: String, id: String, file: File, duration: Long, replyTo: String?): FriendsResult<Unit> {
        val me = uid() ?: return FriendsResult.Failed(CloudFailure.PermissionDenied)
        if (file.length() <= 0 || duration <= 0) return FriendsResult.Failed(CloudFailure.Other)
        val message = collection(pairId).document(id)
        return try {
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                // Repeat a timed-out send with its original id. A completed or recalled message stays unchanged.
                if (MoriFirestore.call { message.get(com.google.firebase.firestore.Source.SERVER).await().exists() })
                    return@withContext FriendsResult.Ok(Unit)
                val data = mutableMapOf<String, Any>("fromUid" to me, "createdAt" to FieldValue.serverTimestamp(),
                    "text" to "", "voiceMillis" to duration)
                replyTo?.let { data["replyTo"] = it }
                if (file.length() <= CHAT_VOICE_MAX_BYTES && duration <= LEGACY_INLINE_MILLIS) {
                    data["voice"] = com.google.firebase.firestore.Blob.fromBytes(file.readBytes())
                } else {
                    val parts = voiceCollection(me)
                    var index = 0L
                    file.inputStream().buffered().use { input ->
                        val buffer = ByteArray(256 * 1024)
                        while (true) {
                            val size = input.read(buffer)
                            if (size < 0) break
                            val fields = mapOf("pairId" to pairId, "messageId" to id, "index" to index,
                                "audio" to com.google.firebase.firestore.Blob.fromBytes(buffer.copyOf(size)))
                            MoriFirestore.call { parts.document("${id}_$index").set(fields).await() }
                            index++
                        }
                    }
                    data["voiceParts"] = index
                }
                MoriFirestore.call { message.firestore.runTransaction { tx ->
                    if (!tx.get(message).exists()) tx.set(message, data)
                    Unit
                }.await() }
                FriendsResult.Ok(Unit)
            }
        } catch (failure: CloudStoreException) { FriendsResult.Failed(failure.failure) }
        catch (_: java.io.IOException) { FriendsResult.Failed(CloudFailure.Other) }
    }

    private fun voiceCollection(owner: String) = firestore().collection("users").document(owner).collection("chatVoiceParts")

    override suspend fun loadVoice(pairId: String, message: ChatMessage, target: File) {
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            target.outputStream().buffered().use { out ->
                if (message.voice != null) out.write(message.voice) else {
                    val parts = voiceCollection(requireNotNull(message.voiceOwner))
                    require(message.voiceParts > 0)
                    for (index in 0 until message.voiceParts) {
                        val doc = MoriFirestore.call { parts.document("${message.id}_$index")
                            .get(com.google.firebase.firestore.Source.SERVER).await() }
                        require(doc.getString("pairId") == pairId && doc.getLong("index") == index)
                        out.write(requireNotNull(doc.getBlob("audio")).toBytes())
                    }
                }
            }
        }
    }

    override suspend fun react(pairId: String, messageId: String, emoji: String?): FriendsResult<Unit> = try {
        val me = uid() ?: throw CloudStoreException(CloudFailure.PermissionDenied)
        MoriFirestore.call {
            collection(pairId).document(messageId).update("reactions.$me", emoji ?: FieldValue.delete()).await()
        }
        FriendsResult.Ok(Unit)
    } catch (failure: CloudStoreException) {
        FriendsResult.Failed(failure.failure)
    }

    override suspend fun deleteMine(pairId: String): FriendsResult<Unit> = try {
        val me = uid() ?: throw CloudStoreException(CloudFailure.PermissionDenied)
        MoriFirestore.call {
            val db = firestore()
            val mine = collection(pairId).whereEqualTo("fromUid", me).get().await().documents
            for (chunk in mine.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }
        FriendsResult.Ok(Unit)
    } catch (failure: CloudStoreException) {
        FriendsResult.Failed(failure.failure)
    }
}

data class ChatUiState(
    val friendName: String? = null,
    val replyTo: String? = null,
    val quoteJump: String? = null,
    val quoteUnavailable: Int = 0,
    val access: ChatAccess = ChatAccess.Open,
    val feed: ChatFeed = ChatFeed.Loading,
    val sending: Boolean = false,
    val sendFailure: CloudFailure? = null,
    /** The friend's live profile (photo, current name, shared birthday); null until read. */
    val profile: FriendProfile? = null,
    /** Memories shared between the two of us, both ways (owner 2026-11-16: they live in the chat). */
    val shares: List<SharedMemory> = emptyList(),
    /** The chat's theme, quick reactions and word effects, as both of us set them (owner 2026-11-16). */
    val style: ChatStyle = ChatStyle(),
) {
    val canSend: Boolean get() = access == ChatAccess.Open && (feed as? ChatFeed.Failed)?.failure != CloudFailure.PermissionDenied
}

/** One thing in the conversation: a message, or a memory one of us shared. */
sealed interface ChatItem {
    val key: String
    val atMillis: Long?
    data class Message(val message: ChatMessage) : ChatItem {
        override val key get() = "m:" + message.id
        override val atMillis get() = message.sentAtMillis
    }
    data class Memory(val share: SharedMemory) : ChatItem {
        override val key get() = "s:" + share.id
        override val atMillis get() = share.sentAtMillis
    }
}

/**
 * Messages and shared memories in one timeline, oldest first; anything still on its way (no server time yet) last.
 * A memory the recipient hid is left out of their chat. Pure.
 */
fun chatItems(messages: List<ChatMessage>, shares: List<SharedMemory>): List<ChatItem> =
    (messages.map { ChatItem.Message(it) } + shares.filterNot { it.incoming && it.hidden }.map { ChatItem.Memory(it) })
        .sortedWith(compareBy<ChatItem> { it.atMillis ?: Long.MAX_VALUE })

/** One conversation: live messages, a draft, one send at a time; a failed send keeps the draft. */
class ChatViewModel(
    private val chat: ChatRepository,
    private val friends: FriendsRepository,
    private val pairId: String,
    private val styles: ChatStyleRepository? = null,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val drafts: com.mori.memorymap.feature.auth.DraftStore? = null,
    private val deletedBefore: Long = 0L,
) : ViewModel(scope) {
    private val replyKey = "replyTo.$pairId"
    val draft = TextFieldState()
    private val cachedPerson = friends.cachedProfile(pairId)
    private val local = MutableStateFlow(ChatUiState(friendName = cachedPerson?.name, profile = cachedPerson,
        replyTo = drafts?.get(replyKey)?.takeIf { it.isNotEmpty() }))
    private val messageWindow = MutableStateFlow(200L)
    private var jumpWork: kotlinx.coroutines.Job? = null
    private var previousReply: ReplyAttempt? = null

    private class ReplyAttempt(val target: String, val body: String, val photo: ByteArray?) {
        val id = UUID.randomUUID().toString()
    }

    fun selectReply(target: String?) {
        if (local.value.sending || (target != null && !local.value.canSend)) return
        if (target != null) {
            val messages = (local.value.feed as? ChatFeed.Ready)?.messages ?: return
            if (messages.none { it.id == target && !it.pending && !it.recalled }) return
        }
        previousReply = null
        setReply(target)
    }

    internal fun selectMemoryReply(id: String) {
        if (local.value.sending || !local.value.canSend || local.value.shares.none { it.id == id && !it.hidden }) return
        previousReply = null
        setReply(MemoryDraftPrefix + id)
    }

    internal fun jumpToQuote(key: String) {
        jumpWork?.cancel()
        local.update { it.copy(quoteJump = key) }
        if (key.startsWith("s:")) {
            if (local.value.shares.none { it.id == key.removePrefix("s:") && !it.hidden }) quoteMissing()
            return
        }
        val id = key.removePrefix("m:")
        val messages = (local.value.feed as? ChatFeed.Ready)?.messages.orEmpty()
        val message = messages.find { it.id == id }
        if (message != null) {
            if (message.recalled) quoteMissing()
            return
        }
        jumpWork = viewModelScope.launch {
            val needed = chat.windowForMessage(pairId, id)
            if (needed == null) quoteMissing()
            else {
                messageWindow.value = maxOf(messageWindow.value + 1, needed)
                kotlinx.coroutines.delay(10_000)
                if (local.value.quoteJump == key) quoteMissing()
            }
        }
    }

    internal fun finishedQuoteJump(key: String) {
        local.update { if (it.quoteJump == key) it.copy(quoteJump = null) else it }
    }

    private fun quoteMissing() = local.update { it.copy(quoteJump = null, quoteUnavailable = it.quoteUnavailable + 1) }

    private fun setReply(target: String?) {
        drafts?.set(replyKey, target.orEmpty())
        local.update { it.copy(replyTo = target, sendFailure = null) }
    }

    fun removeMessage(id: String, forEveryone: Boolean) {
        val message = (local.value.feed as? ChatFeed.Ready)?.messages?.find { it.id == id } ?: return
        if (message.pending || (forEveryone && (!message.fromMe || message.recalled))) return
        viewModelScope.launch {
            when (val result = chat.removeMessage(pairId, id, forEveryone)) {
                is FriendsResult.Ok -> if (local.value.replyTo == id) setReply(null)
                is FriendsResult.Failed -> local.update { it.copy(sendFailure = result.failure) }
            }
        }
    }

    fun removeShare(id: String) {
        val share = local.value.shares.find { it.id == id } ?: return
        viewModelScope.launch {
            val result = if (share.incoming) friends.setHidden(id, true) else friends.revoke(id)
            if (result is FriendsResult.Failed) local.update { it.copy(sendFailure = result.failure) }
            else if (local.value.replyTo == MemoryDraftPrefix + id) setReply(null)
        }
    }

    fun sendVoice(id: String, file: File, duration: Long, onSent: () -> Unit) {
        if (local.value.sending || !local.value.canSend) return
        val target = local.value.replyTo
        if (target?.startsWith(MemoryDraftPrefix) == true) return
        local.update { it.copy(sending = true, sendFailure = null) }
        viewModelScope.launch {
            val result = chat.sendVoice(pairId, id, file, duration, target)
            if (result is FriendsResult.Ok) {
                setReply(null)
                onSent()
            }
            local.update { it.copy(sending = false, sendFailure = (result as? FriendsResult.Failed)?.failure) }
        }
    }

    suspend fun loadVoice(message: ChatMessage, target: File) = chat.loadVoice(pairId, message, target)

    fun quotedMessage(id: String): Flow<MessageExcerpt?> = chat.quotedMessage(pairId, id).map { excerpt ->
        excerpt?.takeIf { deletedBefore == 0L || (it.atMillis ?: 0) > deletedBefore }
    }

    val state: StateFlow<ChatUiState> = local.asStateFlow()

    init {
        viewModelScope.launch {
            friends.chatAccess(pairId).collect { access -> local.update {
                it.copy(access = access, profile = it.profile.takeIf { access == ChatAccess.Open })
            } }
        }
        viewModelScope.launch {
            messageWindow.collectLatest { window -> chat.messages(pairId, window).collect { feed ->
                if (feed == ChatFeed.Loading && local.value.feed is ChatFeed.Ready) return@collect
                val visible = if (deletedBefore == 0L || feed !is ChatFeed.Ready) feed else
                    ChatFeed.Ready(feed.messages.filter { it.pending || (it.sentAtMillis ?: 0) > deletedBefore })
                local.update { it.copy(feed = visible) }
                if (feed is ChatFeed.Ready && feed.messages.any { it.recalled && it.id == local.value.replyTo }) setReply(null)
                val jump = local.value.quoteJump?.takeIf { it.startsWith("m:") }
                if (jump != null && window > 200 && feed is ChatFeed.Failed) quoteMissing()
            } }
        }
        viewModelScope.launch {
            val friend = if (cachedPerson != null) null else
                (friends.overview() as? FriendsResult.Ok)?.value?.conversations?.firstOrNull { it.pairId == pairId }
            val otherUid = cachedPerson?.uid ?: friend?.uid
            if (friend != null) local.update { it.copy(friendName = friend.name) }
            // Their photo and name as they change them (owner 2026-11-16: a new photo shows at once).
            if (otherUid != null) friends.profiles(setOf(otherUid)).collect { profiles ->
                profiles[otherUid]?.let { profile -> local.update { if (it.access == ChatAccess.Open) it.copy(profile = profile) else it } }
            }
        }
        viewModelScope.launch {
            friends.pairShares(pairId).collect { list ->
                val visible = if (deletedBefore == 0L) list else list.filter { (it.sentAtMillis ?: it.capturedAt) > deletedBefore }
                local.update { it.copy(shares = visible) }
            }
        }
        styles?.let { repo -> viewModelScope.launch { repo.style(pairId).collect { style -> local.update { it.copy(style = style) } } } }
    }

    /** Sends a [photo] (a small JPEG, see chatPhotoBytes) with the draft as its caption, if any. */
    fun sendPhoto(photo: ByteArray) {
        val caption = draft.text.toString().trim()
        if (caption.length > CHAT_MAX_CHARS) { photoFailed(); return }
        submit(caption, photo)
    }

    /** A photo could not be read or made small enough. */
    fun photoFailed() = local.update { it.copy(sendFailure = CloudFailure.Other) }

    /** Sets my reaction to [messageId] (null: takes it back). */
    fun react(messageId: String, emoji: String?) {
        if (!local.value.canSend) return
        viewModelScope.launch {
            val result = chat.react(pairId, messageId, emoji)
            if (result is FriendsResult.Failed) local.update { it.copy(sendFailure = result.failure) }
        }
    }

    /** One tap on the quick reaction while the field is empty: sends it as a message of its own. */
    fun setQuick(emojis: List<String>) {
        if (!local.value.canSend) return
        val repo = styles ?: return
        viewModelScope.launch {
            val result = repo.setQuick(pairId, emojis)
            if (result is FriendsResult.Failed) local.update { it.copy(sendFailure = result.failure) }
        }
    }

    fun sendQuick() {
        val emoji = local.value.style.quick.firstOrNull() ?: return
        submit(emoji, clearDraft = false)
    }

    fun send() {
        val text = chatSendable(draft.text.toString()) ?: return
        submit(text)
    }

    private fun submit(body: String, photo: ByteArray? = null, clearDraft: Boolean = true) {
        if (!local.value.canSend) return
        if (local.value.sending) return
        val originalDraft = draft.text.toString()
        val attempt = local.value.replyTo?.let { target ->
            previousReply?.takeIf { it.target == target && it.body == body && it.photo.contentEquals(photo) }
                ?: ReplyAttempt(target, body, photo).also { previousReply = it }
        }
        val memory = attempt?.target?.takeIf { it.startsWith(MemoryDraftPrefix) }?.removePrefix(MemoryDraftPrefix)
        val share = memory?.let { id -> local.value.shares.find { it.id == id && !it.hidden } }
        if (memory != null && share == null) { setReply(null); quoteMissing(); return }
        local.update { it.copy(sending = true, sendFailure = null) }
        viewModelScope.launch {
            val result = when {
                attempt != null && share != null -> chat.sendMemoryReply(pairId, attempt.id, share.id, share.title, body, photo)
                attempt != null -> chat.sendReply(pairId, attempt.id, attempt.target, body, photo)
                photo != null -> chat.send(pairId, body, null, null, photo)
                else -> chat.send(pairId, body)
            }
            when (result) {
                is FriendsResult.Ok -> {
                    if (clearDraft && draft.text.toString() == originalDraft) draft.clearText()
                    previousReply = null
                    setReply(null)
                    local.update { it.copy(sending = false) }
                }
                is FriendsResult.Failed -> local.update { it.copy(sending = false, sendFailure = result.failure) }
            }
        }
    }
}
