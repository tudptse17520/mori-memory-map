package com.mori.memorymap.feature.map

import android.graphics.Bitmap
import android.util.DisplayMetrics
import kotlin.math.roundToInt
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.runtime.Immutable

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

/** The ring colour of a friend: the same friend always the same, from a warm palette that reads on every map art. */
internal fun friendRing(name: String): Int {
    val palette = intArrayOf(0xFFE8697A.toInt(), 0xFF6C8EF5.toInt(), 0xFF45B39D.toInt(), 0xFFF2A541.toInt(), 0xFFA66CF5.toInt(), 0xFF3FA7D6.toInt())
    return palette[(name.hashCode() and 0x7fffffff) % palette.size]
}

/** Round friend marker with author, an optional group count and a dot for any unviewed member. */
internal fun friendMemoryMarkerBitmap(p: FriendMemoryPin, metrics: DisplayMetrics, count: Int,
    unread: Boolean, emoji: String?): Bitmap {
    val d = metrics.density * (68f / 132f)
    val size = 132
    val labelH = 40
    val width = size + 24
    val bmp = Bitmap.createBitmap(metrics, (width * d).roundToInt(), ((size + labelH + 12) * d).roundToInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.scale(d, d)
    val cx = width / 2f
    val r = size / 2f
    val ring = if (p.circle == "closePins") android.graphics.Color.rgb(57, 215, 154) else friendRing(p.authorUid.ifEmpty { p.friendName })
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
    if (count > 1) drawMemoryClusterCount(c, width.toFloat() - 5, 3f, clusterCountLabel(count), 1.85f)
    if (unread) drawUnreadMemoryDot(c, if (count == 1) cx + 45 else cx + 49,
        if (count == 1) 21f else 60f, 1.55f)
    emoji?.let { reactionStamp(c, cx - 44, 22f, 1.65f, it) }
    return bmp
}
