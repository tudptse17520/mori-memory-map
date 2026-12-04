package com.mori.memorymap.feature.map

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Shader
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.LruCache
import android.view.View
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mori.memorymap.BuildConfig
import com.mori.memorymap.R
import com.mori.memorymap.feature.capture.decodeSampled
import java.io.File
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import com.mori.memorymap.designsystem.MoriPalette
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.LocationComponentOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.log.Logger
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/**
 * The map canvas of this build: MapLibre Native on the Vietmap style when the build has a Tilemap key, else the
 * labelled illustration (UI09 D2). The key is read here and in [VietmapStyleProvider] only, never in a screen.
 */
object MemoryMapCanvases {
    fun forThisBuild(photo: (memoryId: String) -> File?): MemoryMapCanvas =
        when (val style = VietmapStyleProvider(BuildConfig.VIETMAP_TILEMAP_KEY).style()) {
            MapStyle.Unavailable -> IllustrationMapCanvas
            is MapStyle.Remote -> MapLibreMapCanvas(style, photo)
        }
}

/**
 * MapLibre Native adapter of [MemoryMapCanvas] (UI09 E). Everything MapLibre-specific stays in this file.
 * - Lifecycle: the MapView follows the host lifecycle (create … destroy) and low-memory callbacks; it is destroyed
 *   when it leaves the composition, so no Activity outlives its screen. A camera the user moved is reported on idle
 *   and comes back from [MemoryMapCanvasState.camera] (rotation, process death via the route drafts).
 * - Pins: Marker/Photo 10:229 drawn from the memory's own photo (64 dp, radius 16, 4 dp white inside stroke, the
 *   Figma drop shadow) and Icon/pin exported from Figma; tap → [MemoryMapCanvasEvents.onMarkerSelected]. Pins
 *   closer than one marker at the current zoom are drawn as Marker/Cluster 10:237 ([clusterPins], UI12 E); a tap on
 *   a cluster reports its memories ([MemoryMapCanvasEvents.onClusterSelected] → Cluster sheet, UI13 C).
 * - Privacy: requests go to the style's hosts only (Vietmap); MapLibre's request logging and URL printing are off
 *   so the key in tile URLs never reaches logcat; no coordinate of a memory leaves the device.
 * - Rendering: TextureView mode, so the Core GLASS backdrop can sample the map like the illustration.
 */
