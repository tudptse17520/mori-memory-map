package com.mori.memorymap.feature.map

import kotlinx.coroutines.delay
import android.graphics.Color as AndroidColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.tabShown
import kotlin.math.cos
import kotlin.math.hypot
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.TransitionOptions
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** A point of a drawn route, in degrees. */
@Immutable
data class RoutePoint(val longitude: Double, val latitude: Double)

/** Memories further apart in time than this start a new journey: one trip, one line (Figma 25 — Memory Route). */
const val JOURNEY_GAP_MILLIS = 24L * 60 * 60 * 1000

/** Two memories closer than this are one stop: no line is drawn between photos taken at the same place. */
private const val SAME_STOP_METRES = 30.0
private const val METRES_PER_DEGREE = 111_320.0
private const val CURVE_SAMPLES = 14
private const val CURVE_BEND = 0.18

/**
 * Journeys from the pins the map shows: oldest first, a new one after a gap of more than [gapMillis], and repeated
 * stops at one place counted once. A journey with a single stop has nothing to connect and is left out. Pure.
 */
fun memoryJourneys(pins: List<MemoryPin>, gapMillis: Long = JOURNEY_GAP_MILLIS): List<List<MemoryPin>> {
    val journeys = mutableListOf<MutableList<MemoryPin>>()
    for (pin in pins.sortedBy { it.createdAtMillis }) {
        val current = journeys.lastOrNull()
        val last = current?.last()
        when {
            last == null || pin.createdAtMillis - last.createdAtMillis > gapMillis -> journeys += mutableListOf(pin)
            metresBetween(last, pin) < SAME_STOP_METRES -> current[current.lastIndex] = pin
            else -> current += pin
        }
    }
    return journeys.filter { it.size >= 2 }
}

private fun metresBetween(a: MemoryPin, b: MemoryPin): Double {
    val x = (b.longitude - a.longitude) * cos(Math.toRadians((a.latitude + b.latitude) / 2))
    return hypot(x, b.latitude - a.latitude) * METRES_PER_DEGREE
}

/**
 * The drawn line of one journey: a soft arc between each pair of stops, bending to alternate sides like the Figma route
 * so a there-and-back trip does not draw over itself. Pure.
 */
fun journeyCurve(stops: List<MemoryPin>, samples: Int = CURVE_SAMPLES): List<RoutePoint> {
    if (stops.size < 2) return stops.map { RoutePoint(it.longitude, it.latitude) }
    val points = mutableListOf(RoutePoint(stops.first().longitude, stops.first().latitude))
    for (i in 0 until stops.lastIndex) points += curveSegment(stops[i], stops[i + 1], i, samples)
    return points
}

/**
 * The drawn line of one journey along the road really taken (owner request 2026-12-03): between two memories the
 * recorded road when [tracks] has it from one to the other ([com.mori.memorymap.feature.journey.coversJourney]), else
 * the soft arc of [journeyCurve]. Reads the recordings: call off the main thread.
 */
fun journeyPath(stops: List<MemoryPin>, tracks: com.mori.memorymap.feature.journey.JourneyTracks?, samples: Int = CURVE_SAMPLES): List<RoutePoint> {
    if (tracks == null || stops.size < 2) return journeyCurve(stops, samples)
    val points = mutableListOf(RoutePoint(stops.first().longitude, stops.first().latitude))
    for (i in 0 until stops.lastIndex) {
        val a = stops[i]
        val b = stops[i + 1]
        val piece = com.mori.memorymap.feature.journey.trackBetween(tracks.linesBetween(a.createdAtMillis, b.createdAtMillis),
            a.createdAtMillis, b.createdAtMillis)
        if (com.mori.memorymap.feature.journey.coversJourney(piece, a.latitude, a.longitude, b.latitude, b.longitude)) {
            piece.mapTo(points) { RoutePoint(it.longitude, it.latitude) }
            points += RoutePoint(b.longitude, b.latitude)
        } else points += curveSegment(a, b, i, samples)
    }
    return points
}

