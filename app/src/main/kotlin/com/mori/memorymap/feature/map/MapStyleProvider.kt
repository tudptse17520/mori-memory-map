package com.mori.memorymap.feature.map

import androidx.compose.runtime.Immutable
import java.net.URLEncoder
import java.util.Locale

/**
 * The map's look, provider-independent (UI09 D2). [Remote.styleJson] is a MapLibre style document whose tile URLs carry
 * the provider key, so it is never logged or shown. [Unavailable]: no key in this build → the labelled illustration.
 */
@Immutable
sealed interface MapStyle {
    data object Unavailable : MapStyle

    data class Remote(val styleJson: String, val attribution: String) : MapStyle {
        override fun toString() = "Remote(style=<withheld>, attribution=$attribution)"
    }
}

/**
 * Highest zoom with real Vietmap raster tiles (UI17 B1: tiles answer up to z20 and 404 from z21, probed 2026-11-03).
 * Declared as the source's maxzoom so MapLibre scales the z20 tiles instead of asking for tiles that do not exist,
 * which left the map black when zoomed all the way in.
 */
const val VIETMAP_MAX_TILE_ZOOM = 20

/** How far the camera may zoom: one level past the last tiles (overzoomed, still readable). */
const val MAP_MAX_CAMERA_ZOOM = 21.0

/** Drawn under the tiles: the tiles' own land colour, so a tile still loading or missing is calm, never black. */
const val MAP_BACKGROUND_COLOR = "#F7F1E6"

/** [MAP_BACKGROUND_COLOR] as the darkened tiles show it (UI20 4a). */
const val MAP_DARK_BACKGROUND_COLOR = "#1E1A17"

/** Layer ids of [vietmapRasterStyle], for the runtime paint changes (dark palette). */
const val MAP_BACKGROUND_LAYER = "mori-background"
const val MAP_RASTER_LAYER = "layer_raster_vm"

/**
 * The Vietmap raster in the dark palette (UI20 4a), offline and with no second style: brightness is inverted (min above
 * max maps the light land to near-black and dark labels to light) and hue turned 180° so water stays blue and parks
 * green; a little less saturation keeps it calm. Values are MapLibre raster paint properties.
 */
@Immutable
data class MapRasterPaint(val brightnessMin: Float, val brightnessMax: Float, val hueRotate: Float, val saturation: Float)

/** The raster paint for the palette. Pure. */
fun mapRasterPaint(dark: Boolean): MapRasterPaint =
    if (dark) MapRasterPaint(brightnessMin = 0.92f, brightnessMax = 0.08f, hueRotate = 180f, saturation = -0.3f)
    else MapRasterPaint(brightnessMin = 0f, brightnessMax = 1f, hueRotate = 0f, saturation = 0f)

/** Where the map style comes from. Swapping provider (Vietmap → another) only replaces the implementation. */
fun interface MapStyleProvider {
    fun style(): MapStyle
}

/**
 * Vietmap Tile Map (owner decision UI09; Trial plan, client key). The raster style is the one MapLibre Native draws:
 * Vietmap's vector tiles are not standard MVT/MLT (UI09 C). Attribution: the style's raster source says
 * "Vietmap@copyright"; Vietmap's terms could not be found (UI09 E5), so the minimal "© Vietmap" is shown.
 */
class VietmapStyleProvider(private val key: String) : MapStyleProvider {
    override fun style(): MapStyle = if (key.isBlank()) MapStyle.Unavailable else MapStyle.Remote(
        vietmapRasterStyle(key), ATTRIBUTION)

    companion object {
        const val ATTRIBUTION = "© Vietmap"
    }
}

/**
 * Vietmap's raster style (the same single source and layer as its styles.json, UI17 B1) built here, so the source can
 * declare [VIETMAP_MAX_TILE_ZOOM] and a background layer can sit under the tiles. The key is URL-encoded (only
 * characters that are also safe inside a JSON string). Pure.
 */
fun vietmapRasterStyle(key: String): String {
    val tiles = "https://maps.vietmap.vn/tm/{z}/{x}/{y}@2x.png?apikey=" + URLEncoder.encode(key.trim(), "UTF-8")
    return "{\"version\":8,\"sources\":{\"raster_vm\":{\"type\":\"raster\",\"tiles\":[\"$tiles\"]," +
        "\"tileSize\":256,\"minzoom\":0,\"maxzoom\":$VIETMAP_MAX_TILE_ZOOM,\"attribution\":\"Vietmap@copyright\"}}," +
        "\"layers\":[{\"id\":\"$MAP_BACKGROUND_LAYER\",\"type\":\"background\"," +
        "\"paint\":{\"background-color\":\"$MAP_BACKGROUND_COLOR\"}}," +
        "{\"id\":\"$MAP_RASTER_LAYER\",\"type\":\"raster\",\"source\":\"raster_vm\"}]}"
}

