package com.mori.memorymap.feature.map

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.mori.memorymap.designsystem.animatorScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** How much smaller than the screen a texture is painted (it is soft by nature; half the pixels, a quarter the memory). */
private const val TEXTURE_SCALE = 0.5f

/**
 * The art style over the map (Mori+). Its texture is painted once off the main thread ([paintArtTexture]) and its
 * crisp details (compass, seal, Art Deco frame) are vectors; an idle map draws nothing more. A new style is revealed in
 * a circle growing from [origin] (fractions of the size: the card the user touched), the circle filled straight from
 * the texture (no clipping), with a light ring at its edge, while the previous texture fades. [onShown] tells when a
 * style starts showing (its texture is ready), so the map's own colours change with it. At most two textures are kept
 * in memory. Blossom lets a few petals fall once.
 */
@Composable
internal fun MapArtOverlay(art: MapArt, modifier: Modifier, origin: Offset = Offset(0.5f, 0.85f),
    onShown: (MapArt) -> Unit = {}) {
    BoxWithConstraints(modifier.clearAndSetSemantics { }) {
        val density = LocalDensity.current
        val textureSize = with(density) { IntSize((maxWidth.toPx() * TEXTURE_SCALE).toInt(), (maxHeight.toPx() * TEXTURE_SCALE).toInt()) }
        val moving = animatorScale() != 0f
        val cache = remember(textureSize) { LinkedHashMap<ArtTexture, ArtImage?>() }
        // Bumped when a texture is ready: the canvas reads it, so it draws the new texture once.
        var painted by remember { mutableIntStateOf(0) }
        var shown by remember { mutableStateOf(art) }
        var leaving by remember { mutableStateOf<MapArt?>(null) }
        val reveal = remember { Animatable(1f) }
        val petals = remember { Animatable(1f) }
        val measurer = rememberTextMeasurer()
        val announce by rememberUpdatedState(onShown)
        val customSpec by CustomArt.spec.collectAsState()
        LaunchedEffect(art, textureSize, if (art == MapArt.Custom) customSpec.texture else null) {
            if (art.texture !in cache) {
                cache[art.texture] = withContext(Dispatchers.Default) {
                    paintArtTexture(art.texture, textureSize.width, textureSize.height)?.let { ArtImage(it, 1f / TEXTURE_SCALE) }
                }
            }
            painted++
            // Keep only what is on screen: the style shown and the one being left.
            cache.keys.retainAll(setOf(art.texture, shown.texture))
            announce(art)
            if (art == shown) return@LaunchedEffect
            leaving = shown
            shown = art
            if (moving) {
                reveal.snapTo(0f)
                reveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
                if (art == MapArt.Blossom) { petals.snapTo(0f); petals.animateTo(1f, tween(2600, easing = LinearEasing)) }
            } else reveal.snapTo(1f)
            leaving = null
            cache.keys.retainAll(setOf(art.texture))
        }
        Canvas(Modifier.matchParentSize()) {
            painted
            val t = reveal.value
            val outgoing = leaving
            if (outgoing == null || t >= 1f) {
                drawArt(shown, cache[shown.texture], 1f, measurer)
            } else {
                drawArt(outgoing, cache[outgoing.texture], 1f - t, measurer)
                val centre = Offset(size.width * origin.x, size.height * origin.y)
                val radius = (hypot(size.width, size.height) * t).coerceAtLeast(1f)
                cache[shown.texture]?.let { drawCircle(it.brush, radius, centre) }
                drawDetails(shown, t, measurer)
                drawCircle(Brush.radialGradient(0.86f to Color.Transparent, 0.97f to shown.swatch.last().copy(alpha = 0.55f * (1f - t)),
                    1f to Color.Transparent, center = centre, radius = radius), radius, centre)
            }
            val p = petals.value
            if (p < 1f && shown == MapArt.Blossom) fallingPetals(p)
        }
    }
}

