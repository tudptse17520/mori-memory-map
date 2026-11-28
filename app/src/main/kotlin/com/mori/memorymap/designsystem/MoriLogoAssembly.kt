package com.mori.memorymap.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/*
 * The logo putting itself together (owner request 2026-11-17, after a reference video: the mark's pieces fly in and
 * click together, a light passes over it, thin lines draw out from it and it settles). The owner's M/heart artwork is
 * redrawn here in four vector pieces (the tile, the left arch, the right arch, the heart), animated by time, and at the
 * end the real artwork fades in over them, so the logo at rest is exactly the owner's. Drawing only: no layout or
 * recomposition per frame; the splash's own clock drives it.
 */

/** When each piece moves, in ms from the start of the splash. */
object LogoAssembly {
    const val TILE_AT = 60
    const val TILE_MILLIS = 360
    const val LEFT_AT = 160
    const val RIGHT_AT = 300
    const val ARCH_MILLIS = 560
    const val HEART_AT = 640
    const val HEART_MILLIS = 440
    const val BEAT_AT = 1_080
    const val BEAT_MILLIS = 260
    const val LINES_AT = 860
    const val LINES_MILLIS = 560
    const val ART_AT = 1_120
    const val ART_MILLIS = 260

    /** When the assembly has finished and the real artwork shows alone. */
    val endMillis: Int get() = maxOf(ART_AT + ART_MILLIS, LINES_AT + LINES_MILLIS, BEAT_AT + BEAT_MILLIS)
}

/** Where a piece is: its offset (in logo sizes), turn (degrees), scale and opacity. */
@Immutable
data class PiecePose(val dx: Float = 0f, val dy: Float = 0f, val turn: Float = 0f, val scale: Float = 1f, val alpha: Float = 1f)

/** The logo at one moment of the assembly. */
@Immutable
data class LogoPose(
    val tile: PiecePose,
    val left: PiecePose,
    val right: PiecePose,
    val heart: PiecePose,
    /** 0 → 1: the thin lines drawing out from the logo (then fading). */
    val lines: Float,
    /** How much of the owner's real artwork shows over the pieces. */
    val art: Float,
)

private fun stageOf(elapsed: Float, at: Int, millis: Int) = ((elapsed - at) / millis).coerceIn(0f, 1f)
private fun outCubic(t: Float) = 1f - (1f - t).pow(3)
private fun outBack(t: Float): Float {
    val c = 1.9f
    return 1f + (c + 1f) * (t - 1f).pow(3) + c * (t - 1f).pow(2)
}

/** The assembly at [elapsed] ms. At the end every piece is home and the artwork shows. Pure. */
fun logoPose(elapsed: Float): LogoPose {
    val tile = stageOf(elapsed, LogoAssembly.TILE_AT, LogoAssembly.TILE_MILLIS)
    val left = stageOf(elapsed, LogoAssembly.LEFT_AT, LogoAssembly.ARCH_MILLIS)
    val right = stageOf(elapsed, LogoAssembly.RIGHT_AT, LogoAssembly.ARCH_MILLIS)
    val heart = stageOf(elapsed, LogoAssembly.HEART_AT, LogoAssembly.HEART_MILLIS)
    val beat = stageOf(elapsed, LogoAssembly.BEAT_AT, LogoAssembly.BEAT_MILLIS)
    fun flyIn(t: Float, fromX: Float, fromY: Float, turn: Float): PiecePose {
        val e = outCubic(t)
        return PiecePose((1f - e) * fromX, (1f - e) * fromY, (1f - outBack(t)) * turn, 0.55f + 0.45f * outBack(t), (t * 3f).coerceAtMost(1f))
    }
    val heartScale = (0.2f + 0.8f * outBack(heart)) * (1f + 0.12f * sin(PI.toFloat() * beat))
    return LogoPose(
        tile = PiecePose(scale = 0.6f + 0.4f * outBack(tile), alpha = (tile * 2f).coerceAtMost(1f)),
        left = flyIn(left, -1.25f, 0.95f, -75f),
        right = flyIn(right, 1.25f, -0.95f, 80f),
        heart = PiecePose(dy = (1f - outCubic(heart)) * -1.1f, scale = heartScale, alpha = (heart * 2.5f).coerceAtMost(1f)),
        lines = stageOf(elapsed, LogoAssembly.LINES_AT, LogoAssembly.LINES_MILLIS),
        art = outCubic(stageOf(elapsed, LogoAssembly.ART_AT, LogoAssembly.ART_MILLIS)),
    )
}

/** The colours of one edition of the logo: sapphire, or gold with Mori+. */
private class LogoInk(val tileTop: Color, val tileBottom: Color, val glass: Color, val glassEdge: Color, val heart: Color, val line: Color)

private val Sapphire = LogoInk(Color(0xFF9AAEF9), Color(0xFF2645CF), Color(0xFFF2F4FF), Color(0xFFC9D2FF), Color(0xFFF6CFE0), Color(0xFFB9C7FF))
private val Gold = LogoInk(Color(0xFFF8DD8E), Color(0xFFB7801F), Color(0xFFFFF8E8), Color(0xFFF1D9A0), Color(0xFFF7D3C9), Color(0xFFF3D38A))

