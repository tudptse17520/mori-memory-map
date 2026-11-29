package com.mori.memorymap.feature.friends

import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the line under a friend's name says: their last message, a photo, a shared memory, or nothing yet. */
@Immutable
sealed interface ConversationPreview {
    val fromMe: Boolean
    data class Text(val text: String, override val fromMe: Boolean) : ConversationPreview
    data class Recalled(override val fromMe: Boolean) : ConversationPreview
    data class Voice(override val fromMe: Boolean) : ConversationPreview
    data class Photo(override val fromMe: Boolean) : ConversationPreview
    data class Memory(val title: String?, override val fromMe: Boolean) : ConversationPreview
    data object None : ConversationPreview { override val fromMe = false }
}

/**
 * One row of the Friends list as a conversation (owner 2026-11-16: "like a messaging app"): the friend, their live photo,
 * what was said or shared last and when, and whether today is their birthday (only when they show it to friends).
 */
@Immutable
data class ConversationRow(
    val friend: Friend,
    val name: String,
    val avatar: ByteArray?,
    val avatarAt: Long,
    val preview: ConversationPreview,
    val atMillis: Long?,
    val birthdayToday: Boolean,
    val options: ConversationOptions = ConversationOptions(),
) {
    override fun equals(other: Any?): Boolean = other is ConversationRow && other.friend == friend && other.name == name &&
        other.avatarAt == avatarAt && other.avatar.contentEquals(avatar) && other.preview == preview &&
        other.atMillis == atMillis && other.birthdayToday == birthdayToday && other.options == options
    override fun hashCode(): Int = friend.pairId.hashCode()
}

/**
 * The Friends list: newest conversation first (a message or a shared memory, whichever is later), friends nobody has
 * written to yet after them by name. The live profile's name and photo win over the ones read with the list. Pure.
 */
fun conversationRows(
    friends: List<Friend>,
    profiles: Map<String, FriendProfile>,
    lastMessages: Map<String, ChatMessage>,
    shares: List<SharedMemory>,
    today: LocalDate,
): List<ConversationRow> {
    val monthDay = "%02d-%02d".format(java.util.Locale.ROOT, today.monthValue, today.dayOfMonth)
    val lastShare = shares.filterNot { it.incoming && it.hidden }.groupBy { it.pairId }.mapValues { (_, list) -> list.maxByOrNull { it.sentAtMillis ?: it.capturedAt } }
    return friends.map { friend ->
        val profile = profiles[friend.uid]
        val message = lastMessages[friend.pairId]
        val share = lastShare[friend.pairId]
        val messageAt = message?.sentAtMillis ?: if (message?.pending == true) Long.MAX_VALUE else null
        val shareAt = share?.let { it.sentAtMillis ?: it.capturedAt }
        val useShare = share != null && (messageAt == null || (shareAt ?: 0L) > messageAt)
        val preview = when {
            useShare -> ConversationPreview.Memory(share!!.title, fromMe = !share.incoming)
            message == null -> ConversationPreview.None
            message.recalled -> ConversationPreview.Recalled(message.fromMe)
            message.hasVoice -> ConversationPreview.Voice(message.fromMe)
            message.photo != null && message.text.isBlank() -> ConversationPreview.Photo(message.fromMe)
            else -> ConversationPreview.Text(message.text.replace('\n', ' '), message.fromMe)
        }
        ConversationRow(friend, profile?.name ?: friend.name, profile?.avatar, profile?.avatarAt ?: 0L, preview,
            if (useShare) shareAt else message?.sentAtMillis, profile?.birthday == monthDay)
    }.sortedWith(compareByDescending<ConversationRow> { it.atMillis ?: Long.MIN_VALUE }.thenBy { it.name.lowercase() })
}

internal fun filterConversations(rows: List<ConversationRow>, query: String): List<ConversationRow> {
    val needle = foldWords(query)
    return if (needle.isEmpty()) rows else rows.filter { needle in foldWords(it.name) }
}

/** Recent labels stay short; dates from another year include their year. */
fun conversationTime(millis: Long?, zone: ZoneId, today: LocalDate, yesterday: String, weekdays: List<String>): String {
    if (millis == null) return ""
    val at = Instant.ofEpochMilli(millis).atZone(zone)
    val day = at.toLocalDate()
    return when {
        day == today -> "%02d:%02d".format(java.util.Locale.ROOT, at.hour, at.minute)
        day == today.minusDays(1) -> yesterday
        day.isAfter(today.minusDays(7)) -> weekdays[day.dayOfWeek.value - 1]
        day.year != today.year -> "%02d/%02d/%04d".format(java.util.Locale.ROOT, day.dayOfMonth, day.monthValue, day.year)
        else -> "%02d/%02d".format(java.util.Locale.ROOT, day.dayOfMonth, day.monthValue)
    }
}
