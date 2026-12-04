package com.mori.memorymap.feature.journey

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.mori.memorymap.feature.map.RoutePoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

/** How many earlier days of the user's own road stay on the map, faded (today is the bright one). */
const val PAST_DAYS_ON_MAP = 6L

/** The recorded road between two moments, for the lines between memories ([com.mori.memorymap.feature.map.MemoryRouteLayers]). */
@Stable
fun interface JourneyTracks {
    fun linesBetween(from: Long, to: Long): List<TrackLine>
}

/** A friend's shared road as drawn: [hue] keeps one friend one colour. */
@Immutable
data class FriendJourneyLine(val uid: String, val name: String, val lines: List<List<RoutePoint>>, val hue: Int)

/** What the map draws of the journeys (owner request 2026-12-03). */
@Immutable
data class JourneyMapState(
    val recording: Boolean = false,
    val today: List<List<RoutePoint>> = emptyList(),
    val past: List<List<RoutePoint>> = emptyList(),
    /** Where the user was last seen today: the head of the bright line. */
    val head: RoutePoint? = null,
    val metresToday: Double = 0.0,
    val friends: List<FriendJourneyLine> = emptyList(),
    val tracks: JourneyTracks? = null,
)

/** A friend's colour on the map, from their id: violet, sky, mint, lilac or teal (never the user's warm road). Pure. */
fun friendHue(uid: String): Int = FRIEND_HUES[Math.floorMod(uid.hashCode(), FRIEND_HUES.size)]

private val FRIEND_HUES = intArrayOf(0xFF7C6CFF.toInt(), 0xFF3FA9F5.toInt(), 0xFF2EC4A0.toInt(), 0xFFB57CFF.toInt(), 0xFF20B2C8.toInt())

internal fun List<TrackPoint>.route(): List<RoutePoint> = map { RoutePoint(it.longitude, it.latitude) }

/**
 * The journeys for the map, live: today's road from this device (redrawn at most every [REDRAW_MILLIS] while the
 * user moves), the last [PAST_DAYS_ON_MAP] days (the server's snapped road when there is one), and friends' shared roads.
 */
class JourneyFeed internal constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store = JourneyStore.of(context)
    private val matchedCache = HashMap<String, List<List<RoutePoint>>?>()
    private val tracks = JourneyTracks { from, to -> store.linesBetween(from, to) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val own: Flow<JourneyMapState> = store.changes.onEach { delay(REDRAW_MILLIS) }.mapLatest {
        val now = System.currentTimeMillis()
        val day = store.dayOf(now)
        val today = store.lines(day)
        val past = store.days().filter { it.isBefore(day) && !it.isBefore(day.minusDays(PAST_DAYS_ON_MAP)) }.flatMap { past ->
            val lines = store.lines(past)
            val endedAt = lines.lastOrNull()?.endedAt ?: return@flatMap emptyList()
            matchedLines(past.toString(), endedAt) ?: lines.map { it.points.route() }
        }
        JourneyMapState(today = today.map { it.points.route() }, past = past,
            head = store.head?.takeIf { store.dayOf(it.at) == day }?.let { RoutePoint(it.longitude, it.latitude) }
                ?: today.lastOrNull()?.points?.lastOrNull()?.let { RoutePoint(it.longitude, it.latitude) },
            metresToday = today.sumOf { it.metres }, tracks = tracks)
    }.flowOn(Dispatchers.IO)

    private suspend fun matchedLines(day: String, endedAt: Long): List<List<RoutePoint>>? {
        val key = "$day@$endedAt"
        if (matchedCache.containsKey(key)) return matchedCache[key]
        val me = com.mori.memorymap.feature.cloud.CloudServices.of(context).uid() ?: return null
        val text = JourneyUploader.of(context).matched(me, day, endedAt)
        val lines = text?.let { decodeTrackLines(it) }?.filter { it.size >= 2 }?.map { it.route() }?.takeIf { it.isNotEmpty() }
        matchedCache[key] = lines
        return lines
    }

    val state: StateFlow<JourneyMapState> = combine(own, JourneySettings.of(context).flow,
        JourneyUploader.of(context).friendJourneys().map { list ->
            list.groupBy { it.uid }.map { (uid, days) ->
                FriendJourneyLine(uid, days.first().name, days.flatMap { day -> day.lines.map { it.route() } }, friendHue(uid))
            }
        }.distinctUntilChanged()) { mine, choice, friends ->
        mine.copy(recording = choice.active(System.currentTimeMillis()), friends = friends)
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), JourneyMapState(tracks = tracks))

    companion object {
        private const val REDRAW_MILLIS = 2_500L
        @Volatile private var instance: JourneyFeed? = null

        fun of(context: Context): JourneyFeed = instance ?: synchronized(this) {
            instance ?: JourneyFeed(context.applicationContext).also { instance = it }
        }
    }
}
