package com.mori.memorymap.feature.map

import android.graphics.Bitmap
import android.util.DisplayMetrics
import androidx.compose.ui.platform.LocalContext
import com.mori.memorymap.designsystem.animatorScale
import kotlin.math.roundToInt
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/**
 * A memory a friend shared with the user, with the point they chose to show (owner 2026-11-17: friends' memories on
 * the main map, with who took them and where). Only shares whose sender turned on "show where" carry a point.
 */
@Immutable
data class FriendMemoryPin(
    val shareId: String,
    val friendName: String,
    val latitude: Double,
    val longitude: Double,
    val capturedAt: Long,
    val placeName: String?,
    val thumbnail: ByteArray?,
    val authorUid: String = "",
    val title: String? = null,
    val avatar: ByteArray? = null,
    val circle: String = "",
) {
    override fun equals(other: Any?) = other is FriendMemoryPin && other.shareId == shareId && other.latitude == latitude &&
        other.longitude == longitude && other.friendName == friendName && other.title == title &&
        other.placeName == placeName && other.capturedAt == capturedAt && other.thumbnail.contentEquals(thumbnail) &&
        other.avatar.contentEquals(avatar) && other.circle == circle && other.authorUid == authorUid
    override fun hashCode() = shareId.hashCode()
}

internal const val FRIEND_MEMORY_LAYER = "mori-friend-memories"
internal const val FRIEND_MEMORY_ID = "share"
private const val FRIEND_MEMORY_SOURCE = "mori-friend-memories-source"
private const val FRIEND_MEMORY_ICON = "icon"

/**
 * The friends' memories as photo markers on the map: a round photo in a coloured ring (one colour per friend) with the
 * friend's name under it, drawn once per share into a small bitmap; under the live friends, over the user's own route.
 * Unread pins get a short arrival animation and keep a status dot until opened.
 */
private data class FriendPinAppearance(val pin: FriendMemoryPin, val unread: Boolean, val emoji: String?)

@Composable
internal fun FriendMemoryLayers(map: MapLibreMap?, style: Style?, pins: List<FriendMemoryPin>,
    unread: Set<String>, reactions: Map<String, String>) {
    val metrics = LocalContext.current.resources.displayMetrics
    val motion = animatorScale() > 0f
    val rendered = androidx.compose.runtime.remember(style, metrics.density) { mutableMapOf<String, FriendPinAppearance>() }
    LaunchedEffect(style, pins, unread, reactions, metrics.density, motion) {
        val styleNow = style ?: return@LaunchedEffect
        if (!styleNow.isFullyLoaded) return@LaunchedEffect
        if (styleNow.getSource(FRIEND_MEMORY_SOURCE) == null) {
            styleNow.addSource(GeoJsonSource(FRIEND_MEMORY_SOURCE))
            val layer = SymbolLayer(FRIEND_MEMORY_LAYER, FRIEND_MEMORY_SOURCE).withProperties(
                PropertyFactory.iconImage(Expression.get(FRIEND_MEMORY_ICON)),
                PropertyFactory.iconAllowOverlap(true), PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.iconAnchor(org.maplibre.android.style.layers.Property.ICON_ANCHOR_BOTTOM))
            if (styleNow.getLayer(LIVE_LAYER) != null) styleNow.addLayerBelow(layer, LIVE_LAYER) else styleNow.addLayer(layer)
        }
        val layer = styleNow.getLayerAs<SymbolLayer>(FRIEND_MEMORY_LAYER)
        layer?.setProperties(PropertyFactory.iconSize(1f))
        val appearances = pins.map { FriendPinAppearance(it, it.shareId in unread, reactions[it.shareId]) }
        val arriving = appearances.filter { it.unread && it.pin.shareId !in rendered }.mapTo(hashSetOf()) { it.pin.shareId }
        val added = appearances.filter { rendered[it.pin.shareId] != it }
        val images = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            added.map { it to marker(it, metrics) }
        }
        if (!styleNow.isFullyLoaded) return@LaunchedEffect
        for ((appearance, image) in images) {
            styleNow.addImage(iconOf(appearance.pin), image)
            rendered[appearance.pin.shareId] = appearance
        }
        styleNow.getSourceAs<GeoJsonSource>(FRIEND_MEMORY_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(pins.map { p ->
            Feature.fromGeometry(Point.fromLngLat(p.longitude, p.latitude)).apply {
                addBooleanProperty("arriving", p.shareId in arriving)
                addStringProperty(FRIEND_MEMORY_ID, p.shareId)
                addStringProperty(FRIEND_MEMORY_ICON, iconOf(p))
            }
        }))
        val active = pins.mapTo(hashSetOf()) { it.shareId }
        for (id in rendered.keys.toList()) if (id !in active) {
            rendered.remove(id)?.let { styleNow.removeImage(iconOf(it.pin)) }
        }
        if (motion && arriving.isNotEmpty() && layer != null) {
            val newPin = Expression.eq(Expression.get("arriving"), Expression.literal(true))
            val scale = androidx.compose.animation.core.Animatable(.86f)
            scale.animateTo(1.06f, androidx.compose.animation.core.tween(330)) {
                layer.setProperties(PropertyFactory.iconSize(Expression.switchCase(newPin, Expression.literal(value), Expression.literal(1f))))
            }
            scale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .82f, stiffness = 320f)) {
                layer.setProperties(PropertyFactory.iconSize(Expression.switchCase(newPin, Expression.literal(value), Expression.literal(1f))))
            }
        }
        layer?.setProperties(PropertyFactory.iconSize(1f))
        map?.triggerRepaint()
    }
}

