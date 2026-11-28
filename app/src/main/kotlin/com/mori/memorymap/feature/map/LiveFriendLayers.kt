package com.mori.memorymap.feature.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.live.LiveFriendPin
import kotlinx.coroutines.delay
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

internal const val LIVE_LAYER = "mori-live-friends"
internal const val LIVE_UID = "uid"
private const val LIVE_SOURCE = "mori-live-source"
private const val LIVE_PULSE = "mori-live-pulse"
private const val LIVE_ICON = "icon"
private const val LIVE_MOVING = "moving"
private const val LIVE_PHASE = "phase"
private const val GLIDE_MILLIS = 900L
private const val PULSE_MILLIS = 2_400L
private const val FRAME = 16L

/**
 * Friends sharing live location both ways (Mori+), on the map above the memories: a round avatar in the friend's own
 * colour with their initial, gliding to each new position (~0.9 s) instead of jumping, and a ripple around those on
 * the move for a couple of seconds after each update. Frames run only while something glides or ripples; an idle map
 * draws nothing. Tapping an avatar is handled by the canvas (layer [LIVE_LAYER], property [LIVE_UID]).
 */
@Composable
internal fun LiveFriendLayers(map: MapLibreMap?, style: Style?, friends: List<LiveFriendPin>) {
    val moving = animatorScale() != 0f
    val shown = remember { HashMap<String, Pair<Double, Double>>() }
    LaunchedEffect(style, friends, moving) {
        val styleNow = style ?: return@LaunchedEffect
        if (!styleNow.isFullyLoaded) return@LaunchedEffect
        if (styleNow.getSource(LIVE_SOURCE) == null) {
            styleNow.addSource(GeoJsonSource(LIVE_SOURCE, FeatureCollection.fromFeatures(emptyList())))
            styleNow.addLayer(CircleLayer(LIVE_PULSE, LIVE_SOURCE).withProperties(
                PropertyFactory.circleColor(Expression.get("tint")),
                PropertyFactory.circleRadius(Expression.product(Expression.literal(46f), Expression.get(LIVE_PHASE))),
                PropertyFactory.circleOpacity(Expression.product(Expression.literal(0.45f),
                    Expression.subtract(Expression.literal(1f), Expression.get(LIVE_PHASE)))),
                PropertyFactory.circleBlur(0.4f)))
            styleNow.addLayer(SymbolLayer(LIVE_LAYER, LIVE_SOURCE).withProperties(
                PropertyFactory.iconImage(Expression.get(LIVE_ICON)), PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true)))
        }
        friends.forEach { f -> if (styleNow.getImage(iconOf(f)) == null) styleNow.addImage(iconOf(f), avatar(f)) }
        val source = styleNow.getSourceAs<GeoJsonSource>(LIVE_SOURCE) ?: return@LaunchedEffect
        val from = friends.associate { it.uid to (shown[it.uid] ?: (it.latitude to it.longitude)) }
        val anyMoving = friends.any { it.moving }
        val total = if (!moving) 0L else maxOf(if (from.any { (uid, p) -> friends.first { it.uid == uid }.let { f -> p != f.latitude to f.longitude } }) GLIDE_MILLIS else 0L,
            if (anyMoving) PULSE_MILLIS else 0L)
        val start = System.nanoTime() / 1_000_000L
        while (true) {
            val t = if (total == 0L) Long.MAX_VALUE else System.nanoTime() / 1_000_000L - start
            val glide = (t / GLIDE_MILLIS.toFloat()).coerceIn(0f, 1f).let { 1 - (1 - it) * (1 - it) * (1 - it) }
            val pulse = if (t >= PULSE_MILLIS) 0f else (t % 1200L) / 1200f
            source.setGeoJson(FeatureCollection.fromFeatures(friends.map { f ->
                val (lat0, lon0) = from.getValue(f.uid)
                val lat = lat0 + (f.latitude - lat0) * glide
                val lon = lon0 + (f.longitude - lon0) * glide
                shown[f.uid] = lat to lon
                Feature.fromGeometry(Point.fromLngLat(lon, lat)).apply {
                    addStringProperty(LIVE_UID, f.uid); addStringProperty(LIVE_ICON, iconOf(f))
                    addBooleanProperty(LIVE_MOVING, f.moving)
                    addNumberProperty(LIVE_PHASE, if (f.moving) pulse else 0f)
                    addStringProperty("tint", String.format("#%06X", Color.hsv(f.hue, 0.55f, 0.9f).toArgb() and 0xFFFFFF))
                }
            }))
            map?.triggerRepaint()
            if (t >= total) break
            delay(FRAME)
        }
    }
}

private fun iconOf(f: LiveFriendPin) = "mori-live-" + f.uid + "-" + f.name.take(1)

/** A round avatar: the friend's colour, a white ring and a soft shadow, their initial in the middle. */
private fun avatar(f: LiveFriendPin): Bitmap {
    val size = 132
    val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = 0x40000000; c.drawCircle(size / 2f, size / 2f + 4, size / 2.3f, p)
    p.color = 0xFFFFFFFF.toInt(); c.drawCircle(size / 2f, size / 2f, size / 2.3f, p)
    p.color = Color.hsv(f.hue, 0.55f, 0.9f).toArgb(); c.drawCircle(size / 2f, size / 2f, size / 2.3f - 7, p)
    p.color = 0xFFFFFFFF.toInt(); p.textAlign = Paint.Align.CENTER; p.textSize = size * 0.42f
    p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    c.drawText(f.name.take(1).uppercase(), size / 2f, size / 2f - (p.descent() + p.ascent()) / 2, p)
    return b
}
