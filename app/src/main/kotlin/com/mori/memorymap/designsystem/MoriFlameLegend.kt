package com.mori.memorymap.designsystem

import androidx.annotation.StringRes
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.mori.memorymap.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * "Lửa huyền thoại" (Mori+, owner request 2026-11-12): flames with a shape and motion of their own, not only a colour.
 * Each opens when the best photo streak reaches [unlockDays]. [palette] replaces the milestone colours; the drawing
 * around the flame ([drawLegendBehind], [drawLegendFront]) follows the same shared beat as the flame, so it costs no
 * extra timer and stands still with system animations off.
 */
enum class FlameLegend(val unlockDays: Int, @StringRes val label: Int, @StringRes val body: Int, val palette: FlamePalette?) {
    None(0, R.string.legend_none, R.string.legend_none_body, null),
    Phoenix(7, R.string.legend_phoenix, R.string.legend_phoenix_body, FlamePalette(Color(0xFFFFE7A0), Color(0xFFFF7A2E),
        Color(0xFFD6182F), Color(0xFFFFF6D8), Color(0xFFFFB347), Color(0xFFFFC870), Color(0xFFFF6A2E))),
    Frost(14, R.string.legend_frost, R.string.legend_frost_body, FlamePalette(Color(0xFFF0FBFF), Color(0xFF7FD8FF),
        Color(0xFF2D7DF0), Color(0xFFFFFFFF), Color(0xFFC6F0FF), Color(0xFFE6FAFF), Color(0xFF6CCBFF))),
    Galaxy(30, R.string.legend_galaxy, R.string.legend_galaxy_body, FlamePalette(Color(0xFFFFD8FF), Color(0xFF9B5CFF),
        Color(0xFF2B1B8F), Color(0xFFFFFFFF), Color(0xFFD9C2FF), Color(0xFFFFFFFF), Color(0xFF8A5CFF))),
    Crown(60, R.string.legend_crown, R.string.legend_crown_body, FlamePalette(Color(0xFFFFFBE0), Color(0xFFFFD84A),
        Color(0xFFE08A00), Color(0xFFFFFFFF), Color(0xFFFFEFA6), Color(0xFFFFF4B0), Color(0xFFFFCF3A))),
    Aurora(100, R.string.legend_aurora, R.string.legend_aurora_body, FlamePalette(Color(0xFFD2FFE9), Color(0xFF3EE6B0),
        Color(0xFF0FA3A3), Color(0xFFF2FFFA), Color(0xFFA8F5DA), Color(0xFFC9FFEA), Color(0xFF36D9A8), hueOffset = 140f));

    /** Days still to go from a best streak of [best] (0 when open). Pure. */
    fun daysLeft(best: Int): Int = (unlockDays - best).coerceAtLeast(0)

    companion object {
        fun of(name: String?): FlameLegend = entries.firstOrNull { it.name == name } ?: None
    }
}

/** The legend the user's flames wear (provided by the app host once it is unlocked); None: the milestone colours. */
val LocalFlameLegend = compositionLocalOf { FlameLegend.None }

/** What a legend draws behind its flame at beat [t] (seconds). Small flames (a badge) keep only the essentials. */
internal fun DrawScope.drawLegendBehind(legend: FlameLegend, t: Float, c: FlamePalette, small: Boolean) {
    val w = size.width
    val h = size.height
    when (legend) {
        FlameLegend.Phoenix -> {
            // Two wings of flame that beat slowly on each side of the base.
            val beat = sin(t * 3.4f) * 14f
            for (side in listOf(-1f, 1f)) {
                withTransform({ rotate(side * (18f + beat), Offset(w / 2 + side * w * 0.12f, h * 0.7f)) }) {
                    drawPath(wing(w, h, side), Brush.verticalGradient(listOf(c.tip.copy(alpha = 0.9f), c.body, c.base.copy(alpha = 0.2f)),
                        startY = h * 0.2f, endY = h * 0.8f))
                }
            }
        }
        FlameLegend.Galaxy -> {
            // A tilted ring around the flame, slowly turning.
            rotate(-18f + sin(t * 0.8f) * 6f, Offset(w / 2, h * 0.6f)) {
                drawOval(c.halo.copy(alpha = 0.7f), Offset(w * 0.04f, h * 0.5f), Size(w * 0.92f, h * 0.22f),
                    style = Stroke(width = w * if (small) 0.05f else 0.03f))
            }
        }
        FlameLegend.Crown -> {
            if (small) return
            // Slowly turning rays of light.
            val centre = Offset(w / 2, h * 0.55f)
            rotate(t * 12f, centre) {
                for (i in 0 until 10) {
                    val a = i * 2 * PI.toFloat() / 10
                    drawLine(c.halo.copy(alpha = 0.22f), centre, Offset(centre.x + cos(a) * w * 0.55f, centre.y + sin(a) * w * 0.55f),
                        strokeWidth = w * 0.04f)
                }
            }
        }
        FlameLegend.Aurora -> {
            // Three ribbons of light waving behind the flame, their colours turning with the flame's.
            for (i in 0 until 3) {
                val y0 = h * (0.35f + i * 0.12f)
                val ribbon = Path().apply {
                    moveTo(0f, y0)
                    for (k in 1..8) {
                        val x = w * k / 8f
                        lineTo(x, y0 + sin(t * 1.6f + k * 0.9f + i * 1.7f) * h * 0.05f)
                    }
                }
                val tone = if (i == 1) c.body else c.halo
                drawPath(ribbon, tone.copy(alpha = 0.32f), style = Stroke(width = h * (if (small) 0.06f else 0.045f)))
            }
        }
        FlameLegend.None, FlameLegend.Frost -> Unit
    }
}

