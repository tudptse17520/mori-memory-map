package com.mori.memorymap.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.feature.settings.HolidayTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * What a holiday's particles are: snow (Christmas), petals (Tết, the women's days, teachers), hearts that rise
 * (Valentine), lanterns that rise (Trung thu), fireworks that burst (New Year, 30/4, Quốc khánh), sparkles (others).
 */
enum class HolidayParticleKind { Snow, Petal, Heart, Lantern, Firework, Sparkle }

/** One particle, in fractions of the screen and of the shower's duration. Pure data. */
@Immutable
data class HolidayParticle(
    val x: Float,
    val start: Float,
    val fall: Float,
    val sizeDp: Float,
    val sway: Float,
    val spin: Float,
)

/** The look of [theme]'s particles; null for no holiday. Pure. */
fun holidayParticleKind(theme: HolidayTheme): HolidayParticleKind? = when (theme) {
    HolidayTheme.None -> null
    HolidayTheme.Christmas -> HolidayParticleKind.Snow
    HolidayTheme.Valentine -> HolidayParticleKind.Heart
    HolidayTheme.MidAutumn -> HolidayParticleKind.Lantern
    HolidayTheme.NewYear, HolidayTheme.NationalDay, HolidayTheme.Reunification -> HolidayParticleKind.Firework
    HolidayTheme.Tet, HolidayTheme.WomensDay, HolidayTheme.VietnameseWomensDay, HolidayTheme.TeachersDay ->
        HolidayParticleKind.Petal
    HolidayTheme.HungKings, HolidayTheme.Halloween -> HolidayParticleKind.Sparkle
}

/** Hearts and lanterns float up; fireworks stay where they burst; the rest fall. Pure. */
fun HolidayParticleKind.rises(): Boolean = this == HolidayParticleKind.Heart || this == HolidayParticleKind.Lantern

/**
 * [count] particles for one shower, the same for the same [seed] (every replay, and a test, sees one layout). Each
 * starts within the first 35 % of the shower and is gone by its end (start + fall ≤ 1); sizes 8–16 dp. Pure.
 */
fun holidayParticles(count: Int, seed: Int): List<HolidayParticle> {
    val random = Random(seed)
    return List(count) {
        val start = random.nextFloat() * 0.35f
        HolidayParticle(x = random.nextFloat(), start = start, fall = 0.55f + random.nextFloat() * (0.45f - start),
            sizeDp = 8f + random.nextFloat() * 8f, sway = 0.015f + random.nextFloat() * 0.03f, spin = random.nextFloat() * 360f)
    }
}

/** [p]'s own progress (0…1) at shower progress [t], or null before it starts / after it ends. Pure. */
fun holidayParticleLocal(p: HolidayParticle, t: Float): Float? = ((t - p.start) / p.fall).takeIf { it in 0f..1f }

/**
 * Where [p] is at shower progress [t] in a [size] screen, or null when it is not on screen. Falling kinds go from just
 * above the top to just below the bottom; [rising] ones the other way; both with a gentle sideways sway. Pure.
 */
fun holidayParticlePosition(p: HolidayParticle, t: Float, size: Size, rising: Boolean = false): Offset? {
    val local = holidayParticleLocal(p, t) ?: return null
    val travel = -0.05f + 1.1f * local
    val y = if (rising) 1f - travel else travel
    val x = p.x + p.sway * sin(local * 2f * PI.toFloat() * 1.5f + p.spin)
    return Offset(x * size.width, y * size.height)
}

/** Whole-layer opacity at [t]: in quickly, out over the last fifth, so the shower never ends on a cut. Pure. */
fun holidayShowerAlpha(t: Float): Float = when {
    t < 0.08f -> t / 0.08f
    t > 0.8f -> ((1f - t) / 0.2f).coerceIn(0f, 1f)
    else -> 1f
}

private const val SHOWER_MILLIS = 4_500
private const val SHOWER_PARTICLES = 24
private const val FIREWORK_BURSTS = 9

/**
 * The holiday decoration (UI20 4b): one light shower of the holiday's particles when Mori appears, then nothing, so no
 * screen keeps an ornament over its content. No hit region, no layout change, drawn in the draw phase only (no
 * recomposition per frame). With animations off (animator scale 0) nothing is drawn; the logo's badge still marks the
 * day. Colours and shapes are inferred, pending the owner's review.
 */
