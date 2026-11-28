package com.mori.memorymap.feature.map

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * The texture of an art style painted once into a bitmap (Mori+ "Bản đồ nghệ thuật", owner requests 2026-11-12: far
 * more beautiful, premium, and still smooth). Everything comes from fixed seeds and code, no image file ships with the
 * app. Painted off the main thread at a fraction of the screen's size; showing it is then one bitmap per frame.
 * Null for [ArtTexture.None].
 */
internal fun paintArtTexture(texture: ArtTexture, width: Int, height: Int): Bitmap? {
    if (texture == ArtTexture.None || width <= 0 || height <= 0) return null
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val c = Canvas(bitmap)
    val w = width.toFloat()
    val h = height.toFloat()
    val unit = max(w, h) / 1000f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    when (texture) {
        ArtTexture.None -> Unit
        ArtTexture.Paper -> paper(c, w, h, unit, paint)
        ArtTexture.Watercolor -> watercolor(c, w, h, unit, paint)
        ArtTexture.Neon -> neon(c, w, h, unit, paint)
        ArtTexture.Ink -> ink(c, w, h, unit, paint)
        ArtTexture.Blossom -> blossom(c, w, h, unit, paint)
        ArtTexture.Blueprint -> blueprint(c, w, h, unit, paint)
        ArtTexture.Gold -> gold(c, w, h, unit, paint)
    }
    return bitmap
}

private fun Paint.reset(color: Int): Paint = apply {
    shader = null; maskFilter = null; style = Paint.Style.FILL; strokeWidth = 0f; this.color = color; alpha = Color.alpha(color)
}

private object Color {
    fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b
    fun alpha(c: Int) = c ushr 24
}

private fun vignette(c: Canvas, w: Float, h: Float, edge: Int, from: Float, paint: Paint) {
    paint.reset(0)
    paint.shader = RadialGradient(w / 2, h / 2, hypot(w, h) / 2, intArrayOf(0, 0, edge), floatArrayOf(0f, from, 1f),
        Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w, h, paint)
}

private fun grain(c: Canvas, w: Float, h: Float, count: Int, tone: Int, maxAlpha: Int, seed: Int, paint: Paint) {
    val r = Random(seed)
    repeat(count) {
        paint.reset(Color.argb(r.nextInt(maxAlpha), tone shr 16 and 255, tone shr 8 and 255, tone and 255))
        c.drawPoint(r.nextFloat() * w, r.nextFloat() * h, paint)
    }
}