class MapLibreMapCanvas(
    private val style: MapStyle.Remote,
    private val photo: (memoryId: String) -> File?,
) : MemoryMapCanvas {
    override val showsGeography = true
    override val attribution: String = style.attribution

    @Composable
    override fun Draw(state: MemoryMapCanvasState, events: MemoryMapCanvasEvents, modifier: Modifier) {
        val context = LocalContext.current
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val currentEvents by rememberUpdatedState(events)
        val currentState by rememberUpdatedState(state)
        var map by remember { mutableStateOf<MapLibreMap?>(null) }
        var loadedStyle by remember { mutableStateOf<Style?>(null) }
        val mapView = remember {
            MapLibreRuntime.ensure(context)
            MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(true).logoEnabled(false)
                .attributionEnabled(false).compassEnabled(false)).apply {
                // One accessible summary node (its description is set below). Logo, attribution and compass views are
                // off, so the map adds no other stop; pins are reached through Timeline and Search (UI09 E6).
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                onCreate(null)
            }
        }
        val pinRepaints = remember { intArrayOf(PIN_REPAINT_LIMIT) }
        val bridge = remember { MapBackdropInvalidations() }
        // Zoom the clusters were made for, in quarter steps so small camera moves do not rebuild the markers.
        var clusterZoom by remember { mutableDoubleStateOf(Double.NaN) }
        val clusters = remember { arrayOf(emptyList<PinCluster>()) }
        val placedRoute = remember { arrayOf<RouteGeometry?>(null) }
        val friendById = remember(state.friendMemories) { state.friendMemories.associateBy { it.asClusterPin().memoryId } }
        val currentFriendById by rememberUpdatedState(friendById)
        val photoPins = remember(state.pins, friendById) { state.pins + friendById.values.map { it.asClusterPin() } }
        val motion = com.mori.memorymap.designsystem.animatorScale() != 0f
        val animatedPhotos = remember { hashSetOf<String>() }
        // Owner 2026-12-03 (map motion): the first time the pins show, they drop in from above with a bounce, once.
        val dropPending = remember { booleanArrayOf(true) }
        val photos = remember { LruCache<String, Bitmap>(64) }
        val uploaded = remember(loadedStyle) { mutableMapOf<String, PinAppearance>() }
        val pinImage = remember { BitmapFactory.decodeResource(context.resources, R.drawable.map_marker_pin) }
        val reload: (MapLibreMap) -> Unit = { m ->
            loadStyle(m, currentEvents, context::isOnline) { loaded -> loadedStyle = loaded }
        }

        DisposableEffect(lifecycle, mapView) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> mapView.onStart()
                    Lifecycle.Event.ON_RESUME -> mapView.onResume()
                    Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                    Lifecycle.Event.ON_STOP -> mapView.onStop()
                    else -> Unit
                }
            }
            val memory = object : ComponentCallbacks2 {
                override fun onConfigurationChanged(newConfig: Configuration) = Unit
                @Deprecated("Deprecated in Java")
                override fun onLowMemory() = mapView.onLowMemory()
                override fun onTrimMemory(level: Int) {
                    if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) mapView.onLowMemory()
                }
            }
            lifecycle.addObserver(observer)
            context.registerComponentCallbacks(memory)
            onDispose {
                lifecycle.removeObserver(observer)
                context.unregisterComponentCallbacks(memory)
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
                mapView.onDestroy()
            }
        }

        // Network loss while the map is shown → "offline" (cached tiles stay visible); back online → reload once.
        DisposableEffect(context) {
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            val callback = object : ConnectivityManager.NetworkCallback() {
                // While the system is still switching (Wi-Fi lost → mobile lost), activeNetwork can still name the
                // network being lost: look again a moment later (UI09 runtime finding).
                override fun onLost(network: Network) {
                    mapView.postDelayed({
                        if (!context.isOnline()) currentEvents.onStatus(MapStatus.Failed(MapFailure.Offline))
                    }, OFFLINE_RECHECK_MILLIS)
                }

                override fun onAvailable(network: Network) {
                    mapView.post {
                        val m = map ?: return@post
                        if (loadedStyle == null) reload(m) else currentEvents.onStatus(MapStatus.Ready)
                    }
                }
            }
            connectivity?.registerDefaultNetworkCallback(callback)
            onDispose { connectivity?.unregisterNetworkCallback(callback) }
        }

        DisposableEffect(mapView) {
            // Request a bounded follow-up frame if MapLibre becomes idle before all in-view pins are rendered.
            // Idle with fewer pins drawn than pins
            // in view → one more frame, at most PIN_REPAINT_LIMIT times per pin update (a pin hidden for another
            // reason cannot loop).
            mapView.addOnDidBecomeIdleListener {
                if (pinRepaints[0] >= PIN_REPAINT_LIMIT) return@addOnDidBecomeIdleListener
                val m = map ?: return@addOnDidBecomeIdleListener
                if (loadedStyle?.getLayer(PIN_LAYER) == null) return@addOnDidBecomeIdleListener
                val region = m.projection.visibleRegion.latLngBounds
                val inView = clusters[0].count { region.contains(LatLng(it.lead.latitude, it.lead.longitude)) }
                val drawn = if (inView == 0) 0 else m.queryRenderedFeatures(
                    RectF(0f, 0f, mapView.width.toFloat(), mapView.height.toFloat()), PIN_LAYER).size
                if (pinsNeedRepaint(inView, drawn, pinRepaints[0])) {
                    pinRepaints[0]++
                    m.triggerRepaint()
                } else {
                    // Once the current source has rendered, ordinary panning doesn't require inspecting its pins.
                    pinRepaints[0] = PIN_REPAINT_LIMIT
                }
            }
            mapView.addOnDidFailLoadingMapListener { message ->
                loadedStyle = null
                currentEvents.onStatus(MapStatus.Failed(mapFailureFromMessage(message, context.isOnline())))
            }
            mapView.getMapAsync { m ->
                m.uiSettings.isRotateGesturesEnabled = false
                // UI17 B1: no deeper than one level past the last Vietmap tiles.
                m.setMaxZoomPreference(MAP_MAX_CAMERA_ZOOM)
                m.uiSettings.isTiltGesturesEnabled = false
                moveToStart(m, currentState, context)
                // Only a camera the user chose is kept: the automatic first view (Viet Nam, or around the pins) is
                // recomputed each time, so new pins are framed after a memory is saved.
                var userMoved = false
                m.addOnCameraMoveStartedListener { reason ->
                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) userMoved = true
                    bridge.moving = true
                    currentEvents.onMovingChanged(true)
                }
                m.addOnCameraIdleListener {
                    bridge.moving = false
                    currentEvents.onMovingChanged(false)
                    bridge.invalidate()
                    clusterZoom = floor(m.cameraPosition.zoom * 4) / 4
                    if (!userMoved) return@addOnCameraIdleListener
                    currentEvents.onCameraMoved(screenCamera(m, mapView))
                }
                m.addOnMapClickListener { point ->
                    val screen: PointF = m.projection.toScreenLocation(point)
                    // A live friend above the memories takes the tap first.
                    m.queryRenderedFeatures(screen, LIVE_LAYER).firstOrNull()?.getStringProperty(LIVE_UID)?.let { uid ->
                        currentEvents.onFriendSelected(uid)
                        return@addOnMapClickListener true
                    }
                    val key = m.queryRenderedFeatures(screen, PIN_LAYER).firstOrNull()?.getStringProperty(PIN_ID)
                    val hit = clusters[0].firstOrNull { it.key == key } ?: return@addOnMapClickListener false
                    // The view the user opened a memory or a cluster from is kept, also when it was the automatic
                    // first view: Back from Detail (a new map) returns to exactly this camera (UI13 C, phone finding).
                    currentEvents.onCameraMoved(screenCamera(m, mapView))
                    val peers = hit.pins.mapNotNull { currentFriendById[it.memoryId]?.shareId }
                    val mine = hit.pins.mapNotNull { pin -> pin.memoryId.takeUnless { it.startsWith(FRIEND_CLUSTER_PREFIX) } }
                    if (peers.isNotEmpty()) {
                        currentEvents.onMapPhotosSelected(mine, peers)
                    } else if (mine.size == 1) {
                        currentEvents.onMarkerSelected(mine.single())
                    } else if (mine.isNotEmpty()) {
                        currentEvents.onClusterSelected(mine)
                    }
                    true
                }
                clusterZoom = floor(m.cameraPosition.zoom * 4) / 4
                map = m
                reload(m)
            }
            onDispose {}
        }

        // Retry (bumped by the screen, rate-limited there): reload the style.
        // Requests already present when this map was created (rotation, process death) are not replayed.
        val firstReload = remember { state.reloadRequest }
        val firstLocate = remember { state.locateRequest }
        LaunchedEffect(state.reloadRequest) {
            if (state.reloadRequest != firstReload) map?.let(reload)
        }

        // Pins (and their photo markers, decoded off the main thread) follow the store and the zoom.
        val ownerProfile = remember(context) { com.mori.memorymap.feature.profile.ProfileExtrasStore.of(context) }
        val ownerVersion by ownerProfile.avatarVersion.collectAsState()
        // The lines between memories and where each photo sits on them, shared by the thread and the photos so they
        // move together (owner request 2026-12-04).
        val route by androidx.compose.runtime.produceState(RouteGeometry.Empty, state.pins, state.journey.tracks) {
            value = withContext(Dispatchers.IO) { routeGeometry(state.pins, state.journey.tracks) }
        }
        LaunchedEffect(loadedStyle, photoPins, friendById, clusterZoom, ownerVersion, state.receivedEmoji,
            state.sentEmoji, state.unreadFriends, motion, route) {
            val styleNow = loadedStyle ?: return@LaunchedEffect
            if (clusterZoom.isNaN()) return@LaunchedEffect
            val density = context.resources.displayMetrics.density * OWN_PIN_SCALE
            val me = context.getString(R.string.map_pin_me)
            val grouped = withContext(Dispatchers.Default) { clusterPins(photoPins, clusterZoom) }
            val newlyShared = state.unreadFriends - animatedPhotos
            val appearances = grouped.associate { group ->
                val friend = friendById[group.lead.memoryId]
                val emoji = if (friend == null) state.receivedEmoji[group.lead.memoryId] else state.sentEmoji[friend.shareId]
                val unread = group.pins.any { pin -> friendById[pin.memoryId]?.shareId?.let(state.unreadFriends::contains) == true }
                group.key to PinAppearance(group.lead.video, ownerVersion, me, density, emoji, friend, unread)
            }
            val changed = grouped.filter { uploaded[it.key] != appearances[it.key] }
            if (changed.isEmpty() && clusters[0] == grouped && placedRoute[0] === route && styleNow.getSource(PIN_SOURCE) != null) return@LaunchedEffect
            val images = withContext(Dispatchers.IO) {
                val avatar = if (changed.isNotEmpty() && ownerProfile.avatarFile.isFile)
                    decodeSampled(ownerProfile.avatarFile, (32 * density).roundToInt()) else null
                changed.associate { cluster ->
                    ensureActive()
                    val id = cluster.lead.memoryId
                    val photoKey = "$id:$density"
                    val look = appearances.getValue(cluster.key)
                    val image = look.friend?.let { friend ->
                        friendMemoryMarkerBitmap(friend, context.resources.displayMetrics, cluster.pins.size, look.unread, look.emoji)
                    } ?: run {
                        val bitmap = photos.get(photoKey) ?: photo(id)?.let { decodeSampled(it, (PHOTO_DP * density).roundToInt()) }
                            ?.also { photos.put(photoKey, it) }
                        val card = if (cluster.isSingle) memoryMarkerBitmap(context, bitmap, pinImage, cluster.lead.video)
                            else clusterMarkerBitmap(context, bitmap, clusterCountLabel(cluster.pins.size), cluster.lead.video)
                        val ink = Canvas(card)
                        authorStamp(ink, 3 * density, 65 * density, density, me, avatar, 0xFF314BA8.toInt())
                        look.emoji?.let { reactionStamp(ink, 13 * density, 14 * density, density, it) }
                        if (look.unread) drawUnreadMemoryDot(ink, 61 * density, 33 * density, density)
                        card
                    }
                    (PIN_IMAGE_PREFIX + cluster.key) to image
                }
            }
            if (loadedStyle !== styleNow || !styleNow.isFullyLoaded) return@LaunchedEffect
            if (images.isNotEmpty()) styleNow.addImages(HashMap(images))
            changed.forEach { uploaded[it.key] = appearances.getValue(it.key) }
            if (clusters[0] == grouped && placedRoute[0] === route && newlyShared.isEmpty() && styleNow.getSource(PIN_SOURCE) != null) {
                map?.triggerRepaint()
                return@LaunchedEffect
            }
            val features = grouped.mapIndexed { index, cluster ->
                Feature.fromGeometry(Point.fromLngLat(cluster.lead.longitude, cluster.lead.latitude)).apply {
                    addStringProperty(PIN_ID, cluster.key)
                    addStringProperty(PIN_ICON, PIN_IMAGE_PREFIX + cluster.key)
                    addNumberProperty(PIN_PRIORITY, grouped.size - index)
                    addBooleanProperty(PIN_ARRIVING, cluster.pins.any { pin ->
                        friendById[pin.memoryId]?.shareId?.let(newlyShared::contains) == true
                    })
                    // On the thread: where (the newest of its memories on a line) and the thread's colour there.
                    val phase = cluster.pins.mapNotNull { route.phases[it.memoryId] }.maxOrNull()
                    addNumberProperty(MAP_PIN_PHASE, phase ?: -1f)
                    addStringProperty(MAP_PIN_TINT, hexRgb(threadColorAt(phase ?: 0f)))
                }
            }
            clusters[0] = grouped
            placedRoute[0] = route
            val collection = FeatureCollection.fromFeatures(features)
            val source = styleNow.getSourceAs<GeoJsonSource>(PIN_SOURCE)
            if (source == null) {
                styleNow.addSource(GeoJsonSource(PIN_SOURCE, collection))
                val layer = SymbolLayer(PIN_LAYER, PIN_SOURCE).withProperties(
                    PropertyFactory.iconImage(Expression.get(PIN_ICON)),
                    PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.symbolSortKey(Expression.get(PIN_PRIORITY)),
                )
                if (styleNow.getLayer(LIVE_LAYER) != null) styleNow.addLayerBelow(layer, LIVE_LAYER) else styleNow.addLayer(layer)
                styleNow.addPinThreadLayers(PIN_SOURCE, PIN_LAYER)
            } else {
                source.setGeoJson(collection)
            }
            (uploaded.keys - appearances.keys).forEach { key ->
                uploaded.remove(key)
                styleNow.removeImage(PIN_IMAGE_PREFIX + key)
            }
            pinRepaints[0] = 0
            animatedPhotos.retainAll(state.unreadFriends)
            animatedPhotos.addAll(newlyShared)
            map?.triggerRepaint()
            val layer = styleNow.getLayerAs<SymbolLayer>(PIN_LAYER)
            layer?.setProperties(PropertyFactory.iconSize(1f))
            if (motion && dropPending[0] && features.isNotEmpty() && layer != null) {
                dropPending[0] = false
                val lift = 28f * context.resources.displayMetrics.density
                try {
                    Animatable(0f).animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .52f, stiffness = 240f)) {
                        layer.setProperties(PropertyFactory.iconSize(.4f + .6f * value),
                            PropertyFactory.iconTranslate(arrayOf(0f, -lift * (1f - value))))
                    }
                } finally {
                    if (loadedStyle === styleNow) layer.setProperties(PropertyFactory.iconSize(1f), PropertyFactory.iconTranslate(arrayOf(0f, 0f)))
                }
            } else dropPending[0] = dropPending[0] && features.isEmpty()
            if (motion && newlyShared.isNotEmpty() && layer != null) {
                val animating = Expression.eq(Expression.get(PIN_ARRIVING), Expression.literal(true))
                try {
                    Animatable(.87f).animateTo(1f, tween(330)) {
                        layer.setProperties(PropertyFactory.iconSize(
                            Expression.switchCase(animating, Expression.literal(value), Expression.literal(1f)),
                        ))
                    }
                } finally {
                    if (loadedStyle === styleNow) layer.setProperties(PropertyFactory.iconSize(1f))
                }
            }
        }

        // Lines between the photos, drawn in and travelled by a light (owner request 2026-11-11).
        // The roads really taken (owner request 2026-12-03), under the lines between memories.
        com.mori.memorymap.feature.journey.JourneyLayers(map, loadedStyle, state.journey)
        MemoryRouteLayers(map, loadedStyle, route)
        // Live friends glide above the shared photo layer (Mori+).
        LiveFriendLayers(map, loadedStyle, state.friends)

        // UI20 4a: the tiles follow the palette (snapshot read: a switch re-runs this on the loaded style), and the
        // chosen art style (Mori+, owner request 2026-11-12) repaints them: a new style blends in over ~0.7 s, then the
        // map rests (no frame while idle). A new style load takes the current paint at once.
        val dark = MoriPalette.dark
        val target = remember(state.art, dark) { state.art.paint(dark) }
        val shown = remember { arrayOf<MapArtPaint?>(null) }
        val shownArt = remember { arrayOf<MapArt?>(null) }
        val moving = com.mori.memorymap.designsystem.animatorScale() != 0f
        LaunchedEffect(loadedStyle, target) {
            val styleNow = loadedStyle ?: return@LaunchedEffect
            val from = shown[0]
            // Tuning one's own style: each slider step shows at once (a blend per step made the drag stutter).
            val tuning = state.art == MapArt.Custom && shownArt[0] == MapArt.Custom
            shownArt[0] = state.art
            if (from == null || from == target || !moving || tuning) {
                applyMapPalette(styleNow, target)
                shown[0] = target
                return@LaunchedEffect
            }
            val start = withFrameMillis { it }
            while (true) {
                val t = ((withFrameMillis { it } - start) / MAP_ART_BLEND_MILLIS).coerceIn(0f, 1f)
                val eased = 1f - (1f - t) * (1f - t) * (1f - t)
                val now = lerpArtPaint(from, target, eased)
                applyMapPalette(styleNow, now)
                shown[0] = now
                if (t >= 1f) break
            }
        }

        // A custom style's colours as its sliders move or a preset is picked: applied straight to the tiles from the flow,
        // with no recomposition of this map (QA 2026-11-17: the drag stuttered at 6–7.5 % janky frames).
        LaunchedEffect(loadedStyle, state.art) {
            val styleNow = loadedStyle ?: return@LaunchedEffect
            if (state.art != MapArt.Custom) return@LaunchedEffect
            CustomArt.paint.collect { p ->
                if (shown[0] != p) { applyMapPalette(styleNow, p); shown[0] = p }
            }
        }

        // The user's position only with the grant; nothing is requested from here.
        LaunchedEffect(loadedStyle, state.myLocationAllowed) {
            val m = map ?: return@LaunchedEffect
            val styleNow = loadedStyle ?: return@LaunchedEffect
            showMyLocation(m, styleNow, context, state.myLocationAllowed)
        }

        // The flight through memories (owner request 2026-11-12): each request flies the camera to its stop, tilted and
        // turned, over the given time; the map's own animation, nothing redrawn by Compose.
        LaunchedEffect(state.fly?.serial) {
            val shot = state.fly ?: return@LaunchedEffect
            val m = map ?: return@LaunchedEffect
            val arrive = CameraPosition.Builder()
                .target(LatLng(shot.latitude, shot.longitude)).zoom(shot.zoom).tilt(shot.tilt).bearing(shot.bearing).build()
            // A drone's flight: the map's own fly-to arcs up and over long distances; on arrival it keeps circling
            // slowly at an even pace (no easing) while the stop's photo shows.
            m.animateCamera(CameraUpdateFactory.newCameraPosition(arrive), shot.millis, object : MapLibreMap.CancelableCallback {
                override fun onCancel() = Unit
                override fun onFinish() {
                    if (shot.orbit == 0.0 || shot.orbitMillis <= 0) return
                    m.easeCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(arrive).bearing(shot.bearing + shot.orbit).build()),
                        shot.orbitMillis, false)
                }
            })
        }

        LaunchedEffect(state.locateRequest) {
            if (state.locateRequest == firstLocate) return@LaunchedEffect
            val m = map
            when {
                !state.myLocationAllowed -> currentEvents.onLocationPermissionNeeded()
                m == null || !m.locationComponent.isLocationComponentActivated -> currentEvents.onLocateFailed()
                else -> {
                    val here = m.locationComponent.lastKnownLocation
                    if (here == null) currentEvents.onLocateFailed()
                    else m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(here.latitude, here.longitude), 15.0))
                }
            }
        }

        // Forward native invalidations into the Compose draw phase that records the map for the backdrop.
        // This event-driven bridge avoids depending on an unrelated Compose update for a fresh TextureView buffer.
        // UI10 repeats validate loaded output; they do not establish the cause of UI09's historical blank capture.
        val host = remember { MapInvalidationHost(context, mapView) { if (!bridge.moving) bridge.invalidate() } }
        // One accessible summary on the map view itself (it replaces MapLibre's English gesture hint).
        val description = pluralStringResource(R.plurals.map_description, state.pins.size, state.pins.size)
        AndroidView({ host }, modifier.drawWithContent {
            bridge.count.intValue
            drawContent()
        }, update = { mapView.contentDescription = description })
    }

    private fun applyMapPalette(style: Style, paint: MapArtPaint) {
        style.getLayer(MAP_RASTER_LAYER)?.setProperties(
            PropertyFactory.rasterBrightnessMin(paint.brightnessMin),
            PropertyFactory.rasterBrightnessMax(paint.brightnessMax),
            PropertyFactory.rasterHueRotate(paint.hueRotate),
            PropertyFactory.rasterSaturation(paint.saturation),
            PropertyFactory.rasterContrast(paint.contrast),
            PropertyFactory.rasterOpacity(paint.opacity))
        style.getLayer(MAP_BACKGROUND_LAYER)?.setProperties(PropertyFactory.backgroundColor(paint.backgroundHex()))
    }

    private fun loadStyle(map: MapLibreMap, events: MemoryMapCanvasEvents, online: () -> Boolean,
        onLoaded: (Style) -> Unit) {
        events.onStatus(MapStatus.Loading)
        map.setStyle(Style.Builder().fromJson(style.styleJson)) { loaded ->
            onLoaded(loaded)
            // Loaded from MapLibre's cache without a network: say so (tiles outside the cache stay empty).
            events.onStatus(if (online()) MapStatus.Ready else MapStatus.Failed(MapFailure.Offline))
            // Cold start in texture mode: the first frames can land before the TextureView surface exists and stay
            // black until the next camera change (UI09 runtime finding); ask for one more frame.
            map.triggerRepaint()
        }
    }

    /**
     * The camera as the screen shows it: the coordinate at the centre of the view, not [CameraPosition.target]. After
     * a fit with uneven padding the target is the centre of the padded area, so restoring it (no padding) would move
     * the view by half the padding difference (70 dp; UI13 phone finding).
     */
    private fun screenCamera(map: MapLibreMap, view: View): MapCamera {
        val centre = map.projection.fromScreenLocation(PointF(view.width / 2f, view.height / 2f))
        return MapCamera(centre.latitude, centre.longitude, map.cameraPosition.zoom.toFloat())
    }

    /** First camera; a box (around the pins, or Viet Nam) is fitted clear of the overlays like a cluster tap (UI13 B2). */
    private fun moveToStart(map: MapLibreMap, state: MemoryMapCanvasState, context: Context) {
        when (val target = cameraTargetOf(state.pins, state.camera)) {
            is CameraTarget.Fixed -> map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(target.camera.latitude, target.camera.longitude)).zoom(target.camera.zoom.toDouble()).build()
            is CameraTarget.Fit -> map.moveCamera(fitClearOfOverlays(target, context))
        }
    }

    /**
     * A box fitted inside the part of the map the overlays leave free (header, filters and actions above, year summary
     * and navigation below), so no marker is drawn under them.
     */
    private fun fitClearOfOverlays(target: CameraTarget.Fit, context: Context): CameraUpdate {
        val d = context.resources.displayMetrics.density
        return CameraUpdateFactory.newLatLngBounds(
            LatLngBounds.from(target.north, target.east, target.south, target.west),
            (CLUSTER_FIT_SIDE_DP * d).roundToInt(), (CLUSTER_FIT_TOP_DP * d).roundToInt(),
            (CLUSTER_FIT_SIDE_DP * d).roundToInt(), (CLUSTER_FIT_BOTTOM_DP * d).roundToInt())
    }

    @SuppressLint("MissingPermission") // only called with the foreground location grant (state.myLocationAllowed)
    private fun showMyLocation(map: MapLibreMap, style: Style, context: Context, allowed: Boolean) {
        val component = map.locationComponent
        try {
            if (allowed) {
                if (!component.isLocationComponentActivated) {
                    // Marker/Current Location 10:241: Your position #CF4E39 on Location accuracy #FFE1D2.
                    // Smoothness (2026-11-17, Samsung: the idle map drew ~56 frames a second): the map is a TextureView, so
                    // every animation of the position redraws the screen. No accuracy or compass animation, and a new
                    // position only after moving 3 m (at most every 2 s): standing still, the map stays still.
                    val options = LocationComponentOptions.builder(context)
                        .foregroundTintColor(0xFFCF4E39.toInt()).backgroundTintColor(0xFFFFE1D2.toInt())
                        .accuracyColor(0xFFFFE1D2.toInt()).accuracyAlpha(0.6f)
                        .accuracyAnimationEnabled(false).compassAnimationEnabled(false).pulseEnabled(false).build()
                    val request = org.maplibre.android.location.engine.LocationEngineRequest.Builder(2_000L)
                        .setFastestInterval(2_000L).setDisplacement(3f)
                        .setPriority(org.maplibre.android.location.engine.LocationEngineRequest.PRIORITY_BALANCED_POWER_ACCURACY).build()
                    component.activateLocationComponent(LocationComponentActivationOptions.builder(context, style)
                        .locationComponentOptions(options).useDefaultLocationEngine(true).locationEngineRequest(request).build())
                    component.setMaxAnimationFps(20)
                }
                component.isLocationComponentEnabled = true
                component.cameraMode = CameraMode.NONE
                component.renderMode = RenderMode.NORMAL
            } else if (component.isLocationComponentActivated) {
                component.isLocationComponentEnabled = false
            }
        } catch (_: SecurityException) {
            // The grant was withdrawn meanwhile: the map stays usable without the position.
        }
    }

    private companion object {
        const val PIN_SOURCE = "mori-memory-pins"
        const val PIN_LAYER = MAP_PIN_LAYER
        const val PIN_ID = "id"
        const val PIN_ICON = "icon"
        const val PIN_PRIORITY = "priority"
        const val PIN_ARRIVING = "arriving"
        const val PIN_IMAGE_PREFIX = "mori-pin-"
        const val PHOTO_DP = 64f
        // First-camera fit: marker 88 dp tall above its point; top clears the controls (to 251 dp) plus a marker.
        const val CLUSTER_FIT_TOP_DP = 340f
        const val CLUSTER_FIT_BOTTOM_DP = 200f
        const val CLUSTER_FIT_SIDE_DP = 56f
        const val OFFLINE_RECHECK_MILLIS = 1_500L
    }
}