/** The arc from [a] to [b] (without [a]), bending to the side [index] gives. */
private fun curveSegment(a: MemoryPin, b: MemoryPin, index: Int, samples: Int): List<RoutePoint> {
    // Work in a plane where a degree of longitude is as long as a degree of latitude here, so the bend is round.
    val scale = cos(Math.toRadians((a.latitude + b.latitude) / 2)).coerceAtLeast(0.01)
    val dx = (b.longitude - a.longitude) * scale
    val dy = b.latitude - a.latitude
    val side = if (index % 2 == 0) 1 else -1
    val cx = (a.longitude * scale + b.longitude * scale) / 2 - dy * CURVE_BEND * side
    val cy = (a.latitude + b.latitude) / 2 + dx * CURVE_BEND * side
    return (1..samples).map { s ->
        val t = s.toDouble() / samples
        val u = 1 - t
        val x = u * u * a.longitude * scale + 2 * u * t * cx + t * t * b.longitude * scale
        val y = u * u * a.latitude + 2 * u * t * cy + t * t * b.latitude
        RoutePoint(x / scale, y)
    }
}

/**
 * The lines between memories and where each memory sits on its line: 0 at the journey's oldest stop, 1 at its newest,
 * measured as MapLibre's line-progress measures it (Web Mercator length), so the light running along the thread and
 * the photos it reaches move together (owner request 2026-12-04).
 */
@Immutable
class RouteGeometry(val paths: List<List<RoutePoint>>, val phases: Map<String, Float>) {
    companion object {
        val Empty = RouteGeometry(emptyList(), emptyMap())
    }
}

/** [RouteGeometry] for the pins the map shows. Reads the recordings: call off the main thread. */
fun routeGeometry(pins: List<MemoryPin>, tracks: com.mori.memorymap.feature.journey.JourneyTracks?): RouteGeometry {
    val paths = ArrayList<List<RoutePoint>>()
    val phases = HashMap<String, Float>()
    for (stops in memoryJourneys(pins)) {
        val path = journeyPath(stops, tracks)
        if (path.size < 2) continue
        paths += path
        stopPhases(stops, path).forEachIndexed { i, phase -> phases[stops[i].memoryId] = phase }
    }
    return RouteGeometry(paths, phases)
}

/** Where each of [stops] is along [path] (0…1 of its Web Mercator length); the stops are vertices of the path, in order. Pure. */
internal fun stopPhases(stops: List<MemoryPin>, path: List<RoutePoint>): List<Float> {
    val run = DoubleArray(path.size)
    for (i in 1 until path.size) run[i] = run[i - 1] + mercatorDistance(path[i - 1], path[i])
    val total = run.lastOrNull()?.takeIf { it > 0.0 } ?: return stops.map { 0f }
    var from = 0
    return stops.map { stop ->
        var best = from
        var bestDistance = Double.MAX_VALUE
        for (j in from until path.size) {
            val d = hypot(path[j].longitude - stop.longitude, path[j].latitude - stop.latitude)
            if (d < bestDistance) { bestDistance = d; best = j }
            if (d < 1e-9) break
        }
        from = best
        (run[best] / total).toFloat()
    }
}

private fun mercatorDistance(a: RoutePoint, b: RoutePoint): Double {
    fun y(latitude: Double) = kotlin.math.ln(kotlin.math.tan(Math.PI / 4 + Math.toRadians(latitude) / 2))
    return hypot(Math.toRadians(b.longitude - a.longitude), y(b.latitude) - y(a.latitude))
}

/** The thread's colour at [phase] (0…1): amber → rose → violet, as the line is drawn. Pure. */
fun threadColorAt(phase: Float): Int {
    val p = phase.coerceIn(0f, 1f)
    return if (p <= 0.5f) mixArgb(ThreadStart, ThreadMiddle, p / 0.5f) else mixArgb(ThreadMiddle, ThreadEnd, (p - 0.5f) / 0.5f)
}