/** A painted texture and the brush that lays it at screen size (it was painted smaller). */
private class ArtImage(bitmap: Bitmap, scale: Float) {
    val image: ImageBitmap = bitmap.asImageBitmap()
    val brush = ShaderBrush(BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(Matrix().apply { setScale(scale, scale) })
    })
}

private fun DrawScope.drawArt(art: MapArt, texture: ArtImage?, alpha: Float, measurer: TextMeasurer) {
    if (art.texture == ArtTexture.None || alpha <= 0f) return
    texture?.let {
        drawImage(it.image, dstSize = IntSize(size.width.toInt(), size.height.toInt()), alpha = alpha,
            filterQuality = FilterQuality.Low)
    }
    drawDetails(art, alpha, measurer)
}

/** The crisp details of a style, at [alpha]. */
private fun DrawScope.drawDetails(art: MapArt, alpha: Float, measurer: TextMeasurer) {
    when (art.texture) {
        ArtTexture.Paper -> compass(Offset(size.width * 0.17f, size.height * 0.63f), 30.sp.toPx(), Color(0xFF6B4A22).copy(alpha = alpha))
        ArtTexture.Ink -> if (alpha > 0.3f) seal(Offset(size.width * 0.075f, size.height * 0.46f), 17.sp.toPx(), measurer)
        ArtTexture.Gold -> decoFrame(Color(0xFFE8C46A).copy(alpha = alpha))
        else -> Unit
    }
}

/** A compass rose: eight points, a ring, north in the darker ink. */
private fun DrawScope.compass(c: Offset, r: Float, ink: Color) {
    drawCircle(ink.copy(alpha = 0.35f), r * 0.78f, c, style = Stroke(r * 0.04f))
    drawCircle(ink.copy(alpha = 0.25f), r * 0.66f, c, style = Stroke(r * 0.02f))
    for (k in 0 until 8) {
        val a = k * PI.toFloat() / 4 - PI.toFloat() / 2
        val long = if (k % 2 == 0) r else r * 0.55f
        val side = r * 0.13f
        val tip = Offset(c.x + cos(a) * long, c.y + sin(a) * long)
        val left = Offset(c.x + cos(a - PI.toFloat() / 2) * side, c.y + sin(a - PI.toFloat() / 2) * side)
        val right = Offset(c.x + cos(a + PI.toFloat() / 2) * side, c.y + sin(a + PI.toFloat() / 2) * side)
        drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(left.x, left.y); lineTo(c.x, c.y); close() },
            ink.copy(alpha = if (k == 0) 0.75f else 0.45f))
        drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(right.x, right.y); lineTo(c.x, c.y); close() },
            ink.copy(alpha = if (k == 0) 0.45f else 0.22f))
    }
    drawCircle(ink.copy(alpha = 0.6f), r * 0.06f, c)
}

/** A red seal with 森 ("mori", forest), slightly uneven like a stamp pressed by hand. */
private fun DrawScope.seal(c: Offset, r: Float, measurer: TextMeasurer) {
    val red = Color(0xFFB8261E)
    rotate(-4f, c) {
        drawRoundRect(red.copy(alpha = 0.85f), Offset(c.x - r, c.y - r), Size(r * 2, r * 2),
            androidx.compose.ui.geometry.CornerRadius(r * 0.18f))
        drawRoundRect(Color(0xFFF4ECDD).copy(alpha = 0.9f), Offset(c.x - r * 0.84f, c.y - r * 0.84f), Size(r * 1.68f, r * 1.68f),
            androidx.compose.ui.geometry.CornerRadius(r * 0.12f), style = Stroke(r * 0.06f))
        val text = measurer.measure("森", TextStyle(color = Color(0xFFF4ECDD), fontSize = (r * 1.15f / density).sp, fontWeight = FontWeight.Black))
        drawText(text, topLeft = Offset(c.x - text.size.width / 2f, c.y - text.size.height / 2f))
    }
}