/** Old paper: warm tone, fibres, coffee rings, embossed folds and burnt edges. */
private fun paper(c: Canvas, w: Float, h: Float, u: Float, p: Paint) {
    c.drawColor(Color.argb(46, 200, 155, 90))
    val r = Random(21)
    p.reset(0); p.style = Paint.Style.STROKE
    repeat(1400) {
        p.color = Color.argb(10 + r.nextInt(26), 110, 80, 40)
        p.strokeWidth = u * (0.4f + r.nextFloat() * 0.8f)
        val x = r.nextFloat() * w; val y = r.nextFloat() * h; val a = r.nextFloat() * PI.toFloat() * 2; val l = u * (3 + r.nextFloat() * 14)
        c.drawLine(x, y, x + cos(a) * l, y + sin(a) * l, p)
    }
    grain(c, w, h, 9000, 0x5A3A18, 34, 3, p)
    // Coffee rings: uneven, a little blurred, with a faint stain inside.
    for ((cx, cy, rr) in listOf(Triple(0.78f, 0.36f, 70f), Triple(0.22f, 0.8f, 46f))) {
        p.reset(Color.argb(16, 140, 90, 40)); c.drawCircle(w * cx, h * cy, u * rr, p)
        p.reset(Color.argb(70, 120, 76, 34)); p.style = Paint.Style.STROKE; p.strokeWidth = u * 3.2f
        p.maskFilter = BlurMaskFilter(u * 2.5f, BlurMaskFilter.Blur.NORMAL)
        c.drawArc(w * cx - u * rr, h * cy - u * rr, w * cx + u * rr, h * cy + u * rr, 20f, 300f, false, p)
    }
    // Folds: a shadow and a highlight side by side, like paper creased and opened.
    p.reset(Color.argb(46, 90, 62, 28)); p.strokeWidth = u * 2f
    c.drawLine(w / 3, 0f, w / 3, h, p); c.drawLine(0f, h * 0.55f, w, h * 0.55f, p)
    p.reset(Color.argb(60, 255, 250, 235)); p.strokeWidth = u * 1.6f
    c.drawLine(w / 3 + u * 2.5f, 0f, w / 3 + u * 2.5f, h, p); c.drawLine(0f, h * 0.55f + u * 2.5f, w, h * 0.55f + u * 2.5f, p)
    vignette(c, w, h, Color.argb(120, 110, 72, 30), 0.58f, p)
    // A deckled edge: a fine, slightly wandering darker line just inside the border, like hand-made paper.
    val inset = u * 7
    val edge = Path()
    val steps = 160
    for (k in 0..steps) {
        val f = k / steps.toFloat()
        val (x, y) = when {
            f < 0.25f -> (inset + (w - 2 * inset) * f * 4) to inset
            f < 0.5f -> (w - inset) to (inset + (h - 2 * inset) * (f - 0.25f) * 4)
            f < 0.75f -> (w - inset - (w - 2 * inset) * (f - 0.5f) * 4) to (h - inset)
            else -> inset to (h - inset - (h - 2 * inset) * (f - 0.75f) * 4)
        }
        val jx = x + (r.nextFloat() - 0.5f) * u * 2.2f
        val jy = y + (r.nextFloat() - 0.5f) * u * 2.2f
        if (k == 0) edge.moveTo(jx, jy) else edge.lineTo(jx, jy)
    }
    p.reset(Color.argb(70, 110, 70, 30)); p.style = Paint.Style.STROKE; p.strokeWidth = u * 1.4f
    c.drawPath(edge, p)
}

/** Watercolour: pigment blooms whose edges darken where the water dried, splatters and drawing-paper grain. */
private fun watercolor(c: Canvas, w: Float, h: Float, u: Float, p: Paint) {
    val r = Random(11)
    val pigments = intArrayOf(0x5FA8E0, 0xF08AA6, 0xF6CE5A, 0x86D0A2, 0xB79BE8)
    repeat(11) { i ->
        val col = pigments[i % pigments.size]
        val cx = r.nextFloat() * w; val cy = r.nextFloat() * h; val rr = u * (110 + r.nextFloat() * 170)
        val blob = Path()
        for (k in 0..28) {
            val a = k / 28f * 2 * PI.toFloat()
            val rad = rr * (0.82f + 0.3f * sin(a * 3 + i) * r.nextFloat())
            if (k == 0) blob.moveTo(cx + cos(a) * rad, cy + sin(a) * rad) else blob.lineTo(cx + cos(a) * rad, cy + sin(a) * rad)
        }
        blob.close()
        p.reset(0)
        p.shader = RadialGradient(cx, cy, rr, intArrayOf(Color.argb(58, col shr 16, col shr 8 and 255, col and 255),
            Color.argb(105, col shr 16, col shr 8 and 255, col and 255)), floatArrayOf(0.2f, 1f), Shader.TileMode.CLAMP)
        p.maskFilter = BlurMaskFilter(u * 6, BlurMaskFilter.Blur.NORMAL)
        c.drawPath(blob, p)
        p.reset(Color.argb(130, col shr 16, col shr 8 and 255, col and 255)); p.style = Paint.Style.STROKE
        p.strokeWidth = u * 2.2f; p.maskFilter = BlurMaskFilter(u * 1.8f, BlurMaskFilter.Blur.NORMAL)
        c.drawPath(blob, p)
    }
    repeat(70) {
        val col = pigments[r.nextInt(pigments.size)]
        p.reset(Color.argb(60 + r.nextInt(80), col shr 16, col shr 8 and 255, col and 255))
        c.drawCircle(r.nextFloat() * w, r.nextFloat() * h, u * (0.8f + r.nextFloat() * 3.5f), p)
    }
    grain(c, w, h, 7000, 0x8C8070, 26, 5, p)
    vignette(c, w, h, Color.argb(150, 255, 255, 255), 0.62f, p)
}