/** Why the map could not be shown; each reads differently to the user (quota ≠ offline). */
enum class MapFailure { Offline, KeyRejected, QuotaExceeded, ServiceUnavailable }

/** What the map reports to the screen. */
@Immutable
sealed interface MapStatus {
    data object Loading : MapStatus
    data object Ready : MapStatus
    data class Failed(val failure: MapFailure) : MapStatus
}

/** Marker of a request that failed without an HTTP answer (no network, DNS, timeout). */
const val MAP_NETWORK_ERROR = -1

/**
 * Failure for one map request outcome: [MAP_NETWORK_ERROR] → offline; 401/403 → key rejected (wrong, expired, or not
 * allowed for this app); 423/429 → quota used up; 5xx → service. Success, redirects and 404 (a missing tile is normal at
 * the edge of the data) are no failure. Pure.
 */
fun mapFailureOf(httpStatus: Int): MapFailure? = when (httpStatus) {
    MAP_NETWORK_ERROR -> MapFailure.Offline
    401, 403 -> MapFailure.KeyRejected
    423, 429 -> MapFailure.QuotaExceeded
    in 500..599 -> MapFailure.ServiceUnavailable
    else -> null
}

/**
 * Failure for MapLibre's "map failed to load" message (never shown or logged: it can carry the request URL and key):
 * the first 4xx/5xx status in it, else offline when the device has no network, else the service. Pure.
 */
fun mapFailureFromMessage(message: String?, online: Boolean): MapFailure {
    val status = message?.let { Regex("""\b([45]\d\d)\b""").find(it)?.groupValues?.get(1)?.toInt() }
    return status?.let(::mapFailureOf) ?: if (!online) MapFailure.Offline else MapFailure.ServiceUnavailable
}

/** Where the map should look first. */
@Immutable
sealed interface CameraTarget {
    data class Fixed(val camera: MapCamera) : CameraTarget

    /** Fit this box (degrees) in the viewport; a single point uses [SINGLE_PIN_ZOOM] instead. */
    data class Fit(val south: Double, val west: Double, val north: Double, val east: Double) : CameraTarget
}

const val SINGLE_PIN_ZOOM = 14f

/** Mainland Viet Nam with a small margin: the starting view without any memory location (never a guessed position). */
val VIET_NAM_BOUNDS = CameraTarget.Fit(south = 8.2, west = 102.1, north = 23.4, east = 109.5)

/**
 * First camera: the saved one (rotation, process death), else a box around the pins (one pin: centred at
 * [SINGLE_PIN_ZOOM]), else Viet Nam. The user's position is not used here: it is shown only when allowed and asked for.
 * Pure.
 */
fun cameraTargetOf(pins: List<MemoryPin>, saved: MapCamera?): CameraTarget = when {
    saved != null -> CameraTarget.Fixed(saved)
    pins.isEmpty() -> VIET_NAM_BOUNDS
    pins.size == 1 || pins.all { it.latitude == pins[0].latitude && it.longitude == pins[0].longitude } ->
        CameraTarget.Fixed(MapCamera(pins[0].latitude, pins[0].longitude, SINGLE_PIN_ZOOM))
    else -> CameraTarget.Fit(pins.minOf { it.latitude }, pins.minOf { it.longitude }, pins.maxOf { it.latitude },
        pins.maxOf { it.longitude })
}

/** Camera as kept in the route's saved drafts ("lat,lon,zoom"); stays on this device. Pure. */
fun encodeCamera(camera: MapCamera): String =
    String.format(Locale.ROOT, "%.6f,%.6f,%.2f", camera.latitude, camera.longitude, camera.zoom)

/** Inverse of [encodeCamera]; anything malformed or out of range → null (the map then fits the pins). Pure. */
fun decodeCamera(text: String?): MapCamera? {
    val parts = text?.split(',')?.map { it.trim().toDoubleOrNull() } ?: return null
    if (parts.size != 3 || parts.any { it == null || !it.isFinite() }) return null
    val (lat, lon, zoom) = parts.map { it!! }
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0 || zoom !in 0.0..22.0) return null
    return MapCamera(lat, lon, zoom.toFloat())
}

/** Retry of a failed map is allowed once per [MAP_RETRY_COOLDOWN_MILLIS]: no request burst on repeated taps. */
const val MAP_RETRY_COOLDOWN_MILLIS = 5_000L

/** Whether a retry at [now] is allowed after the previous one at [last] (null: none yet). Pure. */
fun mapRetryAllowed(last: Long?, now: Long): Boolean = last == null || now - last >= MAP_RETRY_COOLDOWN_MILLIS

/** At most this many extra frames per pin update when MapLibre went idle without drawing every pin in view. */
const val PIN_REPAINT_LIMIT = 3

/** Whether an idle map should draw once more: fewer pins drawn than pins in view, and attempts left. Pure. */
fun pinsNeedRepaint(inView: Int, drawn: Int, attempts: Int): Boolean = drawn < inView && attempts < PIN_REPAINT_LIMIT
