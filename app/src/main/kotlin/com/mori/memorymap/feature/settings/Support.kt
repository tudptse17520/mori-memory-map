package com.mori.memorymap.feature.settings

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.mori.memorymap.BuildConfig
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.cloud.CloudStoreException
import com.mori.memorymap.feature.cloud.MoriFirestore
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * "Góp ý & hỗ trợ" (owner decision 2026-11-15): the person writes to Mori from Help, Mori Admin answers, the answer
 * shows here at once. tickets/{id} with messages under it (firebase/firestore.rules); only the person and admins read
 * them, and account deletion removes them. Three kinds: a question or problem, a copy of my data, deleting my data.
 */
enum class TicketKind(val key: String) { Support("support"), Export("export"), Delete("delete") }

enum class TicketCategory(val key: String) { Account("account"), Sync("sync"), Map("map"), Friends("friends"), Plus("plus"), Bug("bug"), Idea("idea"), Other("other") }

@Immutable
data class SupportTicket(val id: String, val kind: String, val category: String, val subject: String, val status: String,
    val updatedAt: Long?, val lastFromAdmin: Boolean)

@Immutable
data class SupportMessage(val id: String, val fromAdmin: Boolean, val text: String, val at: Long?, val pending: Boolean)

sealed interface SupportFeed<out T> {
    data object Loading : SupportFeed<Nothing>
    data class Ready<T>(val items: List<T>) : SupportFeed<T>
    data class Failed(val failure: CloudFailure) : SupportFeed<Nothing>
}

const val SUPPORT_SUBJECT_MAX = 120
const val SUPPORT_TEXT_MAX = 2000

/** The subject and first message as sent, or null when one is empty or too long. */
fun supportDraft(subject: String, text: String): Pair<String, String>? {
    val s = subject.trim().replace(Regex("\\s+"), " ")
    val t = text.trim()
    if (s.isEmpty() || s.length > SUPPORT_SUBJECT_MAX || t.isEmpty() || t.length > SUPPORT_TEXT_MAX) return null
    return s to t
}

interface SupportRepository {
    fun tickets(): Flow<SupportFeed<SupportTicket>>
    fun messages(ticketId: String): Flow<SupportFeed<SupportMessage>>
    suspend fun create(kind: TicketKind, category: TicketCategory, subject: String, text: String): Result<String>
    suspend fun reply(ticketId: String, text: String): Result<Unit>
}

