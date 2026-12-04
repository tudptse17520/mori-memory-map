package com.mori.memorymap.feature.map

import com.mori.memorymap.feature.memory.awake
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.mori.memorymap.R
import com.mori.memorymap.feature.memory.Memory

/** One memory the map can place: only memories with a location the user attached (never inferred). */
@Immutable
data class MemoryPin(
    val memoryId: String,
    val latitude: Double,
    val longitude: Double,
    val createdAtMillis: Long,
    /** A video memory (owner request 2026-11-12): its marker carries a play badge. */
    val video: Boolean = false,
)

/** Where the map looks. Null in [MemoryMapCanvasState.camera]: the provider chooses (e.g. fit the pins). */
@Immutable
data class MapCamera(val latitude: Double, val longitude: Double, val zoom: Float)

/**
 * What a map draws. [myLocationAllowed]: the foreground location grant the user gave (A.7); a provider shows the
 * current-location layer only then, and never asks for location by itself. [reloadRequest] / [locateRequest]: serials
 * the screen bumps to ask for a new style load (retry) or for the camera to go to the user's position (Action/pin).
 */
@Immutable
data class MemoryMapCanvasState(
    val pins: List<MemoryPin> = emptyList(),
    val camera: MapCamera? = null,
    val myLocationAllowed: Boolean = false,
    val reloadRequest: Int = 0,
    val locateRequest: Int = 0,
    /** A camera move to perform (the flight through memories); a new [FlyRequest.serial] moves again. */
    val fly: FlyRequest? = null,
    /** "Bản đồ nghệ thuật" (Mori+): how the tiles are painted. */
    val art: MapArt = MapArt.Classic,
    /** Friends sharing live location both ways (Mori+). */
    val friends: List<com.mori.memorymap.feature.live.LiveFriendPin> = emptyList(),
    /** Memories friends shared with the user, where they chose to show the place (2026-11-17). */
    val friendMemories: List<FriendMemoryPin> = emptyList(),
    val unreadFriends: Set<String> = emptySet(),
    val receivedEmoji: Map<String, String> = emptyMap(),
    val sentEmoji: Map<String, String> = emptyMap(),
    /** The roads recorded on this device and shared by friends (owner request 2026-12-03). */
    val journey: com.mori.memorymap.feature.journey.JourneyMapState = com.mori.memorymap.feature.journey.JourneyMapState(),
)

/**
 * What a map reports back. [onMarkerSelected] → D.3 Memory Detail; [onCameraMoved] keeps the camera across recreation
 * (and process death, via the route drafts); [onLocateRequested] is Action/pin; [onLocationPermissionNeeded]: a locate
 * request without the grant; [onLocateFailed]: granted but no position known yet; [onStatus]: loading / ready / failed.
 */
@Immutable
class MemoryMapCanvasEvents(
    val onMarkerSelected: (memoryId: String) -> Unit = {},
    /** A Marker/Cluster was tapped: its memories, newest first (UI13 C → Cluster sheet 18:321). */
    val onClusterSelected: (memoryIds: List<String>) -> Unit = {},
    val onCameraMoved: (MapCamera) -> Unit = {},
    val onLocateRequested: () -> Unit = {},
    val onLocationPermissionNeeded: () -> Unit = {},
    val onLocateFailed: () -> Unit = {},
    val onStatus: (MapStatus) -> Unit = {},
    /** A live friend's avatar was tapped (Mori+). */
    val onFriendSelected: (uid: String) -> Unit = {},
    /** The selected group contains published photos from friends and may include the account's local memories. */
    val onMapPhotosSelected: (own: List<String>, friends: List<String>) -> Unit = { _, _ -> },
    /** The camera started (true) or stopped (false) moving, for any reason (audit B5: the glass rests meanwhile). */
    val onMovingChanged: (Boolean) -> Unit = {},
)

/**
 * Provider-independent map slot of B.1 Memory Map 32:354. The screen only knows this contract: [IllustrationMapCanvas]
 * when the build has no map key, otherwise the MapLibre adapter on the Vietmap style (UI09). A real map draws
 * [MemoryMapCanvasState.pins] and shared pins as photos that group when their markers would overlap.
 */
interface MemoryMapCanvas {
    /** False for the illustration: the screen then says "minh hoạ" and draws no pins of its own. */
    val showsGeography: Boolean

    /** Data/map credit the screen must keep visible (null: nothing to credit, the illustration). */
    val attribution: String? get() = null

    @Composable
    fun Draw(state: MemoryMapCanvasState, events: MemoryMapCanvasEvents, modifier: Modifier)
}

/**
 * Map/Canvas 11:9 as a neutral illustration, never a real map: no tiles, no position, no place names (the Figma canvas
 * labels name real districts and would read as a located map), no pins. It says so to assistive technology too.
 */
object IllustrationMapCanvas : MemoryMapCanvas {
    override val showsGeography = false

    @Composable
    override fun Draw(state: MemoryMapCanvasState, events: MemoryMapCanvasEvents, modifier: Modifier) {
        val description = stringResource(R.string.map_illustration_notice)
        Image(painterResource(R.drawable.map_canvas), contentDescription = null,
            modifier.semantics { contentDescription = description }, contentScale = ContentScale.Crop)
    }
}

/**
 * Pins of [memories] (null: store unavailable → none): only finite coordinates inside the WGS84 range, newest first,
 * so a provider never receives a point it cannot place.
 */
internal fun memoryPinsOf(memories: List<Memory>?): List<MemoryPin> = memories.orEmpty().awake().mapNotNull { memory ->
    val location = memory.location ?: return@mapNotNull null
    val lat = location.latitude
    val lon = location.longitude
    if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapNotNull null
    MemoryPin(memory.id, lat, lon, memory.createdAtMillis, video = memory.videoFile != null)
}.sortedByDescending { it.createdAtMillis }
