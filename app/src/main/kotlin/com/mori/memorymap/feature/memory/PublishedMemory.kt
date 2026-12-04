package com.mori.memorymap.feature.memory

import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.map.FriendMemoryPin

/** A shared memory can be addressed without a location or a decoded photo. */
@Immutable
internal data class PublishedMemoryRef(val authorUid: String, val id: String, val circle: String) {
    val key: String get() = "$authorUid/$id"
}

@Immutable
internal data class PublishedMemory(
    val id: String,
    val circle: String,
    val authorUid: String,
    val authorName: String,
    val capturedAt: Long,
    val title: String?,
    val photo: ByteArray?,
    val avatar: ByteArray? = null,
    val avatarAt: Long = 0,
    val location: MemoryLocation? = null,
    val place: String? = null,
) {
    val reference get() = PublishedMemoryRef(authorUid, id, circle)
    val key: String get() = "$authorUid/$id"
    val closeFriends: Boolean get() = circle == "closePins"

    fun asPin(): FriendMemoryPin? = location?.let {
        FriendMemoryPin(key, authorName, it.latitude, it.longitude, capturedAt, place, photo,
            authorUid, title, avatar, circle)
    }
}

@Immutable
internal data class MemoryViewer(val uid: String, val time: Long, val name: String? = null,
    val avatar: ByteArray? = null, val avatarAt: Long = 0)