private fun mixArgb(a: Int, b: Int, t: Float): Int {
    fun ch(shift: Int) = ((a ushr shift and 0xFF) + ((b ushr shift and 0xFF) - (a ushr shift and 0xFF)) * t).toInt().coerceIn(0, 255)
    return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

/** "#RRGGBB" of an ARGB colour, for a map feature property. */
internal fun hexRgb(argb: Int): String = String.format(java.util.Locale.ROOT, "#%06X", argb and 0xFFFFFF)

/** Where on [path] a traveller [fraction] (0…1) of the way along is. Pure. */
fun pointAlong(path: List<RoutePoint>, fraction: Float): RoutePoint = MeasuredJourney(path).at(fraction)

internal class MeasuredJourney(val points: List<RoutePoint>) {
    private val distances = DoubleArray(points.size)

    init {
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            distances[i] = distances[i - 1] + hypot(b.longitude - a.longitude, b.latitude - a.latitude)
        }
    }

    fun at(fraction: Float): RoutePoint {
        val total = distances.last()
        if (total == 0.0 || fraction <= 0f) return points.first()
        if (fraction >= 1f) return points.last()
        val target = total * fraction
        val index = distances.binarySearch(target)
        if (index >= 0) return points[index]
        val next = -index - 1
        val prev = next - 1
        val t = (target - distances[prev]) / (distances[next] - distances[prev])
        val a = points[prev]
        val b = points[next]
        return RoutePoint(a.longitude + (b.longitude - a.longitude) * t, a.latitude + (b.latitude - a.latitude) * t)
    }
}

/** Where the travelling light of journey [index] is at [seconds]: each journey has its own head start. Pure. */
fun cometFraction(seconds: Float, index: Int): Float = ((seconds / COMET_LAP_SECONDS + index * 0.37f) % 1f + 1f) % 1f

/** How visible the travelling light is at [fraction]: it fades in after the first stop and out before the last. Pure. */
fun cometAlpha(fraction: Float): Float = minOf(1f, fraction / 0.08f, (1f - fraction) / 0.08f).coerceIn(0f, 1f)

private const val COMET_LAP_SECONDS = 4.5f

private const val DRAW_IN_MILLIS = 1_400f
/** ~60 frames a second while something moves; nothing at all in between. */
private const val FRAME_MILLIS = 16L
/** At rest the thread breathes: one light runs along it, then nothing is drawn for this long. */
private const val BEAT_GAP_MILLIS = 7_000L
private const val SWEEP_MILLIS = 2_000f
/** While the map is dragged or zoomed it renders every frame anyway: the light runs lap after lap, a little faster. */
private const val SWEEP_MOVING_MILLIS = 1_400f
/** The light's head runs from just before the oldest memory to well past the newest, so the last photo's wave can finish. */
private const val HEAD_FROM = -0.05f
private const val HEAD_TO = 1.35f
private const val ROUTE_SOURCE = "mori-route"
private const val ROUTE_GLOW = "mori-route-glow"
private const val ROUTE_CASING = "mori-route-casing"
private const val ROUTE_LINE = "mori-route-line"
private const val ROUTE_SHINE = "mori-route-shine"

// Plain ARGB ints, so the pure route code also loads in unit tests. "Aurora thread" (owner 2026-12-04): amber → rose →
// violet, oldest stop to newest — apart from Hành trình's warm road.
private const val ThreadStart = 0xFFFFB86B.toInt()
private const val ThreadMiddle = 0xFFFF6FA3.toInt()
private const val ThreadEnd = 0xFF9B7BFF.toInt()

/**
 * The photos on the thread (owner request 2026-12-04: "ăn khớp từ hiệu ứng đến chuyển động"), drawn from the pin source
 * just under the photos: a bead where the thread meets each memory, a soft aura of the thread's colour there behind the
 * photo, and a ring that opens around the photo when the light reaches it. Features carry [MAP_PIN_PHASE] (-1: not on a
 * line) and [MAP_PIN_TINT].
 */