/** An Art Deco frame: a double gold line inset from the edges with stepped fans in the corners. */
private fun DrawScope.decoFrame(gold: Color) {
    val inset = 14f * density
    val gap = 5f * density
    drawRect(gold.copy(alpha = 0.55f), Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2), style = Stroke(1.4f * density))
    drawRect(gold.copy(alpha = 0.3f), Offset(inset + gap, inset + gap), Size(size.width - (inset + gap) * 2, size.height - (inset + gap) * 2),
        style = Stroke(0.8f * density))
    for ((x, y, sx, sy) in listOf(listOf(0f, 0f, 1f, 1f), listOf(1f, 0f, -1f, 1f), listOf(0f, 1f, 1f, -1f), listOf(1f, 1f, -1f, -1f))) {
        val cx = x * size.width + sx * inset
        val cy = y * size.height + sy * inset
        for (k in 1..3) {
            val r = k * 12f * density
            drawArc(gold.copy(alpha = 0.6f - k * 0.12f), if (sx > 0 && sy > 0) 0f else if (sx < 0 && sy > 0) 90f else if (sx < 0) 180f else 270f,
                90f, false, Offset(cx - r, cy - r), Size(r * 2, r * 2), style = Stroke(1.2f * density))
        }
    }
}

/** Petals drifting down across the map for [p] 0…1 of their fall (Blossom, once when chosen). */
private fun DrawScope.fallingPetals(p: Float) {
    val r = Random(31)
    repeat(16) { i ->
        val startX = r.nextFloat() * size.width
        val delay = r.nextFloat() * 0.35f
        val life = ((p - delay) / (1f - delay)).coerceIn(0f, 1f)
        if (life <= 0f || life >= 1f) return@repeat
        val x = startX + sin(life * 7f + i) * size.width * 0.06f + life * size.width * 0.12f
        val y = -20f + life * size.height * 1.05f
        val s = (5f + r.nextFloat() * 5f) * density
        rotate(life * 540f + i * 30f, Offset(x, y)) {
            drawOval(Color(0xFFF7A9BE).copy(alpha = 0.85f * (1f - life * 0.6f)), Offset(x - s, y - s / 2), Size(s * 2, s))
        }
    }
}

/** A miniature map in an art style (the picker's cards): its own land, water and roads under the style's texture. */
internal fun paintArtSwatch(art: MapArt, width: Int, height: Int): ImageBitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bitmap)
    val (land, water, road) = art.swatch
    val w = width.toFloat()
    val h = height.toFloat()
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    fun argb(color: Color) = android.graphics.Color.argb((color.alpha * 255).toInt(), (color.red * 255).toInt(),
        (color.green * 255).toInt(), (color.blue * 255).toInt())
    c.drawColor(argb(land))
    paint.color = argb(road.copy(alpha = 0.18f)); c.drawCircle(w * 0.74f, h * 0.28f, w * 0.2f, paint)
    paint.style = android.graphics.Paint.Style.STROKE; paint.strokeCap = android.graphics.Paint.Cap.ROUND
    paint.color = argb(water); paint.strokeWidth = h * 0.09f
    c.drawPath(android.graphics.Path().apply { moveTo(-8f, h * 0.72f); cubicTo(w * 0.3f, h * 0.55f, w * 0.55f, h * 0.95f, w + 8f, h * 0.62f) }, paint)
    paint.color = argb(road); paint.strokeWidth = h * 0.028f
    c.drawLine(w * 0.15f, 0f, w * 0.42f, h, paint); c.drawLine(0f, h * 0.34f, w, h * 0.2f, paint)
    paint.strokeWidth = h * 0.016f; c.drawLine(w * 0.62f, 0f, w * 0.86f, h, paint); c.drawLine(0f, h * 0.5f, w, h * 0.44f, paint)
    paintArtTexture(art.texture, width, height)?.let { c.drawBitmap(it, 0f, 0f, null); it.recycle() }
    return bitmap.asImageBitmap()
}