@Composable
internal fun MoriHolidayDecoration(theme: HolidayTheme, modifier: Modifier = Modifier) {
    val kind = holidayParticleKind(theme) ?: return
    if (animatorScale() == 0f) return
    val progress = remember(theme) { Animatable(0f) }
    LaunchedEffect(theme) { progress.animateTo(1f, tween(SHOWER_MILLIS, easing = LinearEasing)) }
    val particles = remember(theme) {
        holidayParticles(if (kind == HolidayParticleKind.Firework) FIREWORK_BURSTS else SHOWER_PARTICLES, theme.ordinal)
    }
    val colours = holidayColours(theme)
    Canvas(modifier.clearAndSetSemantics { }) {
        val t = progress.value
        if (t >= 1f) return@Canvas
        val alpha = holidayShowerAlpha(t)
        particles.forEachIndexed { index, particle ->
            val colour = colours[index % colours.size]
            val radius = particle.sizeDp.dp.toPx() / 2f
            if (kind == HolidayParticleKind.Firework) {
                // Bursts between 15 % and 60 % of the height: above the content's lower half and the bottom navigation.
                val local = holidayParticleLocal(particle, t) ?: return@forEachIndexed
                val at = Offset(particle.x * size.width, (0.15f + (particle.sway - 0.015f) / 0.03f * 0.45f) * size.height)
                drawFirework(at, radius * 8f, local, colour, alpha)
                return@forEachIndexed
            }
            val at = holidayParticlePosition(particle, t, size, kind.rises()) ?: return@forEachIndexed
            drawHolidayParticle(kind, at, radius, particle.spin + t * 220f, colour.copy(alpha = 0.8f * alpha))
        }
    }
}

/** The holiday's colours (Mori's palette where it fits; snow is a cool white that still reads on cream). */
internal fun holidayColours(theme: HolidayTheme): List<Color> = when (theme) {
    // Snow that still reads on cream, with red and green baubles among it.
    HolidayTheme.Christmas -> listOf(Color(0xFF7FB8E0), Color(0xFFE8412C), Color(0xFFA8D2F0), Color(0xFF2E9A66))
    // Hoa mai gold, hoa đào pink and lucky red.
    HolidayTheme.Tet -> listOf(Color(0xFFF2A81D), Color(0xFFE8412C), HolidayPink)
    HolidayTheme.Valentine -> listOf(HolidayPink, Color(0xFFFF7A93), HolidayCoral)
    HolidayTheme.WomensDay -> listOf(HolidayPink, Color(0xFFE07AD8), HolidayCoral)
    HolidayTheme.VietnameseWomensDay -> listOf(Color(0xFFB06AD0), HolidayPink, Color(0xFFF0A8D8))
    HolidayTheme.TeachersDay -> listOf(HolidayCoral, HolidayGold, Color(0xFF6CC2A0))
    HolidayTheme.Halloween -> listOf(HolidayOrange, HolidayGold, Color(0xFF9B6AD0))
    HolidayTheme.NationalDay, HolidayTheme.Reunification -> listOf(Color(0xFFFFD23F), Color(0xFFE8412C), HolidayGold)
    HolidayTheme.MidAutumn -> listOf(Color(0xFFFF6B4A), Color(0xFFFFB347), Color(0xFFE8412C))
    HolidayTheme.NewYear -> listOf(HolidayGold, HolidayPink, Color(0xFF8AD6FF))
    HolidayTheme.HungKings -> listOf(HolidayGold, Color(0xFFE0A84E))
    HolidayTheme.None -> listOf(HolidayGold)
}

/** One particle of [kind] centred at [at], radius [r], turned [angle] degrees. Shared by the shower and the logo aura. */
internal fun DrawScope.drawHolidayParticle(kind: HolidayParticleKind, at: Offset, r: Float, angle: Float, colour: Color) {
    when (kind) {
        HolidayParticleKind.Snow -> drawCircle(colour, r * 0.8f, at)
        HolidayParticleKind.Petal -> drawPetal(at, r, angle, colour)
        HolidayParticleKind.Heart -> drawHeart(at, r * 1.1f, sin(angle / 40f) * 12f, colour)
        HolidayParticleKind.Lantern -> drawLantern(at, r * 1.2f, sin(angle / 50f) * 8f, colour)
        HolidayParticleKind.Firework, HolidayParticleKind.Sparkle -> drawSparkle(at, r, angle, colour)
    }
}