internal const val MAP_PIN_BEAD_LAYER = "mori-memory-pin-bead"
internal const val MAP_PIN_AURA_LAYER = "mori-memory-pin-aura"
internal const val MAP_PIN_RING_LAYER = "mori-memory-pin-ring"
internal const val MAP_PIN_PHASE = "phase"
internal const val MAP_PIN_TINT = "tint"
/** The photo's centre above its point (Marker/Photo: 88 dp tall, photo centre 36 dp from the top). */
internal const val PIN_CARD_LIFT = 50f
internal const val PIN_AURA_RADIUS = 50f
internal const val PIN_AURA_REST = 0.42f
internal const val PIN_RING_RADIUS = 34f

private val Instant = TransitionOptions(0, 0, false)

/**
 * No paint fades on a layer that is animated frame by frame here. Each paint change restarts MapLibre's default 300 ms
 * fade on every fading property of the layer, and while one runs the map draws at the full display rate (Fold6,
 * 2026-12-04: 120 frames a second through each light). Only these layers: a style-wide 0 also changed how labels are
 * placed and kept the map drawing about 30 times a second at rest (0.19.65–0.19.66).
 */
internal fun <T : Layer> T.instantPaint(): T = apply {
    when (this) {
        is LineLayer -> {
            lineOpacityTransition = Instant; lineColorTransition = Instant; lineTranslateTransition = Instant
            lineWidthTransition = Instant; lineGapWidthTransition = Instant; lineOffsetTransition = Instant
            lineBlurTransition = Instant; lineDasharrayTransition = Instant; linePatternTransition = Instant
        }
        is CircleLayer -> {
            circleRadiusTransition = Instant; circleColorTransition = Instant; circleBlurTransition = Instant
            circleOpacityTransition = Instant; circleTranslateTransition = Instant; circleStrokeWidthTransition = Instant
            circleStrokeColorTransition = Instant; circleStrokeOpacityTransition = Instant
        }
    }
}

/** Adds [layer] under the photos and their beads, auras and rings (the thread and the roads go there). */
internal fun Style.addBelowMemoryPins(layer: Layer) {
    val anchor = listOf(MAP_PIN_BEAD_LAYER, MAP_PIN_AURA_LAYER, MAP_PIN_RING_LAYER, MAP_PIN_LAYER).firstOrNull { getLayer(it) != null }
    if (anchor != null) addLayerBelow(layer, anchor) else addLayer(layer)
}

/** The bead, aura and ring layers for the pin [source], just under [pinLayer]; at rest. */
internal fun Style.addPinThreadLayers(source: String, pinLayer: String) {
    val onThread = Expression.gte(Expression.get(MAP_PIN_PHASE), Expression.literal(0f))
    val tint = Expression.toColor(Expression.get(MAP_PIN_TINT))
    val lift = arrayOf(0f, -PIN_CARD_LIFT)
    addLayerBelow(CircleLayer(MAP_PIN_BEAD_LAYER, source).instantPaint().withFilter(onThread).withProperties(
        PropertyFactory.circleRadius(4f), PropertyFactory.circleColor(AndroidColor.WHITE), PropertyFactory.circleStrokeColor(tint),
        PropertyFactory.circleStrokeWidth(2.5f), PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP)), pinLayer)
    addLayerBelow(CircleLayer(MAP_PIN_AURA_LAYER, source).instantPaint().withFilter(onThread).withProperties(
        PropertyFactory.circleRadius(PIN_AURA_RADIUS), PropertyFactory.circleColor(tint), PropertyFactory.circleBlur(0.45f),
        PropertyFactory.circleOpacity(PIN_AURA_REST), PropertyFactory.circleTranslate(lift),
        PropertyFactory.circleTranslateAnchor(Property.CIRCLE_TRANSLATE_ANCHOR_VIEWPORT)), pinLayer)
    addLayerBelow(CircleLayer(MAP_PIN_RING_LAYER, source).instantPaint().withFilter(onThread).withProperties(
        PropertyFactory.circleRadius(PIN_RING_RADIUS), PropertyFactory.circleColor(AndroidColor.TRANSPARENT),
        PropertyFactory.circleStrokeColor(tint), PropertyFactory.circleStrokeWidth(2f), PropertyFactory.circleStrokeOpacity(0f),
        PropertyFactory.circleTranslate(lift), PropertyFactory.circleTranslateAnchor(Property.CIRCLE_TRANSLATE_ANCHOR_VIEWPORT)), pinLayer)
}

