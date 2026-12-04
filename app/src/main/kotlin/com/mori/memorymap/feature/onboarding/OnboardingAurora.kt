package com.mori.memorymap.feature.onboarding

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.mori.memorymap.designsystem.MoriPalette
import com.mori.memorymap.designsystem.animatorScale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The first background of the app (owner 2026-12-03: "nền khác đẹp hơn, sáng hơn, nịnh mắt hơn, có chuyển động"): a bright
 * aurora — a soft dawn gradient with five large glows (peach, rose, lavender, sky, mint) that drift and breathe, and a
 * few faint sparkles. The motion runs for [AURORA_SECONDS], slowing to a stop, then the screen rests; drawn in the draw
 * phase only (no recomposition), and still when system animations are off.
 */
internal const val AURORA_SECONDS = 14f

private class Glow(val color: Color, val x: Float, val y: Float, val r: Float, val ax: Float, val ay: Float, val speed: Float, val phase: Float)

private val lightGlows = listOf(
    Glow(Color(255, 186, 150), .12f, .14f, .62f, .10f, .06f, .42f, 0f),
    Glow(Color(255, 150, 196), .92f, .22f, .55f, .07f, .09f, .35f, 1.7f),
    Glow(Color(168, 150, 255), .80f, .78f, .66f, .09f, .07f, .30f, 3.1f),
    Glow(Color(130, 196, 255), .08f, .86f, .58f, .08f, .08f, .38f, 4.4f),
    Glow(Color(140, 228, 205), .50f, .52f, .40f, .14f, .10f, .26f, 2.2f),
)
private val plusGlows = listOf(
    Glow(Color(255, 214, 140), .12f, .14f, .62f, .10f, .06f, .42f, 0f),
    Glow(Color(255, 180, 120), .92f, .22f, .55f, .07f, .09f, .35f, 1.7f),
    Glow(Color(232, 176, 74), .80f, .78f, .66f, .09f, .07f, .30f, 3.1f),
    Glow(Color(255, 226, 180), .08f, .86f, .58f, .08f, .08f, .38f, 4.4f),
    Glow(Color(255, 240, 200), .50f, .52f, .40f, .14f, .10f, .26f, 2.2f),
)

/** Eased time: the drift starts gently quick and slows to a stop at [AURORA_SECONDS]. Pure. */
internal fun auroraTime(seconds: Float): Float {
    val x = (seconds / AURORA_SECONDS).coerceIn(0f, 1f)
    return AURORA_SECONDS * (1f - (1f - x) * (1f - x)) * .5f
}

/** The animated aurora; [animate] false draws the same picture still (e.g. under glass that would redraw each frame). */
internal fun Modifier.auroraBackground(animate: Boolean = true): Modifier = composed {
    val moving = animate && animatorScale() != 0f
    var seconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (seconds < AURORA_SECONDS) withFrameMillis { now -> seconds = (now - start) / 1000f }
    }
    drawBehind { drawAurora(auroraTime(seconds)) }
}

private fun DrawScope.drawAurora(t: Float) {
    val dark = MoriPalette.dark
    val top = if (dark) Color(0xFF1B1838) else Color(0xFFFFF6F1)
    val bottom = if (dark) Color(0xFF211C40) else Color(0xFFF2F0FF)
    drawRect(Brush.verticalGradient(listOf(top, bottom)))
    val glows = if (MoriPalette.plus) plusGlows else lightGlows
    val strength = if (dark) .42f else .62f
    val span = max(size.width, size.height)
    for (g in glows) {
        val a = t * g.speed + g.phase
        val center = Offset((g.x + sin(a) * g.ax) * size.width, (g.y + cos(a * .8f) * g.ay) * size.height)
        val radius = span * g.r * (1f + .06f * sin(a * 1.3f))
        drawCircle(Brush.radialGradient(listOf(g.color.copy(alpha = strength), g.color.copy(alpha = strength * .35f), g.color.copy(alpha = 0f)),
            center = center, radius = radius), radius = radius, center = center)
    }
    // A soft light veil across the middle keeps text readable on the brighter glows.
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, (if (dark) Color(0xFF1B1838) else Color.White).copy(alpha = .22f), Color.Transparent)))
    // A few faint sparkles that twinkle while the aurora moves.
    val sparkle = if (dark) Color.White else Color(0xFFFFFFFF)
    for (i in 0 until 14) {
        val px = ((i * 0.618034f) % 1f) * size.width
        val py = ((i * 0.3819f + .07f) % 1f) * size.height - (t * 6f * (1 + i % 3))
        val y = ((py % size.height) + size.height) % size.height
        val twinkle = .25f + .35f * (.5f + .5f * sin(t * 2.4f + i * 1.9f))
        drawCircle(sparkle.copy(alpha = twinkle * (if (dark) .55f else .85f)), radius = min(size.width, size.height) * (.0035f + (i % 3) * .0012f),
            center = Offset(px, y))
    }
}