private const val OWN_PIN_SCALE = 1.00f
private data class PinAppearance(val video: Boolean, val avatarVersion: Long, val author: String, val density: Float,
    val emoji: String?, val friend: FriendMemoryPin?, val unread: Boolean)

/** Native invalidations still reach Android. The extra Compose signal is needed only when the glass samples the map. */
private class MapBackdropInvalidations {
    val count = mutableIntStateOf(0)
    var moving = false

    fun invalidate() { count.intValue++ }
}

/**
 * Frame around the MapView that reports every invalidation coming from inside it (the TextureView's "new frame
 * available"), so the Compose side can redraw the node that records the map. Adds no accessibility stop of its own.
 */
private class MapInvalidationHost(context: Context, map: MapView, private val onInvalidated: () -> Unit) :
    FrameLayout(context) {
    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(map, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun onDescendantInvalidated(child: View, target: View) {
        super.onDescendantInvalidated(child, target)
        onInvalidated()
    }
}

/** MapLibre process setup: once, with request logging (URLs carry the key) off. */
private object MapLibreRuntime {
    @Volatile
    private var ready = false

    fun ensure(context: Context) {
        if (ready) return
        synchronized(this) {
            if (ready) return
            MapLibre.getInstance(context.applicationContext)
            HttpRequestUtil.setLogEnabled(false)
            HttpRequestUtil.setPrintRequestUrlOnFailure(false)
            Logger.setVerbosity(Logger.ERROR)
            ready = true
        }
    }
}

private fun Context.isOnline(): Boolean {
    val connectivity = getSystemService(ConnectivityManager::class.java) ?: return true
    val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/**
 * Marker/Photo 10:229 at the display density: 72 × 88 dp; photo 64 dp at (4, 4), radius 16, 4 dp white inside stroke;
 * drop shadow #382E52 6.5 % (x 1.5, y 4, blur 12); Icon/pin 16 dp at (28, 68) from the Figma export. No photo (file
 * missing): the frame keeps its white stroke over a soft fill rather than inventing an image.
 */
internal fun memoryMarkerBitmap(context: Context, photo: Bitmap?, pin: Bitmap, video: Boolean = false): Bitmap {
    val metrics = context.resources.displayMetrics
    val d = metrics.density * OWN_PIN_SCALE
    val out = Bitmap.createBitmap(metrics, (72 * d).roundToInt(), (88 * d).roundToInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    drawPhotoFrame(canvas, RectF(4 * d, 4 * d, 68 * d, 68 * d), photo, d)
    if (video) drawPlayBadge(canvas, 36 * d, 36 * d, d)
    canvas.drawBitmap(pin, null, RectF(28 * d, 68 * d, 44 * d, 84 * d), Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

/**
 * Marker/Cluster 10:237 at the display density: 72 × 88 dp; the lead memory's photo frame (as Marker/Photo) centred at
 * (4, 12); Cluster count at (40, 0): 32 × 28 dp, radius 12, Violet #CF4E39, Caption (Inter Medium 12/16) white, drop
 * shadow #683F30 10 % (y 5, blur 18). A longer count widens the badge leftwards so it stays inside the marker. The
 * marker is a map image: its size follows the density only (map text does not follow the font size setting).
 */
internal fun clusterMarkerBitmap(context: Context, photo: Bitmap?, count: String, video: Boolean = false): Bitmap {
    val metrics = context.resources.displayMetrics
    val d = metrics.density * OWN_PIN_SCALE
    val out = Bitmap.createBitmap(metrics, (72 * d).roundToInt(), (88 * d).roundToInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    drawPhotoFrame(canvas, RectF(4 * d, 12 * d, 68 * d, 76 * d), photo, d)
    if (video) drawPlayBadge(canvas, 36 * d, 44 * d, d)
    drawMemoryClusterCount(canvas, 72 * d, 0f, count, d)
    return out
}

internal fun drawMemoryClusterCount(canvas: Canvas, right: Float, top: Float, count: String, d: Float) {
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 12 * d
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val width = maxOf(32 * d, text.measureText(count) + 16 * d)
    val badge = RectF(right - width, top, right, top + 28 * d)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFCF4E39.toInt()
        setShadowLayer(9 * d, 0f, 5 * d, 0x1A683F30)
    }
    canvas.drawRoundRect(badge, 12 * d, 12 * d, fill)
    val font = text.fontMetrics
    canvas.drawText(count, badge.centerX(), badge.centerY() - (font.ascent + font.descent) / 2, text)
}

internal fun drawUnreadMemoryDot(canvas: Canvas, x: Float, y: Float, d: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    canvas.drawCircle(x, y, 7 * d, paint)
    paint.color = 0xFFE75166.toInt()
    canvas.drawCircle(x, y, 4.8f * d, paint)
}

/**
 * The play badge on a video memory's marker (owner request 2026-11-12: videos show on the map): a frosted white disc
 * with a soft shadow and the warm play triangle, centred on the photo.
 */
private fun drawPlayBadge(canvas: Canvas, cx: Float, cy: Float, d: Float) {
    val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xEBFFFFFF.toInt()
        setShadowLayer(5 * d, 0f, 2 * d, 0x33000000)
    }
    canvas.drawCircle(cx, cy, 13 * d, disc)
    val triangle = android.graphics.Path().apply {
        moveTo(cx - 4 * d, cy - 6.5f * d)
        lineTo(cx + 7 * d, cy)
        lineTo(cx - 4 * d, cy + 6.5f * d)
        close()
    }
    canvas.drawPath(triangle, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCF4E39.toInt() })
}

/** Photo/… inside a marker: radius 16, 4 dp white inside stroke, drop shadow #382E52 6.5 % (x 1.5, y 4, blur 12). */
private fun drawPhotoFrame(canvas: Canvas, frame: RectF, photo: Bitmap?, d: Float) {
    val radius = 16 * d
    val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        setShadowLayer(6 * d, 1.5f * d, 4 * d, 0x11382E52)
    }
    canvas.drawRoundRect(frame, radius, radius, shadow)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    if (photo != null) {
        val shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = maxOf(frame.width() / photo.width, frame.height() / photo.height) // centre crop (Figma FILL)
        shader.setLocalMatrix(Matrix().apply {
            postScale(scale, scale)
            postTranslate(frame.centerX() - photo.width * scale / 2, frame.centerY() - photo.height * scale / 2)
        })
        fill.shader = shader
    } else {
        fill.color = 0xFFF3EDE8.toInt()
    }
    canvas.drawRoundRect(frame, radius, radius, fill)
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4 * d
        color = 0xFFFFFFFF.toInt()
    }
    val inside = RectF(frame).apply { inset(2 * d, 2 * d) }
    // The stroke's centre line, 2 dp inside: concentric with the frame (UI17 B4).
    val strokeRadius = com.mori.memorymap.designsystem.concentricRadius(radius, 2 * d)
    canvas.drawRoundRect(inside, strokeRadius, strokeRadius, stroke)
}

/** The photo markers layer; the memory route draws below it. */
internal const val MAP_PIN_LAYER = "mori-memory-pins"

/** How long a new art style takes to blend in on the map. */
private const val MAP_ART_BLEND_MILLIS = 900f