/**
 * Draws the logo pieces at [pose] into this scope's square (the 80 dp slot), with lines reaching [reach] logo sizes
 * outward. [plus]: the gold edition. The real artwork is drawn by the caller over this, at [LogoPose.art].
 */
fun DrawScope.drawLogoAssembly(pose: LogoPose, plus: Boolean, reach: Float = 1.6f) {
    val ink = if (plus) Gold else Sapphire
    val s = size.minDimension
    val c = Offset(size.width / 2f, size.height / 2f)
    val radius = CornerRadius(s * 0.3f)
    // The thin lines: four strokes drawn outward from the corners along the diagonals, then fading (behind the tile).
    if (pose.lines > 0f && pose.lines < 1f) {
        val grow = outCubic((pose.lines * 1.6f).coerceAtMost(1f))
        val fade = 1f - ((pose.lines - 0.55f) / 0.45f).coerceIn(0f, 1f)
        for (k in 0 until 4) {
            val dirX = if (k % 2 == 0) 1f else -1f
            val dirY = if (k < 2) 1f else -1f
            val from = c + Offset(dirX * s * 0.42f, dirY * s * 0.42f)
            val to = from + Offset(dirX * s * reach * grow * 0.7f, dirY * s * reach * grow * 0.7f)
            drawLine(ink.line, from, to, s * 0.012f, StrokeCap.Round, alpha = 0.85f * fade)
        }
        // A plane of light sweeping diagonally behind the tile, as in a glass reveal.
        val band = s * 0.5f
        val pos = -s + (s * 3f) * pose.lines
        drawRect(Brush.linearGradient(listOf(Color.Transparent, ink.line.copy(alpha = 0.22f * fade), Color.Transparent),
            Offset(pos - band, 0f), Offset(pos + band, s)), Offset(-s * reach, -s * reach), Size(s * (1 + 2 * reach), s * (1 + 2 * reach)))
    }
    // The tile.
    val t = pose.tile
    if (t.alpha > 0f) scale(t.scale, pivot = c) {
        drawRoundRect(Brush.linearGradient(listOf(ink.tileTop, ink.tileBottom), Offset(0f, 0f), Offset(s, s)),
            cornerRadius = radius, alpha = t.alpha)
        // Two soft streaks of light across it, like the artwork's.
        drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), Offset(0f, 0f), Offset(s * 0.6f, s * 0.6f)),
            cornerRadius = radius, alpha = t.alpha)
    }
    val stroke = s * 0.17f
    piece(pose.left, s, c) { archPath(s, left = true).let { p -> glassStroke(p, stroke, ink) } }
    piece(pose.right, s, c) { archPath(s, left = false).let { p -> glassStroke(p, stroke, ink) } }
    piece(pose.heart, s, c) {
        val p = heartPath(s)
        drawPath(p, Brush.verticalGradient(listOf(Color.White, ink.heart), s * 0.4f, s * 0.75f))
        drawPath(p, ink.glassEdge, style = Stroke(s * 0.012f))
        clipPath(p) { drawCircle(Color(0x33FF6F8E), s * 0.07f, Offset(s * 0.5f, s * 0.56f)) }
    }
}

private inline fun DrawScope.piece(p: PiecePose, s: Float, c: Offset, crossinline draw: DrawScope.() -> Unit) {
    if (p.alpha <= 0f) return
    translate(p.dx * s, p.dy * s) {
        rotate(p.turn, c) {
            scale(p.scale, pivot = c) {
                drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset(-s, -s), Size(s * 3, s * 3)),
                    androidx.compose.ui.graphics.Paint().apply { alpha = p.alpha })
                draw()
                drawContext.canvas.restore()
            }
        }
    }
}

/** A glass arch: a thick rounded stroke, a soft body, a bright rim. */
private fun DrawScope.glassStroke(path: Path, width: Float, ink: LogoInk) {
    val s = size.minDimension
    drawPath(path, Color(0x33000000), style = Stroke(width * 1.04f, cap = StrokeCap.Round))
    drawPath(path, Brush.verticalGradient(listOf(ink.glass, ink.glassEdge), s * 0.25f, s * 0.75f), style = Stroke(width, cap = StrokeCap.Round))
    drawPath(path, Color.White.copy(alpha = 0.55f), style = Stroke(width * 0.18f, cap = StrokeCap.Round))
}

/** The M's arches, in the artwork's proportions: each rises from its foot, rounds over and comes down to the middle. */
private fun archPath(s: Float, left: Boolean) = Path().apply {
    if (left) {
        moveTo(s * 0.21f, s * 0.62f)
        cubicTo(s * 0.21f, s * 0.20f, s * 0.43f, s * 0.22f, s * 0.48f, s * 0.50f)
    } else {
        moveTo(s * 0.52f, s * 0.47f)
        cubicTo(s * 0.57f, s * 0.21f, s * 0.80f, s * 0.21f, s * 0.79f, s * 0.62f)
    }
}

private fun heartPath(s: Float) = Path().apply {
    val cx = s * 0.5f
    val top = s * 0.47f
    val w = s * 0.22f
    moveTo(cx, s * 0.68f)
    cubicTo(cx - w * 1.1f, top + w * 0.45f, cx - w * 0.85f, top - w * 0.55f, cx, top + w * 0.05f)
    cubicTo(cx + w * 0.85f, top - w * 0.55f, cx + w * 1.1f, top + w * 0.45f, cx, s * 0.68f)
    close()
}
