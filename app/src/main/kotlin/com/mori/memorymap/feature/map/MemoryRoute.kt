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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.hypot
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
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
    for (i in 0 until stops.lastIndex) {
        val a = stops[i]
        val b = stops[i + 1]
        // Work in a plane where a degree of longitude is as long as a degree of latitude here, so the bend is round.
        val scale = cos(Math.toRadians((a.latitude + b.latitude) / 2)).coerceAtLeast(0.01)
        val dx = (b.longitude - a.longitude) * scale
        val dy = b.latitude - a.latitude
        val side = if (i % 2 == 0) 1 else -1
        val cx = (a.longitude * scale + b.longitude * scale) / 2 - dy * CURVE_BEND * side
        val cy = (a.latitude + b.latitude) / 2 + dx * CURVE_BEND * side
        for (s in 1..samples) {
            val t = s.toDouble() / samples
            val u = 1 - t
            val x = u * u * a.longitude * scale + 2 * u * t * cx + t * t * b.longitude * scale
            val y = u * u * a.latitude + 2 * u * t * cy + t * t * b.latitude
            points += RoutePoint(x / scale, y)
        }
    }
    return points
}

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

/** Laps the light runs each time the map opens; then the map rests, so panning has the frames to itself. */
private const val COMET_LAPS = 2
private const val DRAW_IN_MILLIS = 1_600f
private const val FRAME_MILLIS = 33L
private const val ROUTE_SOURCE = "mori-route"
private const val COMET_SOURCE = "mori-route-comet"
private const val ROUTE_GLOW = "mori-route-glow"
private const val ROUTE_CASING = "mori-route-casing"
private const val ROUTE_LINE = "mori-route-line"
private const val COMET_HALO = "mori-route-comet-halo"
private const val COMET_CORE = "mori-route-comet-core"
private const val COMET_ALPHA = "alpha"

// Plain ARGB ints, so the pure route code also loads in unit tests. The streak gradient of the Figma progress (Mori Camera / Premium Warm Gradient), oldest stop to newest.
private const val RouteStart = 0xFFFFC45E.toInt()
private const val RouteMiddle = 0xFFFF9470.toInt()
private const val RouteEnd = 0xFFFF547C.toInt()
private const val RouteCasing = 0xD9FFFFFF.toInt()

/** The line's colours along it, shown up to [revealed] (0…1) and clear after: the draw-in of the journey. */
private fun routeGradient(revealed: Float): Expression {
    val p = revealed.coerceIn(0.001f, 1f)
    val stops = if (p >= 1f) arrayOf(
        Expression.stop(0f, Expression.color(RouteStart)), Expression.stop(0.5f, Expression.color(RouteMiddle)),
        Expression.stop(1f, Expression.color(RouteEnd)))
    else arrayOf(
        Expression.stop(0f, Expression.color(RouteStart)), Expression.stop(p * 0.5f, Expression.color(RouteMiddle)),
        Expression.stop(p, Expression.color(RouteEnd)), Expression.stop(minOf(p + 0.002f, 1f), Expression.color(AndroidColor.TRANSPARENT)))
    return Expression.interpolate(Expression.linear(), Expression.lineProgress(), *stops)
}

private fun Style.addBelowPins(layer: Layer) {
    if (getLayer(MAP_PIN_LAYER) != null) addLayerBelow(layer, MAP_PIN_LAYER) else addLayer(layer)
}

/**
 * Lines between the photos on the map (owner request 2026-11-11, from 25 — Memory Route 21:207): each journey draws
 * itself in from its first stop to its last in the warm streak gradient, over a white casing and a soft glow, and a
 * light keeps travelling along it from the oldest photo to the newest. Everything sits under the photo markers. With
 * system animations off the lines are drawn at once and nothing moves.
 */