/** The thread's colours along it, shown up to [revealed] (0…1) and clear after: the draw-in. */
private fun threadGradient(revealed: Float, white: Float = -1f): Expression {
    val p = revealed.coerceIn(0.001f, 1f)
    fun c(argb: Int) = if (white >= 0f) Expression.rgba(255, 255, 255, white) else Expression.color(argb)
    val stops = if (p >= 1f) arrayOf(Expression.stop(0f, c(ThreadStart)), Expression.stop(0.5f, c(ThreadMiddle)), Expression.stop(1f, c(ThreadEnd)))
    else arrayOf(Expression.stop(0f, c(ThreadStart)), Expression.stop(p * 0.5f, c(ThreadMiddle)), Expression.stop(p, c(ThreadEnd)),
        Expression.stop(minOf(p + 0.002f, 1f), Expression.rgba(255, 255, 255, 0f)))
    return Expression.interpolate(Expression.linear(), Expression.lineProgress(), *stops)
}

/** How bright the running light is at [x] along the thread when its head is at [head]: a soft tail, a short fall. Pure. */
internal fun shineAt(x: Float, head: Float): Float {
    val tail = 0.09f
    val fall = 0.025f
    return when {
        x <= head - tail || x >= head + fall -> 0f
        x <= head -> (x - (head - tail)) / tail
        else -> 1f - (x - head) / fall
    }
}

/** The running light as a gradient along the thread (clear where it is not). */
private fun shineGradient(head: Float): Expression {
    val marks = listOf(0f, head - 0.09f, head - 0.045f, head, head + 0.025f, 1f)
        .map { it.coerceIn(0f, 1f) }.distinct().sorted()
    val stops = marks.map { x -> Expression.stop(x, Expression.rgba(255, 255, 255, 0.95f * shineAt(x, head))) }
    return Expression.interpolate(Expression.linear(), Expression.lineProgress(), *stops.toTypedArray())
}

/**
 * How a photo answers the light, by how far the light's head is past it ([since], in thread lengths). Pure, and the same
 * numbers the map's expressions use: the aura flaring and settling, the ring opening and fading.
 */
internal object PinAnswer {
    val aura = floatArrayOf(-0.03f, PIN_AURA_REST, 0.01f, 0.9f, 0.24f, PIN_AURA_REST)
    val auraRadius = floatArrayOf(-0.03f, PIN_AURA_RADIUS, 0.02f, PIN_AURA_RADIUS + 10f, 0.24f, PIN_AURA_RADIUS)
    val ring = floatArrayOf(-0.001f, 0f, 0f, 0.85f, 0.32f, 0f)
    val ringRadius = floatArrayOf(0f, PIN_RING_RADIUS, 0.32f, PIN_RING_RADIUS + 30f)
    val ringWidth = floatArrayOf(0f, 3f, 0.32f, 0.6f)

    /** [table] (input, output pairs, inputs rising) at [since]: held flat outside. */
    fun at(table: FloatArray, since: Float): Float {
        if (since <= table[0]) return table[1]
        for (i in 2 until table.size step 2) if (since <= table[i]) {
            val t = (since - table[i - 2]) / (table[i] - table[i - 2])
            return table[i - 1] + (table[i + 1] - table[i - 1]) * t
        }
        return table[table.size - 1]
    }
}

private fun answer(table: FloatArray, head: Float): Expression {
    val since = Expression.subtract(Expression.literal(head), Expression.get(MAP_PIN_PHASE))
    val stops = (table.indices step 2).map { Expression.stop(table[it], table[it + 1]) }
    return Expression.interpolate(Expression.linear(), since, *stops.toTypedArray())
}

/**
 * The lines between the photos on the map as an "aurora thread" (owner 2026-12-04), with the photos moving with it: a
 * soft coloured glow, a white casing and a fine amber → rose → violet core that draws itself in from the oldest memory
 * to the newest, lighting each photo's bead and aura as it arrives. A white light then runs along it in time order; at
 * each photo it reaches, the aura flares in the thread's colour there and a ring opens around the photo. While the map
 * is dragged or zoomed the light runs lap after lap (the map renders those frames anyway); at rest it runs once every
 * [BEAT_GAP_MILLIS] and nothing is drawn in between. Hidden
 * tabs, a paused app and system animations off: no frames at all.
 */