private fun iconOf(p: FriendMemoryPin) = "mori-friend-memory-" + p.shareId

/** The ring colour of a friend: the same friend always the same, from a warm palette that reads on every map art. */
internal fun friendRing(name: String): Int {
    val palette = intArrayOf(0xFFE8697A.toInt(), 0xFF6C8EF5.toInt(), 0xFF45B39D.toInt(), 0xFFF2A541.toInt(), 0xFFA66CF5.toInt(), 0xFF3FA7D6.toInt())
    return palette[(name.hashCode() and 0x7fffffff) % palette.size]
}

private fun marker(appearance: FriendPinAppearance, metrics: DisplayMetrics): Bitmap {
    val p = appearance.pin
    val d = metrics.density * (68f / 132f)
    val size = 132
    val labelH = 40
    val width = size + 24
    val bmp = Bitmap.createBitmap(metrics, (width * d).roundToInt(), ((size + labelH + 12) * d).roundToInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.scale(d, d)
    val cx = width / 2f
    val r = size / 2f
    val ring = friendRing(p.authorUid.ifEmpty { p.friendName })
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    // A soft shadow, the ring, then the photo (or the friend's initial on the ring colour).
    paint.color = 0x40000000
    c.drawCircle(cx, r + 4f, r, paint)
    paint.color = ring
    c.drawCircle(cx, r, r, paint)
    paint.color = 0xFFFFFFFF.toInt()
    c.drawCircle(cx, r, r - 7f, paint)
    val photo = p.thumbnail?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
    if (photo != null) {
        val inner = r - 11f
        val scale = maxOf(2 * inner / photo.width, 2 * inner / photo.height)
        val shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shader.setLocalMatrix(Matrix().apply {
            setScale(scale, scale)
            postTranslate(cx - photo.width * scale / 2f, r - photo.height * scale / 2f)
        })
        c.drawCircle(cx, r, inner, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader })
        photo.recycle()
    } else {
        paint.color = ring
        c.drawCircle(cx, r, r - 11f, paint)
        paint.color = 0xFFFFFFFF.toInt()
        paint.textSize = 54f
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        c.drawText(p.friendName.take(1).uppercase(), cx, r + 19f, paint)
    }
    val face = p.avatar?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    authorStamp(c, 9f, size - 8f, 2.20f, p.friendName, face, android.graphics.Color.rgb(
        (android.graphics.Color.red(ring) * .62f).toInt(), (android.graphics.Color.green(ring) * .62f).toInt(),
        (android.graphics.Color.blue(ring) * .62f).toInt()))
    face?.recycle()
    if (appearance.unread) {
        paint.color = 0xFFFFFFFF.toInt()
        c.drawCircle(cx + 45, 21f, 13f, paint)
        paint.color = 0xFFE75166.toInt()
        c.drawCircle(cx + 45, 21f, 9f, paint)
    }
    appearance.emoji?.let { reactionStamp(c, cx - 44, 22f, 1.65f, it) }
    return bmp
}