/** What a legend draws in front of its flame at beat [t]. */
internal fun DrawScope.drawLegendFront(legend: FlameLegend, t: Float, c: FlamePalette, small: Boolean) {
    val w = size.width
    val h = size.height
    when (legend) {
        FlameLegend.Frost -> {
            // Three ice crystals orbiting the flame, nearer ones larger.
            for (i in 0 until 3) {
                val a = t * 1.3f + i * 2 * PI.toFloat() / 3
                val x = w / 2 + cos(a) * w * 0.4f
                val y = h * 0.6f + sin(a) * h * 0.12f
                val r = w * (if (small) 0.09f else 0.06f) * (0.8f + 0.25f * sin(a))
                crystal(Offset(x, y), r, c.spark)
            }
        }
        FlameLegend.Galaxy -> {
            if (small) return
            // Stars inside the flame, each twinkling on its own phase.
            for (i in 0 until 7) {
                val x = w * (0.38f + ((i * 0.37f) % 0.26f))
                val y = h * (0.42f + ((i * 0.53f) % 0.42f))
                val twinkle = (sin(t * (2.2f + i * 0.4f) + i) + 1f) / 2f
                drawCircle(Color.White.copy(alpha = 0.3f + 0.7f * twinkle), w * 0.012f * (1f + twinkle), Offset(x, y))
            }
        }
        FlameLegend.Crown -> {
            // Five sparkles in an arc above the tip, bobbing.
            for (i in 0 until 5) {
                val a = PI.toFloat() * (0.15f + i * 0.175f)
                val bob = sin(t * 2.6f + i) * h * 0.015f
                val centre = Offset(w / 2 - cos(a) * w * 0.3f, h * 0.16f - sin(a) * h * 0.1f + bob)
                sparkle(centre, w * (if (small) 0.07f else if (i == 2) 0.06f else 0.042f), c.spark)
            }
        }
        FlameLegend.Phoenix -> {
            if (small) return
            // Embers spiralling up like feathers.
            for (i in 0 until 6) {
                val life = (t * 0.5f + i / 6f) % 1f
                val x = w / 2 + sin(life * 9f + i) * w * 0.28f * life
                drawCircle(c.spark.copy(alpha = 1f - life), w * 0.018f, Offset(x, h * (0.55f - life * 0.5f)))
            }
        }
        FlameLegend.None, FlameLegend.Aurora -> Unit
    }
}

private fun wing(w: Float, h: Float, side: Float): Path = Path().apply {
    val cx = w / 2 + side * w * 0.12f
    moveTo(cx, h * 0.78f)
    cubicTo(cx + side * w * 0.22f, h * 0.72f, cx + side * w * 0.42f, h * 0.5f, cx + side * w * 0.46f, h * 0.26f)
    cubicTo(cx + side * w * 0.3f, h * 0.42f, cx + side * w * 0.2f, h * 0.46f, cx + side * w * 0.12f, h * 0.5f)
    cubicTo(cx + side * w * 0.16f, h * 0.6f, cx + side * w * 0.08f, h * 0.7f, cx, h * 0.78f)
    close()
}

private fun DrawScope.crystal(centre: Offset, r: Float, colour: Color) {
    for (k in 0 until 3) {
        val a = k * PI.toFloat() / 3
        drawLine(colour, Offset(centre.x - cos(a) * r, centre.y - sin(a) * r), Offset(centre.x + cos(a) * r, centre.y + sin(a) * r),
            strokeWidth = r * 0.28f)
    }
    drawCircle(Color.White, r * 0.22f, centre)
}

private fun DrawScope.sparkle(centre: Offset, r: Float, colour: Color) {
    val path = Path().apply {
        moveTo(centre.x, centre.y - r)
        quadraticTo(centre.x, centre.y, centre.x + r, centre.y)
        quadraticTo(centre.x, centre.y, centre.x, centre.y + r)
        quadraticTo(centre.x, centre.y, centre.x - r, centre.y)
        quadraticTo(centre.x, centre.y, centre.x, centre.y - r)
        close()
    }
    drawPath(path, colour)
    drawCircle(Color.White, r * 0.2f, centre)
}