/** Neon night: violet haze, magenta and cyan glows, a synthwave grid rising from the bottom, stars, scan lines. */
private fun neon(c: Canvas, w: Float, h: Float, u: Float, p: Paint) {
    c.drawColor(Color.argb(40, 59, 31, 143))
    p.reset(0); p.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(Color.argb(90, 255, 43, 214), 0, 0, Color.argb(90, 0, 229, 255)),
        floatArrayOf(0f, 0.3f, 0.7f, 1f), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w, h, p)
    // The grid: lines towards a vanishing point and rows closer together near the horizon, fading out upwards.
    val horizon = h * 0.62f
    val vx = w / 2
    p.reset(0); p.style = Paint.Style.STROKE; p.strokeWidth = u * 1.6f
    p.maskFilter = BlurMaskFilter(u * 1.2f, BlurMaskFilter.Blur.SOLID)
    for (k in -9..9) {
        p.shader = LinearGradient(0f, horizon, 0f, h, intArrayOf(0, Color.argb(120, 0, 229, 255)), null, Shader.TileMode.CLAMP)
        c.drawLine(vx + k * w * 0.02f, horizon, vx + k * w * 0.22f, h, p)
    }
    for (row in 1..10) {
        val f = row / 10f
        val y = horizon + (h - horizon) * f * f
        p.shader = null; p.color = Color.argb((140 * f).toInt(), 255, 43, 214)
        c.drawLine(0f, y, w, y, p)
    }
    val r = Random(9)
    p.reset(0)
    repeat(120) {
        p.color = Color.argb(60 + r.nextInt(150), 230, 220, 255)
        c.drawCircle(r.nextFloat() * w, r.nextFloat() * h * 0.45f, u * (0.5f + r.nextFloat() * 1.4f), p)
    }
    p.reset(Color.argb(22, 0, 0, 0)); p.strokeWidth = u
    var y = 0f
    while (y < h) { c.drawLine(0f, y, w, y, p); y += u * 4 }
    vignette(c, w, h, Color.argb(190, 5, 2, 15), 0.55f, p)
}

