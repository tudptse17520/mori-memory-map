package com.mori.memorymap.feature.plus

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal val CapsuleGold = Brush.linearGradient(listOf(Color(0xFFFFF1C2), Color(0xFFE2A93B), Color(0xFFFFE7A0), Color(0xFFB7791F)))
internal val CapsuleNight = Brush.verticalGradient(listOf(Color(0xFF241A4A), Color(0xFF120D2A), Color(0xFF07050F)))
private val WaxRed = Color(0xFFB3201B)
private val LightInside = Color(0xFFFFD58A)

/**
 * The time capsule, drawn (no image): a glass pill with a gold band, a red wax seal, and light inside that turns while
 * [swirl] advances (seconds; a still capsule keeps one value). [glow] 0…1 brightens it, [lid] 0…1 lowers the upper half
 * into place (sealing), [seal] 0…1 stamps the wax, [crack] 0…1 spreads cracks over the glass (opening). Centred in the
 * drawing area, [height] tall.
 */
internal fun DrawScope.drawCapsule(height: Float, swirl: Float = 0f, glow: Float = 0.4f, lid: Float = 1f, seal: Float = 1f,
    crack: Float = 0f, centre: Offset = Offset(size.width / 2, size.height / 2)) {
    val w = height * 0.46f
    val top = centre.y - height / 2
    val left = centre.x - w / 2
    val radius = CornerRadius(w / 2)
    // Halo.
    drawCircle(Brush.radialGradient(listOf(LightInside.copy(alpha = 0.18f + 0.45f * glow), Color.Transparent), centre, height * 0.75f),
        height * 0.75f, centre)
    val bodyTop = top + height * 0.38f
    val lidOffset = (1f - lid) * -height * 0.5f
    // Lower half.
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f)), bodyTop, top + height),
        Offset(left, bodyTop), Size(w, height * 0.62f), radius)
    // The light inside: a warm core and motes turning around it.
    val inner = Offset(centre.x, centre.y + height * 0.08f)
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f + 0.4f * glow), LightInside.copy(alpha = 0.7f), Color.Transparent),
        inner, w * 0.55f), w * 0.55f, inner)
    val r = Random(5)
    repeat(14) { i ->
        val a = swirl * (0.8f + i * 0.05f) + i * 2.4f
        val d = w * (0.12f + r.nextFloat() * 0.26f)
        val p = Offset(inner.x + cos(a) * d, inner.y + sin(a) * d * 1.6f)
        drawCircle(Color.White.copy(alpha = 0.35f + 0.5f * r.nextFloat()), w * (0.015f + r.nextFloat() * 0.02f), p)
    }
    // Upper half (the lid), lowered into place while sealing; once closed, the glass reads as one piece.
    val lidTop = top + lidOffset
    if (lid >= 1f) {
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f)), top, top + height * 0.45f),
            Offset(left, top), Size(w, height * 0.45f), CornerRadius(w / 2, w / 2))
    } else {
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f)), lidTop, lidTop + height * 0.5f),
            Offset(left, lidTop), Size(w, height * 0.5f), radius)
    }
    // Glass edge: one piece once closed, two halves while the lid comes down.
    if (lid >= 1f) {
        drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(left, top), Size(w, height), radius, style = Stroke(w * 0.025f))
    } else {
        drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(left, lidTop), Size(w, height * 0.5f), radius, style = Stroke(w * 0.025f))
        drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(left, bodyTop), Size(w, height * 0.62f), radius, style = Stroke(w * 0.025f))
    }
    drawRoundRect(Color.White.copy(alpha = 0.5f), Offset(left + w * 0.16f, top + height * 0.1f + lidOffset), Size(w * 0.08f, height * 0.3f),
        CornerRadius(w * 0.04f))
    // The gold band where the halves meet.
    val bandY = top + height * 0.4f + lidOffset * 0.2f
    drawRoundRect(CapsuleGold, Offset(left - w * 0.03f, bandY), Size(w * 1.06f, height * 0.07f), CornerRadius(w * 0.03f))
    for (k in 0 until 3) drawCircle(Color(0xFF8A5A10).copy(alpha = 0.6f), w * 0.02f,
        Offset(left + w * (0.2f + k * 0.3f), bandY + height * 0.035f))
    // Wax seal, stamped in: it falls from above and spreads.
    if (seal > 0f) {
        val s = (if (seal < 0.6f) 2.2f - seal / 0.6f * 1.2f else 1f + 0.12f * sin((seal - 0.6f) / 0.4f * PI.toFloat())) * w * 0.2f
        val c = Offset(centre.x, bandY + height * 0.035f)
        val alpha = (seal * 2f).coerceAtMost(1f)
        val edge = Path().apply {
            for (k in 0..16) {
                val a = k / 16f * 2 * PI.toFloat()
                val rr = s * (1f + 0.08f * sin(a * 5f))
                if (k == 0) moveTo(c.x + cos(a) * rr, c.y + sin(a) * rr) else lineTo(c.x + cos(a) * rr, c.y + sin(a) * rr)
            }
            close()
        }
        drawPath(edge, WaxRed.copy(alpha = alpha))
        drawCircle(Color(0xFF7E1410).copy(alpha = alpha), s * 0.7f, c, style = Stroke(s * 0.08f))
        // An embossed M.
        val m = Path().apply {
            moveTo(c.x - s * 0.36f, c.y + s * 0.3f); lineTo(c.x - s * 0.36f, c.y - s * 0.3f); lineTo(c.x, c.y + s * 0.06f)
            lineTo(c.x + s * 0.36f, c.y - s * 0.3f); lineTo(c.x + s * 0.36f, c.y + s * 0.3f)
        }
        drawPath(m, Color(0xFFF2B0A8).copy(alpha = 0.75f * alpha), style = Stroke(s * 0.12f))
    }
    // Cracks over the glass while it opens.
    if (crack > 0f) {
        val body = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(left, top, left + w, top + height, radius))
        }
        clipPath(body) {
            val cr = Random(13)
            repeat(7) { i ->
                var p = Offset(centre.x + (cr.nextFloat() - 0.5f) * w * 0.3f, centre.y + (cr.nextFloat() - 0.5f) * height * 0.2f)
                val a0 = i / 7f * 2 * PI.toFloat()
                val steps = (6 * crack).toInt().coerceAtLeast(1)
                repeat(steps) {
                    val a = a0 + (cr.nextFloat() - 0.5f) * 0.9f
                    val next = Offset(p.x + cos(a) * w * 0.12f, p.y + sin(a) * height * 0.07f)
                    drawLine(Color.White.copy(alpha = 0.9f), p, next, w * 0.012f)
                    drawLine(LightInside.copy(alpha = 0.6f), p, next, w * 0.04f)
                    p = next
                }
            }
        }
    }
}

/** Light shards flying out when the capsule bursts ([burst] 0…1). */
internal fun DrawScope.drawShards(burst: Float, centre: Offset, reach: Float) {
    if (burst <= 0f || burst >= 1f) return
    drawCircle(Color.White.copy(alpha = (1f - burst) * 0.85f), reach * (0.2f + burst * 0.9f), centre, style = Stroke(reach * 0.05f * (1f - burst)))
    val r = Random(21)
    repeat(12) { i ->
        val a = i / 12f * 2 * PI.toFloat() + r.nextFloat() * 0.4f
        val d = reach * (0.15f + burst * (0.6f + r.nextFloat() * 0.5f))
        val p = Offset(centre.x + cos(a) * d, centre.y + sin(a) * d)
        rotate(burst * 360f * (if (i % 2 == 0) 1 else -1), p) {
            drawRect(Color.White.copy(alpha = (1f - burst) * 0.8f), Offset(p.x - reach * 0.02f, p.y - reach * 0.035f),
                Size(reach * 0.04f, reach * 0.07f))
        }
    }
}
