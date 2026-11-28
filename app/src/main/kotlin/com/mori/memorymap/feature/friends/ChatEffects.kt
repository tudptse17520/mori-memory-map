package com.mori.memorymap.feature.friends

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.mori.memorymap.designsystem.animatorScale
import kotlin.math.sin

/** How long a word effect rains, and how long a theme's motif drifts after the chat opens (then nothing is drawn). */
const val WORD_EFFECT_SECONDS = 2.8f
const val THEME_DRIFT_SECONDS = 6f

/**
 * Particle [index] of a fall [t] seconds in over [w] × [h]: where it is, its scale and alpha; null when not on screen.
 * [count] particles start one after another across [spread] seconds and each falls for [life] seconds. Pure.
 */
fun fallingParticle(index: Int, count: Int, t: Float, w: Float, h: Float, spread: Float, life: Float): Triple<Offset, Float, Float>? {
    val start = index * spread / count
    val p = (t - start) / life
    if (p < 0f || p > 1f) return null
    val lane = (index * 0.618034f) % 1f
    val x = lane * w + sin(t * 2.2f + index * 1.7f) * w * 0.04f
    val y = -0.08f * h + p * h * 1.12f
    val size = 0.75f + ((index * 0.371f) % 1f) * 0.6f
    val alpha = when { p < 0.1f -> p / 0.1f; p > 0.85f -> (1f - p) / 0.15f; else -> 1f }
    return Triple(Offset(x, y), size, alpha)
}

/**
 * A word effect (owner 2026-11-16): the effect's emoji, or the person's own small image, rains over the chat for
 * [WORD_EFFECT_SECONDS]. Drawn in the draw phase only and then gone; with system animations off it does not play. A new
 * [serial] starts another.
 */
@Composable
internal fun WordRain(effect: WordEffect?, serial: Int, modifier: Modifier) {
    if (effect == null || animatorScale() == 0f) return
    key(serial) {
        var seconds by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            val start = withFrameMillis { it }
            while (seconds < WORD_EFFECT_SECONDS) withFrameMillis { now -> seconds = (now - start) / 1000f }
        }
        val measurer = rememberTextMeasurer(cacheSize = 2)
        val glyph = remember(effect.emoji) { effect.emoji?.let { measurer.measure(it, TextStyle(fontSize = 34.sp)) } }
        val image = remember(effect.icon) {
            effect.icon?.let { bytes -> runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull() }
        }
        Canvas(modifier.clearAndSetSemantics { }) {
            if (seconds >= WORD_EFFECT_SECONDS) return@Canvas
            val side = 44.sp.toPx()
            for (i in 0 until 24) {
                val (at, s, alpha) = fallingParticle(i, 24, seconds, size.width, size.height, 1.2f, 1.6f) ?: continue
                scale(s, at) {
                    rotate(sin(seconds * 3f + i) * 18f, at) {
                        if (image != null) drawImage(image, dstOffset = IntOffset((at.x - side / 2).toInt(), (at.y - side / 2).toInt()),
                            dstSize = IntSize(side.toInt(), side.toInt()), alpha = alpha)
                        else if (glyph != null) drawText(glyph, topLeft = Offset(at.x - glyph.size.width / 2f, at.y - glyph.size.height / 2f),
                            alpha = alpha)
                    }
                }
            }
        }
    }
}

/**
 * A theme's motif (snowflakes, lanterns, petals…) drifting down slowly for [THEME_DRIFT_SECONDS] when the chat opens or
 * the theme changes, faint behind the messages; then the screen rests (smoothness first: no endless animation).
 */
@Composable
internal fun ThemeDrift(theme: ChatTheme, modifier: Modifier) {
    val motif = theme.motif ?: return
    if (animatorScale() == 0f) return
    key(theme.id) {
        var seconds by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            val start = withFrameMillis { it }
            while (seconds < THEME_DRIFT_SECONDS) withFrameMillis { now -> seconds = (now - start) / 1000f }
        }
        val measurer = rememberTextMeasurer(cacheSize = 1)
        val glyph = remember(motif) { measurer.measure(motif, TextStyle(fontSize = 22.sp)) }
        Canvas(modifier.clearAndSetSemantics { }) {
            if (seconds >= THEME_DRIFT_SECONDS) return@Canvas
            for (i in 0 until 14) {
                val (at, s, alpha) = fallingParticle(i, 14, seconds, size.width, size.height, 2.5f, 3.4f) ?: continue
                scale(s, at) {
                    drawText(glyph, topLeft = Offset(at.x - glyph.size.width / 2f, at.y - glyph.size.height / 2f), alpha = alpha * 0.55f)
                }
            }
        }
    }
}