/** Ink: rice paper with long fibres, ink washing in from the edges, dry-brush specks. */
private fun ink(c: Canvas, w: Float, h: Float, u: Float, p: Paint) {
    c.drawColor(Color.argb(28, 242, 232, 210))
    val r = Random(17)
    p.reset(0); p.style = Paint.Style.STROKE
    repeat(420) {
        p.color = Color.argb(10 + r.nextInt(18), 40, 30, 20); p.strokeWidth = u * (0.4f + r.nextFloat() * 0.6f)
        val x = r.nextFloat() * w; val y = r.nextFloat() * h; val l = u * (20 + r.nextFloat() * 60); val bend = u * (r.nextFloat() * 16 - 8)
        val path = Path().apply { moveTo(x, y); quadTo(x + l / 2, y + bend, x + l, y + bend / 2) }
        c.drawPath(path, p)
    }
    for (side in 0 until 4) {
        val (x0, y0, x1, y1) = when (side) { 0 -> listOf(0f, 0f, w * 0.07f, 0f); 1 -> listOf(w, 0f, w * 0.93f, 0f)
            2 -> listOf(0f, 0f, 0f, h * 0.05f); else -> listOf(0f, h, 0f, h * 0.95f) }
        p.reset(0); p.shader = LinearGradient(x0, y0, x1, y1, Color.argb(95, 10, 10, 10), 0, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
    }
    grain(c, w, h, 6000, 0x222222, 24, 4, p)
}

/** Blossom: soft pink light in two corners, a flowering branch from the left edge, petals here and there. */
private fun blossom(c: Canvas, w: Float, h: Float, u: Float, p: Paint) {
    p.reset(0); p.shader = RadialGradient(0f, 0f, w * 0.9f, Color.argb(80, 246, 184, 200), 0, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w, h, p)
    p.shader = RadialGradient(w, h, w * 0.9f, Color.argb(70, 246, 184, 200), 0, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w, h, p)
    // The branch.
    val branch = Path().apply { moveTo(-u * 10, h * 0.5f); cubicTo(w * 0.12f, h * 0.46f, w * 0.2f, h * 0.38f, w * 0.3f, h * 0.36f) }
    p.reset(Color.argb(170, 96, 62, 52)); p.style = Paint.Style.STROKE; p.strokeWidth = u * 7; p.strokeCap = Paint.Cap.ROUND
    c.drawPath(branch, p)
    p.strokeWidth = u * 4
    c.drawPath(Path().apply { moveTo(w * 0.14f, h * 0.45f); quadTo(w * 0.18f, h * 0.5f, w * 0.24f, h * 0.52f) }, p)
    val r = Random(7)
    for ((fx, fy) in listOf(0.08f to 0.47f, 0.16f to 0.43f, 0.24f to 0.38f, 0.3f to 0.355f, 0.2f to 0.5f, 0.25f to 0.525f, 0.12f to 0.5f)) {
        flower(c, w * fx, h * fy, u * (14 + r.nextFloat() * 8), r.nextFloat() * 72f, p)
    }
    repeat(26) {
        p.reset(Color.argb(110 + r.nextInt(100), 247, 169, 190))
        val x = r.nextFloat() * w; val y = r.nextFloat() * h; val s = u * (4 + r.nextFloat() * 6)
        c.save(); c.rotate(r.nextFloat() * 360, x, y); c.drawOval(x - s, y - s / 2, x + s, y + s / 2, p); c.restore()
    }
    grain(c, w, h, 3000, 0x8C5A66, 16, 8, p)
}

private fun flower(c: Canvas, x: Float, y: Float, size: Float, turn: Float, p: Paint) {
    for (k in 0 until 5) {
        val a = (turn + k * 72f) * PI.toFloat() / 180f
        p.reset(Color.argb(235, 249, 190, 206))
        c.save(); c.rotate(turn + k * 72f, x, y)
        c.drawOval(x - size * 0.32f, y - size, x + size * 0.32f, y, p)
        c.restore()
        p.reset(Color.argb(60, 220, 120, 150)); c.drawCircle(x + cos(a) * size * 0.4f, y + sin(a) * size * 0.4f, size * 0.12f, p)
    }
    p.reset(Color.argb(255, 255, 214, 120)); c.drawCircle(x, y, size * 0.18f, p)
}

/** Blueprint: a fine and a coarse grid in white, deepening to navy at the edges, registration marks in the corners. */
private fun blueprint(c: Canvas, w: Float, h: Float, u: Float, p: Paint) {
    p.reset(Color.argb(36, 234, 244, 255)); p.strokeWidth = u * 0.8f
    var x = 0f
    while (x < w) { c.drawLine(x, 0f, x, h, p); x += u * 24 }
    var y = 0f
    while (y < h) { c.drawLine(0f, y, w, y, p); y += u * 24 }
    p.reset(Color.argb(70, 234, 244, 255)); p.strokeWidth = u * 1.4f
    x = 0f; while (x < w) { c.drawLine(x, 0f, x, h, p); x += u * 120 }
    y = 0f; while (y < h) { c.drawLine(0f, y, w, y, p); y += u * 120 }
    p.reset(Color.argb(150, 234, 244, 255)); p.style = Paint.Style.STROKE; p.strokeWidth = u * 2
    for ((cx, cy) in listOf(0.08f to 0.3f, 0.92f to 0.3f, 0.08f to 0.7f, 0.92f to 0.7f)) {
        c.drawCircle(w * cx, h * cy, u * 12, p)
        c.drawLine(w * cx - u * 20, h * cy, w * cx + u * 20, h * cy, p); c.drawLine(w * cx, h * cy - u * 20, w * cx, h * cy + u * 20, p)
    }
    vignette(c, w, h, Color.argb(170, 8, 26, 58), 0.55f, p)
}

/** Gold noir: a warm gold sheen over the night map, a soft spotlight and deep black corners. */
private fun gold(c: Canvas, w: Float, h: Float, u: Float, p: Paint) {
    c.drawColor(Color.argb(46, 201, 162, 74))
    p.reset(0); p.shader = RadialGradient(w * 0.5f, h * 0.42f, w * 0.75f, Color.argb(60, 255, 214, 130), 0, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w, h, p)
    grain(c, w, h, 5000, 0xE8C46A, 30, 12, p)
    vignette(c, w, h, Color.argb(220, 0, 0, 0), 0.5f, p)
}