@Composable
internal fun MemoryRouteLayers(map: MapLibreMap?, style: Style?, route: RouteGeometry) {
    val moving = animatorScale() != 0f
    val shown by rememberUpdatedState(tabShown())
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val cameraMoving = androidx.compose.runtime.remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    androidx.compose.runtime.DisposableEffect(map) {
        val m = map ?: return@DisposableEffect onDispose { }
        val started = MapLibreMap.OnCameraMoveStartedListener { cameraMoving.set(true) }
        val idle = MapLibreMap.OnCameraIdleListener { cameraMoving.set(false) }
        m.addOnCameraMoveStartedListener(started)
        m.addOnCameraIdleListener(idle)
        onDispose { m.removeOnCameraMoveStartedListener(started); m.removeOnCameraIdleListener(idle) }
    }
    LaunchedEffect(style, route, moving) {
        val styleNow = style ?: return@LaunchedEffect
        if (!styleNow.isFullyLoaded) return@LaunchedEffect
        val lines = FeatureCollection.fromFeatures(route.paths.map { path ->
            Feature.fromGeometry(LineString.fromLngLats(path.map { Point.fromLngLat(it.longitude, it.latitude) }))
        })
        val source = styleNow.getSourceAs<GeoJsonSource>(ROUTE_SOURCE)
        val round = arrayOf(PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND))
        if (source == null) {
            styleNow.addSource(GeoJsonSource(ROUTE_SOURCE, lines, GeoJsonOptions().withLineMetrics(true)))
            styleNow.addBelowMemoryPins(LineLayer(ROUTE_GLOW, ROUTE_SOURCE).instantPaint().withProperties(*round,
                PropertyFactory.lineGradient(threadGradient(1f)), PropertyFactory.lineWidth(13f), PropertyFactory.lineBlur(9f),
                PropertyFactory.lineOpacity(0.32f)))
            styleNow.addBelowMemoryPins(LineLayer(ROUTE_CASING, ROUTE_SOURCE).instantPaint().withProperties(*round,
                PropertyFactory.lineGradient(threadGradient(1f, white = 0.92f)), PropertyFactory.lineWidth(5.5f)))
            styleNow.addBelowMemoryPins(LineLayer(ROUTE_LINE, ROUTE_SOURCE).instantPaint().withProperties(*round,
                PropertyFactory.lineGradient(threadGradient(1f)), PropertyFactory.lineWidth(2.8f)))
            styleNow.addBelowMemoryPins(LineLayer(ROUTE_SHINE, ROUTE_SOURCE).instantPaint().withProperties(*round,
                PropertyFactory.lineGradient(shineGradient(-1f)), PropertyFactory.lineWidth(3.4f)))
        } else {
            source.setGeoJson(lines)
        }
        val glow = styleNow.getLayer(ROUTE_GLOW) ?: return@LaunchedEffect
        val casing = styleNow.getLayer(ROUTE_CASING) ?: return@LaunchedEffect
        val line = styleNow.getLayer(ROUTE_LINE) ?: return@LaunchedEffect
        val shine = styleNow.getLayer(ROUTE_SHINE) ?: return@LaunchedEffect
        // The photos' layers belong to the pins (they may come a moment later): looked up when they are needed.
        fun bead() = styleNow.getLayer(MAP_PIN_BEAD_LAYER)
        fun aura() = styleNow.getLayer(MAP_PIN_AURA_LAYER)
        fun ring() = styleNow.getLayer(MAP_PIN_RING_LAYER)
        fun reveal(r: Float) {
            glow.setProperties(PropertyFactory.lineGradient(threadGradient(r)))
            casing.setProperties(PropertyFactory.lineGradient(threadGradient(r, white = 0.92f)))
            line.setProperties(PropertyFactory.lineGradient(threadGradient(r)))
        }
        /**
         * The photos answering a light whose head is at [head]. Paint only: a photo's size is a layout property, and
         * changing it every frame made MapLibre lay the photos out and fade them in again, so the map kept drawing at
         * 120 frames a second (measured on the Fold6, 0.19.65).
         */
        fun answerAt(head: Float) {
            aura()?.setProperties(PropertyFactory.circleOpacity(answer(PinAnswer.aura, head)),
                PropertyFactory.circleRadius(answer(PinAnswer.auraRadius, head)))
            ring()?.setProperties(PropertyFactory.circleStrokeOpacity(answer(PinAnswer.ring, head)),
                PropertyFactory.circleRadius(answer(PinAnswer.ringRadius, head)),
                PropertyFactory.circleStrokeWidth(answer(PinAnswer.ringWidth, head)))
        }
        fun rest() {
            shine.setProperties(PropertyFactory.lineGradient(shineGradient(-1f)))
            bead()?.setProperties(PropertyFactory.circleOpacity(1f), PropertyFactory.circleStrokeOpacity(1f))
            aura()?.setProperties(PropertyFactory.circleOpacity(PIN_AURA_REST), PropertyFactory.circleRadius(PIN_AURA_RADIUS))
            ring()?.setProperties(PropertyFactory.circleStrokeOpacity(0f), PropertyFactory.circleRadius(PIN_RING_RADIUS))
        }
        if (!moving || route.paths.isEmpty()) {
            reveal(1f); rest()
            return@LaunchedEffect
        }
        fun now() = System.nanoTime() / 1_000_000L
        fun awake() = shown && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        try {
            // Draws itself in once, oldest memory to newest; each photo's bead and aura light as the thread arrives.
            val start = now()
            while (styleNow.isFullyLoaded) {
                val r = ((now() - start) / DRAW_IN_MILLIS).coerceAtMost(1f)
                val drawn = 1f - (1f - r) * (1f - r) * (1f - r)
                reveal(drawn)
                val since = Expression.subtract(Expression.literal(drawn), Expression.get(MAP_PIN_PHASE))
                val lit = Expression.step(since, Expression.literal(0f), Expression.stop(0f, Expression.literal(1f)))
                bead()?.setProperties(PropertyFactory.circleOpacity(lit), PropertyFactory.circleStrokeOpacity(lit))
                aura()?.setProperties(PropertyFactory.circleOpacity(Expression.step(since, Expression.literal(0f),
                    Expression.stop(0f, answer(PinAnswer.aura, drawn)))))
                map?.triggerRepaint()
                if (r >= 1f) break
                delay(FRAME_MILLIS)
            }
            rest()
            var sweepStart = now()
            var sweepLength = SWEEP_MILLIS
            var nextBeat = Long.MAX_VALUE
            while (styleNow.isFullyLoaded) {
                val t = now()
                if (sweepStart >= 0L) {
                    val k = (t - sweepStart) / sweepLength
                    if (k >= 1f) {
                        rest(); map?.triggerRepaint()
                        sweepStart = -1L
                        nextBeat = t + BEAT_GAP_MILLIS
                        continue
                    }
                    // An even pace, so every photo answers alike; the light fades in and out at the thread's ends.
                    val head = HEAD_FROM + (HEAD_TO - HEAD_FROM) * k
                    shine.setProperties(PropertyFactory.lineGradient(shineGradient(head)))
                    answerAt(head)
                    map?.triggerRepaint()
                    delay(FRAME_MILLIS)
                    continue
                }
                if (!awake()) { delay(400); continue }
                val dragging = cameraMoving.get()
                if (dragging || t >= nextBeat) {
                    sweepStart = t
                    sweepLength = if (dragging) SWEEP_MOVING_MILLIS else SWEEP_MILLIS
                    continue
                }
                // Resting: a cheap check a few times a second, no frames.
                delay(minOf(nextBeat - t, 150L).coerceAtLeast(16L))
            }
        } finally {
            if (styleNow.isFullyLoaded) { reveal(1f); rest() }
        }
    }
}
