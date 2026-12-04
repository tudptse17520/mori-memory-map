package com.mori.memorymap.feature.memory

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.friends.CHAT_MAX_CHARS
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.friends.chatSendable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

@Immutable
internal data class PublicationReaction(val emoji: String?)

@Immutable
internal data class PublicationBurst(val sequence: Long, val emoji: String)

@Immutable
internal data class PublicationActions(
    val draft: String = "",
    val sending: Boolean = false,
    val sent: Boolean = false,
    val sendFailure: CloudFailure? = null,
    val reacting: Boolean = false,
    val reactionFailure: CloudFailure? = null,
    val acknowledged: PublicationReaction? = null,
    val burst: PublicationBurst? = null,
) {
    fun selection(serverEmoji: String?): String? = if (acknowledged != null) acknowledged.emoji else serverEmoji
}

/** Keeps an independent draft and one in-flight action of each kind per publication. */
internal class PublishedMemoryActionsViewModel(
    private val writeReaction: suspend (PublishedMemoryRef, String?) -> FriendsResult<Unit>,
    private val sendReply: suspend (PublishedMemoryRef, String, String) -> FriendsResult<Unit>,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val mutable = MutableStateFlow<Map<String, PublicationActions>>(emptyMap())
    val state = mutable.asStateFlow()
    private val requests = mutableMapOf<String, String>()
    private var burstSequence = 0L

    fun edit(memory: PublishedMemoryRef, draft: String) {
        val current = actions(memory)
        if (current.sending || current.draft == draft || draft.length > CHAT_MAX_CHARS) return
        requests.remove(memory.key)
        update(memory) { copy(draft = draft, sent = false, sendFailure = null) }
    }

    fun send(memory: PublishedMemoryRef) {
        val current = actions(memory)
        if (current.sending) return
        val body = chatSendable(current.draft) ?: return
        val id = requests.getOrPut(memory.key) { UUID.randomUUID().toString() }
        update(memory) { copy(sending = true, sent = false, sendFailure = null) }
        viewModelScope.launch {
            try {
                when (val result = sendReply(memory, id, body)) {
                    is FriendsResult.Ok -> {
                        requests.remove(memory.key)
                        update(memory) { copy(draft = "", sent = true) }
                    }
                    is FriendsResult.Failed -> update(memory) { copy(sendFailure = result.failure) }
                }
            } finally {
                update(memory) { copy(sending = false) }
            }
        }
    }

    fun react(memory: PublishedMemoryRef, emoji: String, serverEmoji: String?) {
        val current = actions(memory)
        if (current.reacting) return
        val next = emoji.takeUnless { it == current.selection(serverEmoji) }
        update(memory) { copy(reacting = true, reactionFailure = null) }
        viewModelScope.launch {
            var animation: PublicationBurst? = null
            try {
                when (val result = writeReaction(memory, next)) {
                    is FriendsResult.Ok -> {
                        animation = next?.let { PublicationBurst(++burstSequence, it) }
                        update(memory) { copy(acknowledged = PublicationReaction(next), burst = animation) }
                    }
                    is FriendsResult.Failed -> update(memory) { copy(reactionFailure = result.failure) }
                }
            } finally {
                update(memory) { copy(reacting = false) }
            }
            if (animation != null) {
                delay(1_320)
                update(memory) { if (burst == animation) copy(burst = null) else this }
            }
        }
    }

    fun reactionSynced(memory: PublishedMemoryRef, emoji: String?) {
        if (actions(memory).acknowledged == PublicationReaction(emoji)) update(memory) { copy(acknowledged = null) }
    }

    private fun actions(memory: PublishedMemoryRef) = mutable.value[memory.key] ?: PublicationActions()

    private fun update(memory: PublishedMemoryRef, transform: PublicationActions.() -> PublicationActions) {
        mutable.update { current ->
            val next = (current[memory.key] ?: PublicationActions()).transform()
            if (next == PublicationActions()) current - memory.key else current + (memory.key to next)
        }
    }
}
