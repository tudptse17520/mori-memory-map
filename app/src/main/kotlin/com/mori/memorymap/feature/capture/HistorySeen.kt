package com.mori.memorymap.feature.capture

import android.content.Context
import com.mori.memorymap.feature.memory.Memory
import java.io.File
import java.io.IOException
import java.util.concurrent.Executor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Which memories the user has already seen in the Timeline (owner request 2026-11-04: the camera's "Lịch sử" badge
 * counts memories not seen yet and goes away once the Timeline was opened). Memory ids only, in the app's private
 * storage; nothing leaves the device. [seen] is null until the first baseline, so an existing library does not show
 * as "unseen" the first time.
 */
class HistorySeen(
    private val file: File,
    /** Where the list is written (production: off the main thread; tests: in place). */
    private val background: Executor = Executor { it.run() },
) {
    private val state = MutableStateFlow(read())
    val seen: StateFlow<Set<String>?> = state.asStateFlow()

    /** The Timeline was shown with [memories]: all of them count as seen. */
    fun seeAll(memories: List<Memory>?) {
        val list = memories ?: return
        val ids = list.mapTo(HashSet()) { it.id } + state.value.orEmpty()
        val kept = ids.filterTo(HashSet()) { id -> list.any { it.id == id } }
        if (kept == state.value) return // nothing new: the Timeline asks on every list change
        state.value = kept
        background.execute {
            if (state.value !== kept) return@execute // a newer list, or a sign-out: never write this one back
            try {
                file.parentFile?.mkdirs()
                file.writeText(kept.sorted().joinToString("\n"))
            } catch (_: IOException) {
                // In memory for this run.
            }
        }
    }

    /** Sign-out (UI20 S2): the next account starts without this one's seen list. */
    fun forget() {
        state.value = null
        file.delete()
    }

    /** First run of the feature: what is already saved counts as seen. */
    fun baseline(memories: List<Memory>?) {
        if (state.value == null && memories != null) seeAll(memories)
    }

    private fun read(): Set<String>? = try {
        if (file.exists()) file.readLines().filter { it.isNotBlank() }.toSet() else null
    } catch (_: IOException) {
        null
    }

    companion object {
        @Volatile
        private var instance: HistorySeen? = null

        fun of(context: Context): HistorySeen = instance ?: synchronized(this) {
            instance ?: HistorySeen(File(context.applicationContext.filesDir, "history-seen"),
                Dispatchers.IO.asExecutor()).also { instance = it }
        }
    }
}

/** Memories not seen in the Timeline yet (0 before the first baseline). Pure. */
internal fun unseenMemoryCount(memories: List<Memory>?, seen: Set<String>?): Int =
    if (seen == null) 0 else memories.orEmpty().count { it.id !in seen }
