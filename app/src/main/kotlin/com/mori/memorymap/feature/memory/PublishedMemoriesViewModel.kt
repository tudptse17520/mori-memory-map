package com.mori.memorymap.feature.memory

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.control.NavBadgeActivity
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.map.FirestoreMapAlbum
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class PublishedFeed(
    val account: String? = null,
    val memories: List<PublishedMemory> = emptyList(),
    val seen: Set<String> = emptySet(),
    val loading: Boolean = true,
)

/** One authenticated feed is shared by the Camera, Friends and Map. */
internal class PublishedMemoriesViewModel(context: Context, private val album: () -> FirestoreMapAlbum) : ViewModel() {
    private val app = context.applicationContext
    private val mutable = MutableStateFlow(PublishedFeed())
    val state = mutable.asStateFlow()
    private var synced = emptySet<String>()
    private val writing = mutableSetOf<Pair<String, String>>()

    suspend fun observe(account: String) = coroutineScope {
        synced = emptySet()
        mutable.value = PublishedFeed(account, seen = NavBadgeActivity.pinsSeen(app, account).orEmpty())
        val repository = album()
        try {
            launch {
                repository.viewedKeys(account).collect { keys ->
                    synced = synced + keys
                    mutable.update { it.copy(seen = it.seen + keys) }
                }
            }
            repository.visibleMemories().collect { posts ->
                mutable.update { it.copy(memories = posts, loading = false) }
            }
        } finally {
            if (mutable.value.account == account) mutable.value = PublishedFeed()
        }
    }

    fun opened(key: String) {
        val state = mutable.value
        val account = state.account ?: return
        val post = state.memories.firstOrNull { it.key == key && it.photo != null } ?: return
        if (key !in state.seen) {
            val seen = state.seen + key
            mutable.update { it.copy(seen = seen) }
            NavBadgeActivity.seePins(app, account, seen)
        }
        val request = account to key
        if (key in synced || !writing.add(request)) return
        viewModelScope.launch {
            try {
                if (album().markViewed(account, post) is FriendsResult.Ok && mutable.value.account == account) synced = synced + key
            } finally { writing.remove(request) }
        }
    }
}