/** A burst at [local] progress 0…1: twelve rays fly out and fade, with a bright core at the start. */
internal fun DrawScope.drawFirework(at: Offset, reach: Float, local: Float, colour: Color, alpha: Float) {
    val eased = 1f - (1f - local) * (1f - local)
    val fade = (1f - local).coerceIn(0f, 1f) * alpha
    val stroke = 2.6.dp.toPx()
    for (i in 0 until 12) {
        val a = (i * 30f + 15f) * PI.toFloat() / 180f
        val inner = reach * eased * 0.55f
        val outer = reach * eased
        drawLine(colour.copy(alpha = fade), Offset(at.x + cos(a) * inner, at.y + sin(a) * inner),
            Offset(at.x + cos(a) * outer, at.y + sin(a) * outer), stroke, StrokeCap.Round)
        drawCircle(colour.copy(alpha = fade), stroke * 0.9f, Offset(at.x + cos(a) * outer, at.y + sin(a) * outer))
    }
    if (local < 0.25f) drawCircle(Color.White.copy(alpha = (1f - local * 4f) * alpha), stroke * 2.2f, at)
}

private fun DrawScope.drawPetal(at: Offset, r: Float, angle: Float, colour: Color) {
    rotate(angle, at) {
        val petal = Path().apply {
            moveTo(at.x, at.y - r)
            quadraticTo(at.x + r * 0.9f, at.y, at.x, at.y + r)
            quadraticTo(at.x - r * 0.9f, at.y, at.x, at.y - r)
            close()
        }
        drawPath(petal, colour)
    }
}

private fun DrawScope.drawSparkle(at: Offset, r: Float, angle: Float, colour: Color) {
    rotate(angle * 0.3f, at) {
        val c = r * 0.22f
        val star = Path().apply {
            moveTo(at.x, at.y - r)
            quadraticTo(at.x + c, at.y - c, at.x + r, at.y)
            quadraticTo(at.x + c, at.y + c, at.x, at.y + r)
            quadraticTo(at.x - c, at.y + c, at.x - r, at.y)
            quadraticTo(at.x - c, at.y - c, at.x, at.y - r)
            close()
        }
        drawPath(star, colour)
    }
}

private fun DrawScope.drawHeart(at: Offset, r: Float, tilt: Float, colour: Color) {
    rotate(tilt, at) {
        val heart = Path().apply {
            moveTo(at.x, at.y + r * 0.9f)
            cubicTo(at.x - r * 1.3f, at.y + r * 0.1f, at.x - r * 0.9f, at.y - r * 1.1f, at.x, at.y - r * 0.35f)
            cubicTo(at.x + r * 0.9f, at.y - r * 1.1f, at.x + r * 1.3f, at.y + r * 0.1f, at.x, at.y + r * 0.9f)
            close()
        }
        drawPath(heart, colour)
    }
}

private fun DrawScope.drawLantern(at: Offset, r: Float, tilt: Float, colour: Color) {
    rotate(tilt, Offset(at.x, at.y - r * 1.2f)) {
        drawCircle(colour.copy(alpha = colour.alpha * 0.35f), r * 1.6f, at)
        drawOval(colour, Offset(at.x - r * 0.8f, at.y - r * 0.7f), Size(r * 1.6f, r * 1.4f))
        val cap = Color(0xFFF4B73A).copy(alpha = colour.alpha)
        drawRect(cap, Offset(at.x - r * 0.3f, at.y - r * 0.9f), Size(r * 0.6f, r * 0.25f))
        drawRect(cap, Offset(at.x - r * 0.3f, at.y + r * 0.65f), Size(r * 0.6f, r * 0.25f))
    }
}

// The festive colours of the holidays: the original brand values, kept whatever the app's palette (2026-11-13).
private val HolidayGold = Color(0xFFFFC45E)
private val HolidayOrange = Color(0xFFFF9470)
private val HolidayCoral = Color(0xFFFF806A)
private val HolidayPink = Color(0xFFFF547C)
