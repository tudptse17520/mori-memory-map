package com.mori.memorymap.feature.journey

import android.graphics.Color as AndroidColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.map.addBelowMemoryPins
import com.mori.memorymap.feature.map.RoutePoint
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

private const val PAST_SOURCE = "mori-journey-past"
private const val TODAY_SOURCE = "mori-journey-today"
private const val HEAD_SOURCE = "mori-journey-head"
private const val FRIENDS_SOURCE = "mori-journey-friends"
private const val PAST_LINE = "mori-journey-past-line"
private const val FRIENDS_CASING = "mori-journey-friends-casing"
private const val FRIENDS_LINE = "mori-journey-friends-line"
private const val TODAY_GLOW = "mori-journey-today-glow"
private const val TODAY_CASING = "mori-journey-today-casing"
private const val TODAY_LINE = "mori-journey-today-line"
private const val HEAD_HALO = "mori-journey-head-halo"
private const val HEAD_CORE = "mori-journey-head-core"
private const val HUE = "hue"

// The user's road: the warm streak gradient of the memory route, brighter and bolder (owner 2026-12-03: "nổi bật").
private const val RoadStart = 0xFFFFB547.toInt()
private const val RoadMiddle = 0xFFFF7A59.toInt()
private const val RoadEnd = 0xFFFF3D77.toInt()
private const val RoadPast = 0xFFFF8F6B.toInt()
private const val Casing = 0xF2FFFFFF.toInt()

private fun roadGradient(revealed: Float): Expression {
    val p = revealed.coerceIn(0.001f, 1f)
    val stops = if (p >= 1f) arrayOf(Expression.stop(0f, Expression.color(RoadStart)), Expression.stop(0.55f, Expression.color(RoadMiddle)),
        Expression.stop(1f, Expression.color(RoadEnd)))
    else arrayOf(Expression.stop(0f, Expression.color(RoadStart)), Expression.stop(p * 0.55f, Expression.color(RoadMiddle)),
        Expression.stop(p, Expression.color(RoadEnd)), Expression.stop(minOf(p + 0.002f, 1f), Expression.color(AndroidColor.TRANSPARENT)))
    return Expression.interpolate(Expression.linear(), Expression.lineProgress(), *stops)
}

private fun lines(paths: List<List<RoutePoint>>, hue: Int? = null): List<Feature> = paths.filter { it.size >= 2 }.map { path ->
    Feature.fromGeometry(LineString.fromLngLats(path.map { Point.fromLngLat(it.longitude, it.latitude) })).apply {
        // to-color reads a CSS colour text, not a number.
        if (hue != null) addStringProperty(HUE, String.format("#%06X", hue and 0xFFFFFF))
    }
}

private fun Style.addBelowPins(layer: Layer) = addBelowMemoryPins(layer)

private fun round(vararg extra: org.maplibre.android.style.layers.PropertyValue<*>) =
    arrayOf(PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND), *extra)

/**
 * The roads on the map (owner request 2026-12-03): earlier days faded, friends' shared roads in their own colour, and
 * today's road bright on top, drawing itself in once when the map opens, with a still dot where the user was last.
 * The line grows as the recorder appends (the feed redraws every few seconds while moving); nothing animates at rest.
 */
