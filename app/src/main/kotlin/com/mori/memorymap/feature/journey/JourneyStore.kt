package com.mori.memorymap.feature.journey

import android.content.Context
import com.mori.memorymap.feature.memory.Audience
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The recorded journeys on this device (owner decision 2026-12-03: kept on the device first): one append-only file a
 * day under files/journeys, 32 bytes a fix ([encodeTrackPoint]). Appends survive a crash (a torn record is skipped on
 * read). [changes] ticks after each append or delete, so the map redraws today's line as the traveller moves.
 */
class JourneyStore internal constructor(private val dir: File, private val zone: ZoneId = ZoneId.systemDefault()) {
    private val changed = MutableStateFlow(0L)
    val changes: StateFlow<Long> = changed.asStateFlow()

    /** The newest fix appended in this process (the live head of the line), null before one. */
    @Volatile var head: TrackPoint? = null
        private set

    fun dayOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    private fun file(day: LocalDate) = File(dir, "$day.trk")

    @Synchronized
    fun append(point: TrackPoint) {
        dir.mkdirs()
        FileOutputStream(file(dayOf(point.at)), true).use { it.write(encodeTrackPoint(point)) }
        head = point
        changed.value = changed.value + 1
    }

    /** The raw fixes of [day], oldest first; empty when none. */
    fun raw(day: LocalDate): List<TrackPoint> = file(day).takeIf { it.isFile }?.let { decodeTrackPoints(it.readBytes()) }.orEmpty()

    /** The cleaned road of [day]. */
    fun lines(day: LocalDate): List<TrackLine> = cleanTrack(raw(day))

    /** Days with a recording, newest first. */
    fun days(): List<LocalDate> = dir.listFiles().orEmpty().mapNotNull {
        if (!it.name.endsWith(".trk")) null else runCatching { LocalDate.parse(it.name.removeSuffix(".trk")) }.getOrNull()
    }.sortedDescending()

    /** Every day's cleaned road between [from] and [to] (epoch millis), for the lines between memories. */
    fun linesBetween(from: Long, to: Long): List<TrackLine> {
        if (to < from) return emptyList()
        val first = dayOf(from)
        val last = dayOf(to)
        return days().filter { !it.isBefore(first) && !it.isAfter(last) }.sorted().flatMap { lines(it) }
    }

    fun bytes(): Long = dir.listFiles().orEmpty().sumOf { it.length() }

    @Synchronized
    fun delete(day: LocalDate) {
        file(day).delete()
        changed.value = changed.value + 1
    }

    @Synchronized
    fun deleteAll() {
        dir.listFiles().orEmpty().forEach { it.delete() }
        head = null
        changed.value = changed.value + 1
    }

    companion object {
        @Volatile private var instance: JourneyStore? = null

        fun of(context: Context): JourneyStore = instance ?: synchronized(this) {
            instance ?: JourneyStore(File(context.applicationContext.filesDir, "journeys")).also { instance = it }
        }
    }
}

/** The recorder's choices, on this device (SharedPreferences "journey"). */
class JourneySettings internal constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("journey", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val flow: StateFlow<JourneyChoice> = state.asStateFlow()
    val value: JourneyChoice get() = state.value

    private fun read() = JourneyChoice(
        recording = prefs.getBoolean("recording", false),
        audience = runCatching { Audience.valueOf(prefs.getString("audience", Audience.Private.name)!!) }.getOrDefault(Audience.Private),
        disclosed = prefs.getBoolean("disclosed", false),
        pausedUntil = prefs.getLong("pausedUntil", 0L),
    )

    fun update(change: (JourneyChoice) -> JourneyChoice) {
        val next = change(state.value)
        prefs.edit().putBoolean("recording", next.recording).putString("audience", next.audience.name)
            .putBoolean("disclosed", next.disclosed).putLong("pausedUntil", next.pausedUntil).apply()
        state.value = next
    }

    companion object {
        @Volatile private var instance: JourneySettings? = null

        fun of(context: Context): JourneySettings = instance ?: synchronized(this) {
            instance ?: JourneySettings(context).also { instance = it }
        }
    }
}

/**
 * [recording]: the owner's "record all the time" switch. [audience]: who sees the road (Private: only me, the default).
 * [disclosed]: the explanation was shown and accepted before asking for location all the time (Play policy).
 * [pausedUntil]: epoch millis a pause from the notice lasts.
 */
data class JourneyChoice(
    val recording: Boolean = false,
    val audience: Audience = Audience.Private,
    val disclosed: Boolean = false,
    val pausedUntil: Long = 0L,
) {
    fun active(now: Long): Boolean = recording && now >= pausedUntil
}
