package com.mori.memorymap.feature.friends

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.max
import kotlin.math.min

/**
 * What only this phone remembers about my groups (like a messenger's own inbox choices): groups pinned to the top, how far
 * I have read each one, groups I marked unread, and messages I removed for myself only. Per account.
 */
internal class GroupLocalStore(context: Context, private val uid: String) {
    private val preferences = context.getSharedPreferences("mori-group-local", Context.MODE_PRIVATE)
    private fun key(name: String) = "$uid/$name"

    fun pinned(): Set<String> = preferences.getStringSet(key("pinned"), emptySet()).orEmpty().toSet()
    fun setPinned(room: String, on: Boolean) = preferences.edit()
        .putStringSet(key("pinned"), if (on) pinned() + room else pinned() - room).apply().also { bump() }

    fun unreadMarks(): Set<String> = preferences.getStringSet(key("unread"), emptySet()).orEmpty().toSet()
    fun setUnread(room: String, on: Boolean) = preferences.edit()
        .putStringSet(key("unread"), if (on) unreadMarks() + room else unreadMarks() - room).apply().also { bump() }

    fun lastRead(room: String): Long = preferences.getLong(key("read/$room"), 0L)
    fun markRead(room: String, at: Long) {
        val edit = preferences.edit()
        if (at > lastRead(room)) edit.putLong(key("read/$room"), at)
        edit.putStringSet(key("unread"), unreadMarks() - room).apply().also { bump() }
    }

    private fun bump() = changed.update { it + 1 }

    companion object {
        private val changed = MutableStateFlow(0)
        /** Rises on every change, so an open inbox re-reads pins and read state when a chat marks itself read. */
        val version = changed.asStateFlow()
    }

    fun hidden(room: String): Set<String> = preferences.getStringSet(key("hidden/$room"), emptySet()).orEmpty().toSet()
    fun hide(room: String, message: String) = preferences.edit()
        .putStringSet(key("hidden/$room"), (hidden(room) + message).toList().takeLast(500).toSet()).apply().also { bump() }
}

/** Whether a group shows as unread: a newer message from someone else than my last read, or marked unread by me. Pure. */
internal fun groupUnread(latest: GroupMessage?, mine: String, lastRead: Long, marked: Boolean): Boolean =
    marked || (latest != null && latest.uid != mine && latest.sentAt > lastRead)

/** A group's display name: its own, or the first members' names when blank. Pure. */
internal fun groupTitle(room: GroupRoom, names: (GroupMember) -> String = { it.name }): String =
    room.name.ifBlank { room.members.filter { it.uid != room.mine }.take(3).joinToString(", ", transform = names) }

/** The poll's tally: votes per option and the number of people who voted. Pure. */
internal fun pollTally(poll: GroupPoll, votes: Map<String, List<Int>>): Pair<List<Int>, Int> {
    val counts = MutableList(poll.options.size) { 0 }
    votes.values.forEach { picks -> picks.distinct().forEach { if (it in counts.indices) counts[it]++ } }
    return counts to votes.count { (_, picks) -> picks.any { it in counts.indices } }
}

/** The option list after I tap [option]: one choice, or toggled among several when the poll allows it. Null: no vote. Pure. */
internal fun nextVote(current: List<Int>, option: Int, multi: Boolean): List<Int>? {
    val next = when {
        option in current -> current - option
        multi -> current + option
        else -> listOf(option)
    }
    return next.sorted().ifEmpty { null }
}

/**
 * Where "Đã xem" avatars sit: for every other member, the last of [messages] they have read up to (by [reads] time), as
 * message id to the readers. Pending messages and members without a read time are left out. Pure.
 */
internal fun seenBy(messages: List<GroupMessage>, reads: Map<String, Long>, members: List<String>, mine: String): Map<String, List<String>> {
    val sent = messages.filter { !it.pending }
    val out = LinkedHashMap<String, MutableList<String>>()
    for (member in members) {
        if (member == mine) continue
        val at = reads[member] ?: continue
        val last = sent.lastOrNull { it.sentAt <= at } ?: continue
        out.getOrPut(last.id) { mutableListOf() } += member
    }
    return out
}

/** "@Tên" mentions of [names] in [text], as index ranges (longest names first, case ignored). Pure. */
internal fun mentionRanges(text: String, names: Collection<String>): List<IntRange> {
    if ('@' !in text) return emptyList()
    val sorted = names.filter { it.isNotBlank() }.sortedByDescending { it.length }
    val out = mutableListOf<IntRange>()
    var i = text.indexOf('@')
    while (i >= 0) {
        val hit = sorted.firstOrNull { text.regionMatches(i + 1, it, 0, it.length, ignoreCase = true) }
        if (hit != null) { out += i..(i + hit.length); i = text.indexOf('@', i + hit.length + 1) } else i = text.indexOf('@', i + 1)
    }
    return out
}

/** The word being typed after "@" at the end of [text], or null when the caret is not in a mention. Pure. */
internal fun mentionQuery(text: String): String? {
    val at = text.lastIndexOf('@')
    if (at < 0 || (at > 0 && !text[at - 1].isWhitespace())) return null
    val tail = text.substring(at + 1)
    return tail.takeIf { it.length <= 24 && '\n' !in it && tail.count { c -> c == ' ' } <= 2 }
}

/** A group photo: a square JPEG at most 256 px and [GROUP_PHOTO_MAX_BYTES]; null when it cannot be read. */
internal fun groupPhotoBytes(context: Context, uri: Uri): ByteArray? = runCatching {
    val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
        val bytes = input.readBytes()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 512) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val side = min(decoded.width, decoded.height)
    val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
    val small = if (side > 256) Bitmap.createScaledBitmap(square, 256, 256, true) else square
    var quality = 88
    while (quality >= 30) {
        val out = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (out.size() <= GROUP_PHOTO_MAX_BYTES) return out.toByteArray()
        quality -= 10
    }
    null
}.getOrNull()