@Composable
internal fun MemoryRouteLayers(map: MapLibreMap?, style: Style?, pins: List<MemoryPin>) {
    val moving = animatorScale() != 0f
    val shown by rememberUpdatedState(tabShown())
    LaunchedEffect(style, pins, moving) {
        val styleNow = style ?: return@LaunchedEffect
        if (!styleNow.isFullyLoaded) return@LaunchedEffect
        val (paths, lines) = withContext(Dispatchers.Default) {
            val journeys = memoryJourneys(pins).map { MeasuredJourney(journeyCurve(it)) }
            journeys to FeatureCollection.fromFeatures(journeys.map { journey ->
                Feature.fromGeometry(LineString.fromLngLats(journey.points.map { Point.fromLngLat(it.longitude, it.latitude) }))
            })
        }
        if (!styleNow.isFullyLoaded) return@LaunchedEffect
        val source = styleNow.getSourceAs<GeoJsonSource>(ROUTE_SOURCE)
        if (source == null) {
            styleNow.addSource(GeoJsonSource(ROUTE_SOURCE, lines, GeoJsonOptions().withLineMetrics(true)))
            styleNow.addSource(GeoJsonSource(COMET_SOURCE, FeatureCollection.fromFeatures(emptyList())))
            styleNow.addBelowPins(LineLayer(ROUTE_GLOW, ROUTE_SOURCE).withProperties(
                PropertyFactory.lineColor(RouteMiddle), PropertyFactory.lineWidth(12f), PropertyFactory.lineBlur(8f),
                PropertyFactory.lineOpacity(0.35f), PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)))
            styleNow.addBelowPins(LineLayer(ROUTE_CASING, ROUTE_SOURCE).withProperties(
                PropertyFactory.lineColor(RouteCasing), PropertyFactory.lineWidth(6.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)))
            styleNow.addBelowPins(LineLayer(ROUTE_LINE, ROUTE_SOURCE).withProperties(
                PropertyFactory.lineGradient(routeGradient(1f)), PropertyFactory.lineWidth(3.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)))
            styleNow.addBelowPins(CircleLayer(COMET_HALO, COMET_SOURCE).withProperties(
                PropertyFactory.circleColor(RouteStart), PropertyFactory.circleRadius(11f), PropertyFactory.circleBlur(1f),
                PropertyFactory.circleOpacity(Expression.product(Expression.literal(0.8f), Expression.get(COMET_ALPHA)))))
            styleNow.addBelowPins(CircleLayer(COMET_CORE, COMET_SOURCE).withProperties(
                PropertyFactory.circleColor(AndroidColor.WHITE), PropertyFactory.circleRadius(4f),
                PropertyFactory.circleStrokeColor(RouteEnd), PropertyFactory.circleStrokeWidth(2f),
                PropertyFactory.circleOpacity(Expression.get(COMET_ALPHA)), PropertyFactory.circleStrokeOpacity(Expression.get(COMET_ALPHA))))
        } else source.setGeoJson(lines)
        val line = styleNow.getLayer(ROUTE_LINE) ?: return@LaunchedEffect
        val comets = styleNow.getSourceAs<GeoJsonSource>(COMET_SOURCE) ?: return@LaunchedEffect
        if (!moving || paths.isEmpty()) {
            line.setProperties(PropertyFactory.lineGradient(routeGradient(1f)))
            comets.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
            return@LaunchedEffect
        }
        // Frames run only while this map is composed and its style loaded; leaving the screen cancels them.
        val start = System.nanoTime() / 1_000_000L
        var revealed = 0f
        while (styleNow.isFullyLoaded) {
            delay(FRAME_MILLIS)
            val now = System.nanoTime() / 1_000_000L
            if ((now - start - DRAW_IN_MILLIS) / 1000f > COMET_LAPS * COMET_LAP_SECONDS) {
                if (revealed < 1f) line.setProperties(PropertyFactory.lineGradient(routeGradient(1f)))
                comets.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
                if (shown) map?.triggerRepaint()
                break
            }
            if (!shown) continue
            if (revealed < 1f) {
                revealed = ((now - start) / DRAW_IN_MILLIS).coerceAtMost(1f)
                line.setProperties(PropertyFactory.lineGradient(routeGradient(revealed)))
            } else {
                val seconds = (now - start - DRAW_IN_MILLIS.toLong()) / 1000f
                comets.setGeoJson(FeatureCollection.fromFeatures(paths.mapIndexed { index, path ->
                    val fraction = cometFraction(seconds, index)
                    val at = path.at(fraction)
                    Feature.fromGeometry(Point.fromLngLat(at.longitude, at.latitude)).apply { addNumberProperty(COMET_ALPHA, cometAlpha(fraction)) }
                }))
            }
            map?.triggerRepaint()
        }
    }
}