@Composable
internal fun JourneyLayers(map: MapLibreMap?, style: Style?, journey: JourneyMapState) {
    val moving = animatorScale() != 0f
    val drawn = remember { booleanArrayOf(false) }
    LaunchedEffect(style, journey.today, journey.past, journey.friends, journey.head) {
        val styleNow = style ?: return@LaunchedEffect
        if (!styleNow.isFullyLoaded) return@LaunchedEffect
        val past = FeatureCollection.fromFeatures(lines(journey.past))
        val today = FeatureCollection.fromFeatures(lines(journey.today))
        val friends = FeatureCollection.fromFeatures(journey.friends.flatMap { lines(it.lines, it.hue) })
        val head = FeatureCollection.fromFeatures(listOfNotNull(journey.head?.let { Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)) }))
        if (styleNow.getSource(TODAY_SOURCE) == null) {
            styleNow.addSource(GeoJsonSource(PAST_SOURCE, past))
            styleNow.addSource(GeoJsonSource(FRIENDS_SOURCE, friends))
            styleNow.addSource(GeoJsonSource(TODAY_SOURCE, today, GeoJsonOptions().withLineMetrics(true)))
            styleNow.addSource(GeoJsonSource(HEAD_SOURCE, head))
            styleNow.addBelowPins(LineLayer(PAST_LINE, PAST_SOURCE).withProperties(*round(
                PropertyFactory.lineColor(RoadPast), PropertyFactory.lineWidth(3f), PropertyFactory.lineOpacity(0.5f))))
            styleNow.addBelowPins(LineLayer(FRIENDS_CASING, FRIENDS_SOURCE).withProperties(*round(
                PropertyFactory.lineColor(Casing), PropertyFactory.lineWidth(5.5f), PropertyFactory.lineOpacity(0.85f))))
            styleNow.addBelowPins(LineLayer(FRIENDS_LINE, FRIENDS_SOURCE).withProperties(*round(
                PropertyFactory.lineColor(Expression.toColor(Expression.get(HUE))), PropertyFactory.lineWidth(3f))))
            styleNow.addBelowPins(LineLayer(TODAY_GLOW, TODAY_SOURCE).withProperties(*round(
                PropertyFactory.lineColor(RoadMiddle), PropertyFactory.lineWidth(16f), PropertyFactory.lineBlur(10f),
                PropertyFactory.lineOpacity(0.42f))))
            styleNow.addBelowPins(LineLayer(TODAY_CASING, TODAY_SOURCE).withProperties(*round(
                PropertyFactory.lineColor(Casing), PropertyFactory.lineWidth(8.5f))))
            styleNow.addBelowPins(LineLayer(TODAY_LINE, TODAY_SOURCE).withProperties(*round(
                PropertyFactory.lineGradient(roadGradient(if (moving && !drawn[0]) 0f else 1f)), PropertyFactory.lineWidth(5f))))
            styleNow.addBelowPins(CircleLayer(HEAD_HALO, HEAD_SOURCE).withProperties(
                PropertyFactory.circleColor(RoadEnd), PropertyFactory.circleRadius(15f), PropertyFactory.circleBlur(0.9f),
                PropertyFactory.circleOpacity(0.45f)))
            styleNow.addBelowPins(CircleLayer(HEAD_CORE, HEAD_SOURCE).withProperties(
                PropertyFactory.circleColor(AndroidColor.WHITE), PropertyFactory.circleRadius(6.5f),
                PropertyFactory.circleStrokeColor(RoadEnd), PropertyFactory.circleStrokeWidth(3.5f)))
        } else {
            styleNow.getSourceAs<GeoJsonSource>(PAST_SOURCE)?.setGeoJson(past)
            styleNow.getSourceAs<GeoJsonSource>(FRIENDS_SOURCE)?.setGeoJson(friends)
            styleNow.getSourceAs<GeoJsonSource>(TODAY_SOURCE)?.setGeoJson(today)
            styleNow.getSourceAs<GeoJsonSource>(HEAD_SOURCE)?.setGeoJson(head)
        }
        val line = styleNow.getLayer(TODAY_LINE) ?: return@LaunchedEffect
        // Today's road draws itself in once (first time it has something to draw), then simply grows.
        if (!drawn[0] && journey.today.isNotEmpty()) {
            drawn[0] = true
            if (moving) {
                try {
                    Animatable(0f).animateTo(1f, tween(1_300, easing = FastOutSlowInEasing)) {
                        if (styleNow.isFullyLoaded) line.setProperties(PropertyFactory.lineGradient(roadGradient(value)))
                        map?.triggerRepaint()
                    }
                } finally {
                    if (styleNow.isFullyLoaded) line.setProperties(PropertyFactory.lineGradient(roadGradient(1f)))
                }
            } else line.setProperties(PropertyFactory.lineGradient(roadGradient(1f)))
        }
    }
}
