package com.mori.memorymap.feature.streak

import android.content.Context
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What the streak knows: [Unavailable] is never read as "no days" (Figma 469:4417: "Không tự đặt lại chuỗi"). */
sealed interface StreakData {
    data object Loading : StreakData
    data object Unavailable : StreakData

    /** Counted days with the memories that counted them, and the day each surface last showed the lighting. */
    data class Ready(val days: Map<LocalDate, Set<String>>, val lit: Map<FlameSurface, LocalDate> = emptyMap()) : StreakData
}

/** Each place the flame is lit plays the lighting once a day, on its own. */
enum class FlameSurface {
    Badge,
    Home,

    /** The milestone celebration, shown once on the day a milestone is reached, wherever the streak is seen first. */
    Celebration,
}

/** Text form of [StreakData.Ready]: one "day id id…" line per day, "!surface day" for the lighting. Pure. */
internal object StreakLogCodec {
    fun encode(data: StreakData.Ready): String = buildString {
        for ((day, ids) in data.days.toSortedMap()) append(day).append(' ').append(ids.sorted().joinToString(" ")).append('\n')
        for ((surface, day) in data.lit.toSortedMap()) append('!').append(surface.name).append(' ').append(day).append('\n')
    }

    /** Null when any line cannot be understood: a damaged file is reported, not half-read into a shorter streak. */
    fun decode(text: String): StreakData.Ready? {
        val days = HashMap<LocalDate, Set<String>>()
        val lit = HashMap<FlameSurface, LocalDate>()
        try {
            for (line in text.lineSequence().filter { it.isNotBlank() }) {
                val parts = line.trim().split(' ')
                if (line.startsWith("!")) {
                    // A surface this version does not have is skipped: a later build may add some.
                    FlameSurface.entries.firstOrNull { it.name == parts[0].drop(1) }?.let { lit[it] = LocalDate.parse(parts[1]) }
                } else {
                    days[LocalDate.parse(parts[0])] = parts.drop(1).filterTo(HashSet()) { it.isNotEmpty() }
                }
            }
        } catch (_: DateTimeParseException) {
            return null
        } catch (_: IndexOutOfBoundsException) {
            return null
        }
        return StreakData.Ready(days, lit)
    }
}

/**
 * The counted days on this device, in the app's private storage (excluded from backups like everything under files/).
 * Kept apart from the memories on purpose: deleting a photo does not take back a day it earned (Figma 469:4324).
 * Reads and writes happen on [background]; a record made before the first read finishes waits for it.
 */
class StreakDayStore(
    private val file: File,
    private val background: Executor = Executor { it.run() },
) {
    private val state = MutableStateFlow<StreakData>(StreakData.Loading)
    val data: StreakData get() = state.value
    val flow: StateFlow<StreakData> = state.asStateFlow()
    private val pending = mutableListOf<(StreakData.Ready) -> StreakData.Ready>()
    private val loading = AtomicBoolean(false)

    /** Loads the log; safe to call again (Figma "Thử lại"). */
    fun load() {
        if (!loading.compareAndSet(false, true)) return
        if (state.value is StreakData.Unavailable) state.value = StreakData.Loading
        background.execute {
            val read = try {
                if (file.isFile) StreakLogCodec.decode(file.readText()) else StreakData.Ready(emptyMap())
            } catch (_: IOException) {
                null
            }
            loading.set(false)
            synchronized(pending) {
                state.value = read ?: StreakData.Unavailable
                if (read != null) pending.toList().also { pending.clear() }.forEach(::apply)
            }
        }
    }

    /** A capture saved as memory [memoryId] on [day] (the caller has checked [qualifies]). Repeats change nothing. */
    fun record(day: LocalDate, memoryId: String) = change { ready ->
        val ids = ready.days[day].orEmpty()
        if (memoryId in ids) ready else ready.copy(days = ready.days + (day to ids + memoryId))
    }

    /** [day] restored with a recovery (owner 2026-11-16): it counts like a completed day from now on. */
    fun recover(day: LocalDate) = record(day, RECOVERED_MARK)

    /** [surface] has shown the lighting for [day]. */
    fun markLit(surface: FlameSurface, day: LocalDate) = change { ready ->
        if (ready.lit[surface] == day) ready else ready.copy(lit = ready.lit + (surface to day))
    }

    private fun change(edit: (StreakData.Ready) -> StreakData.Ready) {
        synchronized(pending) {
            if (state.value is StreakData.Ready) apply(edit) else pending += edit
        }
    }

    private fun apply(edit: (StreakData.Ready) -> StreakData.Ready) {
        val before = state.value as? StreakData.Ready ?: return
        val after = edit(before)
        if (after == before) return
        state.update { after }
        background.execute { write(after) }
    }

    private fun write(snapshot: StreakData.Ready) {
        if (state.value !== snapshot) return // a newer list is on its way
        try {
            file.parentFile?.mkdirs()
            val partial = File(file.parentFile, file.name + ".tmp")
            partial.writeText(StreakLogCodec.encode(snapshot))
            if (!partial.renameTo(file)) {
                file.delete()
                partial.renameTo(file)
            }
        } catch (_: IOException) {
            // Kept in memory for this run; the next change writes everything again.
        }
    }

    /** A capture just saved as [memory]: counts when it was taken today ([qualifies]). */
    fun recordCapture(memoryId: String, capturedAtMillis: Long, savedAtMillis: Long) {
        if (qualifies(capturedAtMillis, savedAtMillis)) record(streakDay(savedAtMillis), memoryId)
    }

    companion object {
        const val RELATIVE_PATH = "streak/photo.log"

        @Volatile
        private var instance: StreakDayStore? = null

        private val chats = java.util.concurrent.ConcurrentHashMap<String, StreakDayStore>()

        /** One log per conversation. [pairId] is reduced to safe characters: it names a file. */
        fun forChat(context: Context, pairId: String): StreakDayStore = chats.getOrPut(pairId) {
            StreakDayStore(File(chatDirectory(context), pairId.filter { it.isLetterOrDigit() || it == '_' } + ".log"),
                Dispatchers.IO.asExecutor()).also { it.load() }
        }

        /** Account deletion removes the conversations' days. */
        fun forgetChats(context: Context) {
            chats.clear()
            chatDirectory(context).deleteRecursively()
        }

        private fun chatDirectory(context: Context) = File(context.applicationContext.filesDir, "streak/chat")

        fun of(context: Context): StreakDayStore = instance ?: synchronized(this) {
            instance ?: StreakDayStore(File(context.applicationContext.filesDir, RELATIVE_PATH),
                Dispatchers.IO.asExecutor()).also { instance = it; it.load() }
        }
    }
}