class FirestoreSupportRepository(
    private val uid: () -> String? = { FirebaseAuth.getInstance().currentUser?.uid },
    private val name: () -> String? = { FirebaseAuth.getInstance().currentUser?.displayName },
    private val onCloudUse: (String) -> Unit = {},
    private val firestore: () -> FirebaseFirestore = MoriFirestore::get,
) : SupportRepository {
    private fun tickets(db: FirebaseFirestore) = db.collection("tickets")
    private fun failure(e: FirebaseFirestoreException?) =
        if (e?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) CloudFailure.PermissionDenied else CloudFailure.Offline

    override fun tickets(): Flow<SupportFeed<SupportTicket>> = callbackFlow {
        val me = uid() ?: run { trySend(SupportFeed.Failed(CloudFailure.PermissionDenied)); close(); return@callbackFlow }
        trySend(SupportFeed.Loading)
        val reg = tickets(firestore()).whereEqualTo("uid", me).addSnapshotListener { s, e ->
            if (e != null) { trySend(SupportFeed.Failed(failure(e))); return@addSnapshotListener }
            trySend(SupportFeed.Ready(s?.documents.orEmpty().map { d ->
                SupportTicket(d.id, d.getString("kind") ?: "support", d.getString("category") ?: "other", d.getString("subject").orEmpty(),
                    d.getString("status") ?: "open", d.getTimestamp("updatedAt")?.toDate()?.time, d.getString("lastFrom") == "admin")
            }.sortedByDescending { it.updatedAt ?: Long.MAX_VALUE }))
        }
        awaitClose { reg.remove() }
    }

    override fun messages(ticketId: String): Flow<SupportFeed<SupportMessage>> = callbackFlow {
        trySend(SupportFeed.Loading)
        val reg = tickets(firestore()).document(ticketId).collection("messages").orderBy("at", Query.Direction.ASCENDING)
            .addSnapshotListener { s, e ->
                if (e != null) { trySend(SupportFeed.Failed(failure(e))); return@addSnapshotListener }
                trySend(SupportFeed.Ready(s?.documents.orEmpty().map { d ->
                    SupportMessage(d.id, d.getString("from") == "admin", d.getString("text").orEmpty(),
                        d.getTimestamp("at")?.toDate()?.time, d.metadata.hasPendingWrites())
                }))
            }
        awaitClose { reg.remove() }
    }

    private fun newId() = UUID.randomUUID().toString().replace("-", "")

    override suspend fun create(kind: TicketKind, category: TicketCategory, subject: String, text: String): Result<String> = runCatching {
        val (s, t) = supportDraft(subject, text) ?: throw CloudStoreException(CloudFailure.Other)
        val me = uid() ?: throw CloudStoreException(CloudFailure.PermissionDenied)
        onCloudUse(me)
        val id = newId()
        MoriFirestore.call {
            val ref = tickets(firestore()).document(id)
            ref.set(mapOf("uid" to me, "name" to (name()?.trim()?.take(60)?.ifEmpty { null } ?: "Bạn Mori"), "kind" to kind.key,
                "category" to category.key, "subject" to s, "status" to "open", "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(), "lastFrom" to "user", "appVersion" to BuildConfig.VERSION_NAME.take(20))).await()
            ref.collection("messages").document(newId())
                .set(mapOf("from" to "user", "text" to t, "at" to FieldValue.serverTimestamp(), "by" to me)).await()
        }
        id
    }

    override suspend fun reply(ticketId: String, text: String): Result<Unit> = runCatching {
        val body = text.trim().takeIf { it.isNotEmpty() && it.length <= SUPPORT_TEXT_MAX } ?: throw CloudStoreException(CloudFailure.Other)
        val me = uid() ?: throw CloudStoreException(CloudFailure.PermissionDenied)
        MoriFirestore.call {
            val ref = tickets(firestore()).document(ticketId)
            ref.collection("messages").document(newId())
                .set(mapOf("from" to "user", "text" to body, "at" to FieldValue.serverTimestamp(), "by" to me)).await()
            // Writing again reopens a solved ticket for the admin.
            ref.update(mapOf("status" to "open", "lastFrom" to "user", "updatedAt" to FieldValue.serverTimestamp())).await()
        }
    }
}

/** Help's support part: my tickets live, the one open, the draft being written. */
@OptIn(ExperimentalCoroutinesApi::class)
class SupportViewModel(private val repo: SupportRepository) : ViewModel() {
    val tickets: StateFlow<SupportFeed<SupportTicket>> = repo.tickets().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SupportFeed.Loading)

    private val openId = MutableStateFlow<String?>(null)
    val open: StateFlow<String?> = openId.asStateFlow()
    val messages: StateFlow<SupportFeed<SupportMessage>> = openId.flatMapLatest { id -> id?.let(repo::messages) ?: flowOf(SupportFeed.Loading) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SupportFeed.Loading)

    val subject = TextFieldState()
    val body = TextFieldState()
    val reply = TextFieldState()

    data class Draft(val kind: TicketKind = TicketKind.Support, val category: TicketCategory = TicketCategory.Other,
        val sending: Boolean = false, val failed: Boolean = false)
    private val _draft = MutableStateFlow(Draft())
    val draft: StateFlow<Draft> = _draft.asStateFlow()

    fun open(id: String?) { openId.value = id }
    fun setKind(k: TicketKind) = _draft.update { it.copy(kind = k, failed = false) }
    fun setCategory(c: TicketCategory) = _draft.update { it.copy(category = c, failed = false) }

    fun send(onSent: (String) -> Unit) {
        val d = _draft.value
        if (d.sending || supportDraft(subject.text.toString(), body.text.toString()) == null) return
        _draft.update { it.copy(sending = true, failed = false) }
        viewModelScope.launch {
            repo.create(d.kind, d.category, subject.text.toString(), body.text.toString())
                .onSuccess { id -> subject.clearText(); body.clearText(); _draft.value = Draft(); openId.value = id; onSent(id) }
                .onFailure { _draft.update { it.copy(sending = false, failed = true) } }
        }
    }

    private val _replying = MutableStateFlow(false)
    val replying: StateFlow<Boolean> = _replying.asStateFlow()

    fun sendReply() {
        val id = openId.value ?: return
        val text = reply.text.toString()
        if (_replying.value || text.isBlank()) return
        _replying.value = true
        viewModelScope.launch {
            repo.reply(id, text).onSuccess { reply.clearText() }
            _replying.value = false
        }
    }
}
