package com.mori.memorymap.feature.control

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import com.google.firebase.firestore.DocumentSnapshot
import com.mori.memorymap.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SocialNoticeKind(val wire: String, @StringRes val label: Int, val channel: String) {
    Chat("chat", R.string.chat_push_title, "mori-chat"),
    MapPhoto("map-photo", R.string.notification_memory_label, "mori-memories"),
    SharedMemory("shared-memory", R.string.notification_memory_label, "mori-memories"),
    Reaction("map-reaction", R.string.notification_reaction_label, "mori-reactions"),
    FriendRequest("friend-request", R.string.notification_friend_request_label, "mori-friends"),
    FriendAccepted("friend-accepted", R.string.notification_friend_accepted_label, "mori-friends"),
}

private val pathPart = Regex("[A-Za-z0-9_-]{1,260}")

data class SocialNoticeTarget(val uid: String, val kind: SocialNoticeKind, val key: String) {
    companion object {
        fun read(uid: String?, kind: String?, key: String?): SocialNoticeTarget? {
            if (uid == null || !pathPart.matches(uid) || key == null) return null
            val type = SocialNoticeKind.entries.find { it.wire == kind } ?: return null
            when (type) {
                SocialNoticeKind.MapPhoto -> {
                    val parts = key.split('/')
                    if (parts.size != 2 || parts.any { !pathPart.matches(it) } || parts[0] == uid) return null
                }
                SocialNoticeKind.Chat -> if (!pathPart.matches(key) || !(key.startsWith("${uid}_") || key.endsWith("_${uid}"))) return null
                else -> if (!pathPart.matches(key)) return null
            }
            return SocialNoticeTarget(uid, type, key)
        }
    }
}

internal object SocialNoticeOpen {
    private const val UID = "com.mori.memorymap.notice.uid"
    private const val KIND = "com.mori.memorymap.notice.kind"
    private const val KEY = "com.mori.memorymap.notice.key"
    private val mutable = MutableStateFlow<SocialNoticeTarget?>(null)
    val pending = mutable.asStateFlow()

    fun receive(intent: Intent) {
        SocialNoticeTarget.read(intent.getStringExtra(UID), intent.getStringExtra(KIND), intent.getStringExtra(KEY))
            ?.let { mutable.value = it }
        // A tap is an event. Do not replay when the activity rotates.
        intent.removeExtra(UID)
        intent.removeExtra(KIND)
        intent.removeExtra(KEY)
    }

    fun write(intent: Intent, target: SocialNoticeTarget): Intent =
        intent.putExtra(UID, target.uid).putExtra(KIND, target.kind.wire).putExtra(KEY, target.key)

    fun enqueue(target: SocialNoticeTarget) { mutable.value = target }

    fun clear(target: SocialNoticeTarget) {
        mutable.compareAndSet(target, null)
    }
}

internal fun NotificationOptions.allows(kind: SocialNoticeKind?) = when (kind) {
    SocialNoticeKind.Chat -> chat
    SocialNoticeKind.MapPhoto, SocialNoticeKind.SharedMemory -> photos
    SocialNoticeKind.Reaction -> reactions
    SocialNoticeKind.FriendRequest, SocialNoticeKind.FriendAccepted -> friends
    null -> news
}

internal fun chatPreview(context: Context, row: DocumentSnapshot): String {
    val body = row.getString("text").orEmpty().replace(Regex("\\s+"), " ").trim()
    return when {
        body.isNotEmpty() -> body.take(280)
        row.contains("voice") || row.contains("voiceParts") -> context.getString(R.string.chat_banner_voice)
        row.contains("photo") -> context.getString(R.string.chat_banner_photo)
        else -> context.getString(R.string.chat_push_body)
    }
}

/** Stable event keys used by the foreground listener, the server and the phone's scheduled check. */
internal fun chatNoticeKey(pair: String, message: String) = "chat/$pair/$message"
internal fun reactionNoticeKey(id: String, millis: Long) = "map-reaction/$id/$millis"

internal fun remoteSocialNotice(context: Context, kind: SocialNoticeKind, data: Map<String, String>): PushNote? {
    val key = data["key"] ?: data["pairId"].takeIf { kind == SocialNoticeKind.Chat }
    val target = SocialNoticeTarget.read(data["recipient"], kind.wire, key) ?: return null
    val id = data["eventId"]?.takeIf { it.isNotBlank() && it.length <= 620 && '\n' !in it }
        ?: data["messageId"]?.takeIf { kind == SocialNoticeKind.Chat && pathPart.matches(it) }
            ?.let { chatNoticeKey(target.key, it) } ?: return null
    val body = data["preview"]?.trim()?.take(280)?.takeIf { it.isNotBlank() } ?: context.getString(
        when (kind) {
            SocialNoticeKind.Chat -> when (data["content"]) {
                "voice" -> R.string.chat_banner_voice
                "photo" -> R.string.chat_banner_photo
                else -> R.string.chat_push_body
            }
            SocialNoticeKind.MapPhoto, SocialNoticeKind.SharedMemory -> R.string.notification_memory_body
            SocialNoticeKind.Reaction -> R.string.notification_reaction_body
            SocialNoticeKind.FriendRequest -> R.string.notification_friend_request_body
            SocialNoticeKind.FriendAccepted -> R.string.notification_friend_accepted_body
        }, data["emoji"].orEmpty().take(32))
    return PushNote(id, data["actor"]?.trim()?.take(80)?.takeIf { it.isNotBlank() } ?: context.getString(kind.label),
        body, plus = false, target = target)
}

internal object SocialNoticeReceipts {
    private const val MAX_ENTRIES = 420

    @Synchronized
    fun claim(context: Context, uid: String, id: String): Boolean {
        val prefs = context.getSharedPreferences("mori-notice-receipts", Context.MODE_PRIVATE)
        val rows = prefs.getString(uid, null)?.lineSequence()?.toList().orEmpty()
        if (id in rows) return false
        prefs.edit().putString(uid, (rows.takeLast(MAX_ENTRIES - 1) + id).joinToString("\n")).apply()
        return true
    }
}
