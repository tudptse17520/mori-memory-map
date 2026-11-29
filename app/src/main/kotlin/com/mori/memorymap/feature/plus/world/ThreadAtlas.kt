package com.mori.memorymap.feature.plus.world

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.ExifInterface
import java.io.File
import kotlin.math.min

/**
 * One texture for the whole world (2048 × 2048, drawn once on the CPU with the platform Canvas): 48 polaroid tiles of
 * 256 px (a photo, its date on the white band) and 32 label strips of 512 × 64 (place names, years).
 */
object ThreadAtlas {
    const val SIZE = 2048
    const val TILE = 256
    private const val COLS = SIZE / TILE
    private const val LABEL_W = 512
    private const val LABEL_H = 64
    private const val LABEL_TOP = TILE * (THREAD_MAX / COLS)
    private const val LABEL_COLS = SIZE / LABEL_W

    /** World height of a label strip (its width follows the text). */
    const val LABEL_WORLD_H = 0.62f

    /** u0, v0, u1, v1 of photo tile [i]. */
    fun photoUv(i: Int): FloatArray {
        val x = (i % COLS) * TILE
        val y = (i / COLS) * TILE
        return floatArrayOf(x / SIZE.toFloat(), y / SIZE.toFloat(), (x + TILE) / SIZE.toFloat(), (y + TILE) / SIZE.toFloat())
    }

    /** u0, v0, u1, v1 of label slot [slot], [width] (0…1) of the strip, centred. */
    fun labelUv(slot: Int, width: Float): FloatArray {
        val cx = (slot % LABEL_COLS) * LABEL_W + LABEL_W / 2f
        val y = LABEL_TOP + (slot / LABEL_COLS) * LABEL_H
        val half = width * LABEL_W / 2f
        return floatArrayOf((cx - half) / SIZE, y / SIZE.toFloat(), (cx + half) / SIZE, (y + LABEL_H) / SIZE.toFloat())
    }

    /**
     * Draws the atlas of [world]: each card's photo from [photo] (null: a soft coloured tile), with [date] under it;
     * then the labels: [placeNames] (one per place, null for none) and the years.
     */
    fun build(world: ThreadWorld, photo: (Int) -> File?, date: (Long) -> String, placeNames: List<String?>): Pair<Bitmap, Labels> {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(250, 247, 240) }
        val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 0, 0, 0) }
        val pic = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(70, 66, 84); textSize = 23f; textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tones = intArrayOf(0xFFFFB37A.toInt(), 0xFF7AC8FF.toInt(), 0xFF9BE37A.toInt(), 0xFFF27AB8.toInt(), 0xFFB89BFF.toInt())
        world.cards.forEachIndexed { i, card ->
            if (i >= THREAD_MAX) return@forEachIndexed
            val x = (i % COLS) * TILE.toFloat()
            val y = (i / COLS) * TILE.toFloat()
            canvas.drawRoundRect(RectF(x + 8, y + 10, x + 250, y + 252), 16f, 16f, shade)
            canvas.drawRoundRect(RectF(x + 6, y + 6, x + 248, y + 248), 16f, 16f, frame)
            val hole = RectF(x + 17, y + 17, x + 237, y + 203)
            val image = runCatching { decodeSquare(photo(i), 256) }.getOrNull()
            if (image != null) {
                canvas.drawBitmap(image, centreCrop(image.width, image.height, hole.width() / hole.height()), hole, pic)
                image.recycle()
            } else {
                canvas.drawRect(hole, Paint().apply { color = tones[i % tones.size] })
            }
            canvas.drawText(date(card.memory.createdAtMillis), x + TILE / 2f, y + 233f, ink)
        }

        val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 12, 14, 34) }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 32f; textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        var slot = 0
        fun label(s: String, gold: Boolean): Pair<Int, Float> {
            val cx = (slot % LABEL_COLS) * LABEL_W + LABEL_W / 2f
            val top = LABEL_TOP + (slot / LABEL_COLS) * LABEL_H.toFloat()
            val w = min(LABEL_W - 8f, text.measureText(s) + 40f)
            pill.color = if (gold) Color.argb(170, 60, 40, 8) else Color.argb(150, 12, 14, 34)
            canvas.drawRoundRect(RectF(cx - w / 2f, top + 6, cx + w / 2f, top + LABEL_H - 6), 26f, 26f, pill)
            text.color = if (gold) Color.rgb(255, 216, 140) else Color.WHITE
            canvas.drawText(s, cx, top + 44f, text)
            return slot++ to w / LABEL_W
        }
        val placeSlot = IntArray(world.places.size) { -1 }
        val placeWidth = FloatArray(world.places.size)
        for (p in labelledPlaces(world.places, placeNames)) {
            val (s, w) = label(fit(placeNames[p]!!, text), gold = false)
            placeSlot[p] = s; placeWidth[p] = w
        }
        val yearSlot = IntArray(world.years.size) { -1 }
        val yearWidth = FloatArray(world.years.size)
        world.years.forEachIndexed { i, y ->
            if (slot >= THREAD_LABELS * 2) return@forEachIndexed
            val (s, w) = label(y.year.toString(), gold = true)
            yearSlot[i] = s; yearWidth[i] = w
        }
        return bitmap to Labels(placeSlot, placeWidth, yearSlot, yearWidth)
    }

    /** Where each label went (slot −1: none) and how wide it is (0…1 of a strip). */
    class Labels(val placeSlot: IntArray, val placeWidth: FloatArray, val yearSlot: IntArray, val yearWidth: FloatArray)

    private fun fit(s: String, paint: Paint): String {
        if (paint.measureText(s) + 40f <= LABEL_W - 8f) return s
        var t = s
        while (t.length > 2 && paint.measureText("$t…") + 40f > LABEL_W - 8f) t = t.dropLast(1)
        return t.trimEnd() + "…"
    }

    /** The centred part of a [w] × [h] image with the shape [aspect] (width / height). */
    private fun centreCrop(w: Int, h: Int, aspect: Float): Rect =
        if (w / h.toFloat() > aspect) {
            val cw = (h * aspect).toInt()
            Rect((w - cw) / 2, 0, (w - cw) / 2 + cw, h)
        } else {
            val ch = (w / aspect).toInt()
            Rect(0, (h - ch) / 2, w, (h - ch) / 2 + ch)
        }

    /** A small upright copy of a photo (its shorter side about [px]), or null. */
    private fun decodeSquare(file: File?, px: Int): Bitmap? {
        if (file == null || !file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
        val raw = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val turn = runCatching {
            when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        val scale = min(1f, px / min(raw.width, raw.height).toFloat().coerceAtLeast(1f))
        if (turn == 0f && scale >= 0.999f) return raw
        val m = Matrix().apply { postScale(scale, scale); postRotate(turn) }
        val out = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        if (out !== raw) raw.recycle()
        return out
    }
}

/** The places that get a name label: the [THREAD_LABELS] with most memories that have a name. Pure. */
fun labelledPlaces(places: List<ThreadPlace>, names: List<String?>): List<Int> =
    places.indices.filter { names.getOrNull(it) != null }.sortedByDescending { places[it].count }.take(THREAD_LABELS)
