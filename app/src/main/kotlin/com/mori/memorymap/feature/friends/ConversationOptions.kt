package com.mori.memorymap.feature.friends

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class InboxFolder { Chats, Archived, Restricted }

data class ConversationOptions(
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val restricted: Boolean = false,
    val markedUnread: Boolean = false,
    val archivedAt: Long = 0,
    val deletedAt: Long = 0,
) {
    fun folder(latest: Long?): InboxFolder = when {
        restricted -> InboxFolder.Restricted
        archivedAt > 0 && (latest ?: 0) <= archivedAt -> InboxFolder.Archived
        else -> InboxFolder.Chats
    }
}

class ConversationOptionsStore internal constructor(private val context: Context, private val uid: String) {
    private val preferences = context.getSharedPreferences("mori-conversation-options", Context.MODE_PRIVATE)
    private fun key(pair: String, name: String) = "$uid/$pair/$name"

    fun read(pair: String): ConversationOptions = ConversationOptions(
        pinned = preferences.getBoolean(key(pair, "pin"), false),
        muted = preferences.getBoolean(key(pair, "mute"), false),
        restricted = preferences.getBoolean(key(pair, "restrict"), false),
        markedUnread = preferences.getBoolean(key(pair, "unread"), false),
        archivedAt = preferences.getLong(key(pair, "archive"), 0),
        deletedAt = preferences.getLong(key(pair, "delete"), 0),
    )

    fun change(pair: String, setting: InboxOption, set: Boolean, at: Long = 0L) {
        val edit = preferences.edit()
        when (setting) {
            InboxOption.Pin -> edit.putBoolean(key(pair, "pin"), set)
            InboxOption.Mute -> edit.putBoolean(key(pair, "mute"), set)
            InboxOption.Restrict -> edit.putBoolean(key(pair, "restrict"), set)
            InboxOption.Unread -> edit.putBoolean(key(pair, "unread"), set)
            InboxOption.Archive -> edit.putLong(key(pair, "archive"), if (set) at else 0)
            InboxOption.Delete -> edit.putLong(key(pair, "delete"), at)
                .remove(key(pair, "pin")).remove(key(pair, "archive")).remove(key(pair, "unread"))
        }
        edit.apply()
        changed.update { it + 1 }
    }

    fun markRead(pair: String, latest: Long?) {
        if (read(pair).markedUnread) change(pair, InboxOption.Unread, false)
        if (latest != null) com.mori.memorymap.feature.control.NavBadgeActivity.markChatRead(context, uid, pair, latest)
    }

    companion object {
        private val changed = MutableStateFlow(0L)
        val version = changed.asStateFlow()
    }
}

enum class InboxOption { Pin, Mute, Restrict, Unread, Archive, Delete }
