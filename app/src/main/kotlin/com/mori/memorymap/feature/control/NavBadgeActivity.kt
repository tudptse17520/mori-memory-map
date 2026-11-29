package com.mori.memorymap.feature.control

import android.content.Context
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Date

/** Private to the device. Each account has its own read positions. */
internal object NavBadgeActivity {
    data class State(val uid: String? = null, val requests: Int = 0, val unreadByPair: Map<String, Int> = emptyMap()) {
        val messages: Int get() = unreadByPair.values.sum()
    }
    private val activity = MutableStateFlow(State())
    val state = activity.asStateFlow()
    private val unread = mutableMapOf<String, List<Timestamp>>()
    private var openChat: String? = null

    fun begin(uid: String) {
        unread.clear()
        activity.value = State(uid)
    }

    fun end(uid: String) {
        if (activity.value.uid == uid) {
            unread.clear()
            activity.value = State()
        }
    }

    fun requests(uid: String, count: Int) {
        if (activity.value.uid == uid) activity.value = activity.value.copy(requests = count)
    }

    fun keepPairs(uid: String, pairs: Set<String>) {
        if (activity.value.uid != uid) return
        unread.keys.retainAll(pairs)
        publishUnread()
    }

    fun showChat(pair: String?) { openChat = pair }

    fun inChat(pair: String): Boolean = openChat == pair

    fun update(uid: String, pair: String, messages: List<Timestamp>) {
        if (activity.value.uid != uid) return
        if (messages.isNotEmpty()) unread[pair] = messages else unread.remove(pair)
        publishUnread()
    }

    private fun publishUnread() {
        activity.value = activity.value.copy(unreadByPair = unread.mapValues { it.value.size })
    }

    private fun preferences(context: Context) = context.getSharedPreferences("mori-tab-activity", Context.MODE_PRIVATE)

    fun beginTime(context: Context, uid: String): Timestamp {
        val preferences = preferences(context)
        val key = "start/$uid"
        return Timestamp(Date(preferences.getLong(key, 0L).takeIf { it > 0 } ?: System.currentTimeMillis().also {
            preferences.edit().putLong(key, it).apply()
        }))
    }

    fun lastRead(context: Context, uid: String, pair: String, start: Timestamp): Timestamp {
        val values = preferences(context).getString("read/$uid/$pair", null)?.split(':', limit = 2) ?: return start
        val seconds = values.getOrNull(0)?.toLongOrNull() ?: return start
        val nanos = values.getOrNull(1)?.toIntOrNull() ?: return start
        return if (nanos in 0..999_999_999) maxOf(start, Timestamp(seconds, nanos)) else start
    }

    fun markChatRead(context: Context, uid: String, pair: String, latestMillis: Long) {
        val stamp = Timestamp(latestMillis / 1_000, (latestMillis % 1_000).toInt() * 1_000_000 + 999_999)
        if (stamp <= lastRead(context, uid, pair, beginTime(context, uid))) return
        preferences(context).edit().putString("read/$uid/$pair", "${stamp.seconds}:${stamp.nanoseconds}").apply()
        update(uid, pair, unread[pair].orEmpty().filter { it > stamp })
    }

    fun pinsSeen(context: Context, uid: String): Set<String>? =
        preferences(context).getStringSet("pins/$uid", null)?.toSet()

    fun seePins(context: Context, uid: String, ids: Set<String>) {
        preferences(context).edit().putStringSet("pins/$uid", ids).apply()
    }
}
