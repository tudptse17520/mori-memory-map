package com.mori.memorymap.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.feature.settings.HolidayTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val LocalHolidayTheme = staticCompositionLocalOf { HolidayTheme.None }

/** One orbit turn of the logo's holiday particles, and one breath of its glow. */
private const val ORBIT_MILLIS = 14_000
private const val GLOW_MILLIS = 2_400
private const val BURST_MILLIS = 1_800
private const val ORBITERS = 7

/** Where orbiter [index] of [count] is at orbit [phase] (0…1), around a centre, as (dx, dy) in radii. Pure. */
fun logoOrbit(index: Int, count: Int, phase: Float): Offset {
    val a = 2f * PI.toFloat() * (phase + index.toFloat() / count)
    // A slightly flattened ring that bobs, so the particles read as floating rather than on a rail.
    val bob = 0.06f * sin(a * 3f)
    return Offset(cos(a) * (1f + bob), sin(a) * (0.86f + bob))
}

/**
 * The owner's M/heart artwork (2026-11-08) shared by Splash and Login. On a holiday (UI20 4b/4c) it comes alive
 * around the tile — never on it: a glow in the holiday's colours breathes behind it, the holiday's particles orbit it,
 * fireworks burst beside it on New Year, 30/4 and Quốc khánh, and the holiday badge springs onto its corner. All of it
 * is drawn behind / beside the logo in the draw phase (no layout change, no recomposition per frame). With animations
 * off it stays still: the glow at rest, the particles in place, the badge shown.
 */
@Composable
fun MoriBrandLogo(modifier: Modifier = Modifier) {
    val theme = LocalHolidayTheme.current
    val kind = holidayParticleKind(theme)
    val moving = animatorScale() != 0f
    val orbit: State<Float>
    val glow: State<Float>
    val burst: State<Float>
    if (kind != null && moving) {
        val transition = rememberInfiniteTransition(label = "holidayLogo")
        orbit = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(ORBIT_MILLIS, easing = LinearEasing)), label = "orbit")
        glow = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(GLOW_MILLIS), RepeatMode.Reverse), label = "glow")
        burst = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(BURST_MILLIS, easing = LinearEasing)), label = "burst")
    } else {
        orbit = remember { mutableFloatStateOf(0f) }
        glow = remember { mutableFloatStateOf(0.5f) }
        burst = remember { mutableFloatStateOf(0.5f) }
    }
    val colours = if (kind != null) holidayColours(theme) else emptyList()
    // Orbiters on the upper half of the ring pass behind the tile, those on the lower half in front: the ring's depth.
    val orbiters: DrawScope.(front: Boolean) -> Unit = { front ->
        val centre = Offset(size.width / 2, size.height / 2)
        val radius = size.minDimension * 0.82f
        val particleKind = if (kind == HolidayParticleKind.Firework) HolidayParticleKind.Sparkle else kind
        if (particleKind != null) for (i in 0 until ORBITERS) {
            val at = logoOrbit(i, ORBITERS, orbit.value)
            if ((at.y >= 0f) != front) continue
            val r = (if (i % 2 == 0) 7.dp else 5.dp).toPx()
            val depth = 0.55f + 0.45f * ((at.y + 1f) / 2f)
            drawHolidayParticle(particleKind, centre + at * radius, r * depth, orbit.value * 360f * (if (i % 2 == 0) 1 else -1),
                colours[i % colours.size].copy(alpha = 0.95f * depth))
        }
    }
    val decorated = if (kind == null) modifier else modifier.drawBehind {
        val centre = Offset(size.width / 2, size.height / 2)
        val g = glow.value
        // The glow: two soft discs in the holiday's first two colours, breathing.
        val outer = size.minDimension * (0.92f + 0.10f * g)
        drawCircle(Brush.radialGradient(listOf(colours[0].copy(alpha = 0.42f + 0.25f * g), colours[0].copy(alpha = 0f)),
            centre, outer), outer, centre)
        val inner = size.minDimension * 0.66f
        drawCircle(Brush.radialGradient(listOf(colours[1 % colours.size].copy(alpha = 0.35f), colours[1 % colours.size].copy(alpha = 0f)),
            centre, inner), inner, centre)
        // The halo: a thin ring in all the holiday's colours, turning slowly around the tile.
        rotate(orbit.value * 720f, centre) {
            drawCircle(Brush.sweepGradient(colours + colours.first(), centre), size.minDimension * 0.64f, centre,
                alpha = 0.55f + 0.25f * g, style = Stroke(2.5.dp.toPx()))
        }
        if (kind == HolidayParticleKind.Firework) {
            // Three bursts beside the tile, a third of a cycle apart.
            for (i in 0 until 3) {
                val local = (burst.value + i / 3f) % 1f
                val side = logoOrbit(i, 3, 0.08f)
                drawFirework(centre + side * (size.minDimension * 0.95f), size.minDimension * 0.32f, local,
                    colours[i % colours.size], 1f)
            }
        }
        orbiters(false)
    }.drawWithContent {
        drawContent()
        orbiters(true)
    }
    // A holiday logo floats a little (2 dp up and down with the glow's breath).
    val floating = if (kind == null) Modifier else Modifier.graphicsLayer { translationY = -2.dp.toPx() * glow.value }
    Box(decorated.then(floating)) {
        // The logo's colour edition follows the app (owner 2026-11-13): sapphire, or gold with Mori+.
        Image(painterResource(if (MoriPalette.plus) R.drawable.mori_logo_plus else R.drawable.mori_logo), null,
            Modifier.matchParentSize().clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.Fit)
        holidayEmblem(theme)?.let { icon ->
            // The badge springs in once (a small pop, not a loop); with animations off it is simply there.
            val pop = remember(icon) { Animatable(if (moving) 0f else 1f) }
            LaunchedEffect(icon) { pop.animateTo(1f, MoriMotion.soft()) }
            Image(painterResource(icon), null, Modifier.align(Alignment.BottomEnd).size(26.dp)
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) })
        }
    }
}

private fun holidayEmblem(theme: HolidayTheme): Int? = when (theme) {
    HolidayTheme.None -> null
    HolidayTheme.NewYear -> R.drawable.holiday_emblem_new_year
    HolidayTheme.Valentine -> R.drawable.holiday_emblem_valentine
    HolidayTheme.WomensDay -> R.drawable.holiday_emblem_womens_day
    HolidayTheme.HungKings -> R.drawable.holiday_emblem_hung_kings
    HolidayTheme.Reunification -> R.drawable.holiday_emblem_reunification
    HolidayTheme.NationalDay -> R.drawable.holiday_emblem_national_day
    HolidayTheme.MidAutumn -> R.drawable.holiday_emblem_mid_autumn
    HolidayTheme.VietnameseWomensDay -> R.drawable.holiday_emblem_vietnamese_womens_day
    HolidayTheme.Halloween -> R.drawable.holiday_emblem_halloween
    HolidayTheme.TeachersDay -> R.drawable.holiday_emblem_teachers_day
    HolidayTheme.Christmas -> R.drawable.holiday_emblem_christmas
    HolidayTheme.Tet -> R.drawable.holiday_emblem_tet
}
