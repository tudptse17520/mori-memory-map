package com.mori.memorymap.feature.streak

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.FlameMode
import com.mori.memorymap.designsystem.FlamePalette
import com.mori.memorymap.designsystem.FlameTier
import com.mori.memorymap.designsystem.MoriFlame
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.flamePalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

private const val CONFETTI_PIECES = 72
private const val CONFETTI_SECONDS = 3.2f
private const val RAYS = 12
private const val COUNT_DELAY_MILLIS = 450L
private const val COUNT_MILLIS = 1_100
private const val TEXT_DELAY_MILLIS = 700L
private const val BUTTONS_DELAY_MILLIS = 1_400L

/** The dark sky the celebration is drawn on; the flame's own halo lights it from the middle. */
private val CelebrationNight = Color(0xFF140B16)

/** Text on the bright flame-coloured button. */
private val CelebrationInk = Color(0xFF1B1821)

/** One piece of confetti at a moment: where it is, how it is turned, how visible it is. */
@Immutable
data class ConfettiPiece(val x: Float, val y: Float, val angle: Float, val alpha: Float, val colour: Int)

/**
 * Piece [index] [seconds] after the burst, in a box [width] × [height] with the burst at ([cx], [cy]): thrown out at its
 * own angle and speed, pulled down, spinning, fading at the end. Null once gone. Pure, so it is testable and costs no
 * state per piece.
 */
fun confettiAt(index: Int, seconds: Float, width: Float, height: Float, cx: Float, cy: Float): ConfettiPiece? {
    if (seconds < 0f || seconds > CONFETTI_SECONDS) return null
    val spread = (index * 137.508f) % 360f // golden angle: evenly spread, never in rows
    val angle = (spread - 90f) * PI.toFloat() / 180f
    val speed = (0.55f + ((index * 53) % 100) / 100f * 0.75f) * minOf(width, height)
    val drag = 1f / (1f + seconds * 1.6f)
    val x = cx + cos(angle) * speed * seconds * drag
    val y = cy + sin(angle) * speed * seconds * drag + 0.5f * height * 0.55f * seconds * seconds
    val alpha = (1f - ((seconds - CONFETTI_SECONDS * 0.6f) / (CONFETTI_SECONDS * 0.4f)).coerceIn(0f, 1f))
    return ConfettiPiece(x, y, seconds * (180f + index % 7 * 60f) + index * 31f, alpha, index % 5)
}

/** What the celebration says; the kind of streak decides the words. */
@Immutable
data class CelebrationWords(val title: String, val body: String, val view: String)

/**
 * The milestone celebration (owner request 2026-11-11), over everything: the night sky lit by the new flame colour,
 * slowly turning rays, a burst of confetti, the flame catching, the day count rolling up, then the words and two
 * buttons. Back or "Tuyệt vời" closes it. With system animations off everything is shown at once, standing still.
 */
@Composable
internal fun StreakCelebration(days: Int, words: CelebrationWords, onDismiss: () -> Unit, onView: () -> Unit) {
    val palette = flamePalette(days)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val moving = animatorScale() != 0f
        val view = LocalView.current
        var seconds by remember { mutableFloatStateOf(if (moving) 0f else CONFETTI_SECONDS) }
        val count = remember { Animatable(if (moving) 0f else days.toFloat()) }
        val reveal = remember { Animatable(if (moving) 0f else 1f) }
        val buttons = remember { Animatable(if (moving) 0f else 1f) }
        LaunchedEffect(Unit) {
            if (!moving) return@LaunchedEffect
            val start = withFrameMillis { it }
            while (true) withFrameMillis { now -> seconds = (now - start) / 1000f }
        }
        LaunchedEffect(Unit) {
            if (!moving) return@LaunchedEffect
            delay(COUNT_DELAY_MILLIS)
            view.performHapticFeedback(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
                else HapticFeedbackConstants.LONG_PRESS)
            count.animateTo(days.toFloat(), tween(COUNT_MILLIS, easing = FastOutSlowInEasing))
        }
        LaunchedEffect(Unit) { if (moving) { delay(TEXT_DELAY_MILLIS); reveal.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) } }
        LaunchedEffect(Unit) { if (moving) { delay(BUTTONS_DELAY_MILLIS); buttons.animateTo(1f, tween(500, easing = FastOutSlowInEasing)) } }
        Box(Modifier.fillMaxSize().background(CelebrationNight)) {
            Canvas(Modifier.fillMaxSize()) {
                val shown = palette.at(seconds)
                val centre = Offset(size.width / 2f, size.height * 0.32f)
                drawRect(Brush.radialGradient(listOf(shown.halo.copy(alpha = 0.55f), CelebrationNight), centre, size.maxDimension * 0.7f))
                rotate(seconds * 10f, centre) {
                    for (i in 0 until RAYS) {
                        val a = i * 2f * PI.toFloat() / RAYS
                        val wedge = Path().apply {
                            moveTo(centre.x, centre.y)
                            lineTo(centre.x + cos(a - 0.09f) * size.maxDimension, centre.y + sin(a - 0.09f) * size.maxDimension)
                            lineTo(centre.x + cos(a + 0.09f) * size.maxDimension, centre.y + sin(a + 0.09f) * size.maxDimension)
                            close()
                        }
                        drawPath(wedge, shown.tip.copy(alpha = 0.07f))
                    }
                }
                val colours = listOf(shown.tip, shown.body, shown.base, shown.spark, Color.White)
                val piece = Size(size.minDimension * 0.022f, size.minDimension * 0.012f)
                for (i in 0 until CONFETTI_PIECES) {
                    val c = confettiAt(i, seconds - 0.35f, size.width, size.height, centre.x, centre.y) ?: continue
                    rotate(c.angle, Offset(c.x, c.y)) {
                        drawRect(colours[c.colour].copy(alpha = c.alpha), Offset(c.x - piece.width / 2, c.y - piece.height / 2), piece)
                    }
                }
            }
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 28.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.weight(0.6f))
                MoriFlame(FlameMode.Blazing, 200.dp, ignite = moving, seed = days.toFloat(), palette = palette)
                Text(pluralStringResource(R.plurals.streak_days, count.value.toInt(), count.value.toInt()),
                    Modifier.graphicsLayer { val pop = 1f + 0.12f * sin((count.value / days.coerceAtLeast(1)) * PI.toFloat()); scaleX = pop; scaleY = pop }
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    color = Color.White, style = MoriTypography.h1.copy(fontSize = MoriTypography.h1.fontSize * 1.8f,
                        lineHeight = MoriTypography.h1.lineHeight * 1.8f), textAlign = TextAlign.Center)
                Column(Modifier.graphicsLayer { alpha = reveal.value; translationY = (1f - reveal.value) * 32.dp.toPx() },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(words.title, Modifier.semantics { heading() }, color = Color.White, style = MoriTypography.h2, textAlign = TextAlign.Center)
                    Text(stringResource(R.string.streak_celebrate_flame, stringResource(tierName(FlameTier.of(days)))),
                        color = palette.at(seconds).tip, style = MoriTypography.button, textAlign = TextAlign.Center)
                    Text(words.body, color = Color.White.copy(alpha = 0.82f), style = MoriTypography.secondary, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.weight(1f))
                Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().graphicsLayer { alpha = buttons.value; translationY = (1f - buttons.value) * 24.dp.toPx() },
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CelebrationButton(stringResource(R.string.streak_celebrate_ok), palette, filled = true, onClick = onDismiss)
                    CelebrationButton(words.view, palette, filled = false, onClick = onView)
                }
            }
        }
    }
}

@Composable
private fun CelebrationButton(label: String, palette: FlamePalette, filled: Boolean, onClick: () -> Unit) {
    Text(label, Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(CircleShape)
        .background(if (filled) Brush.horizontalGradient(listOf(palette.tip, palette.body, palette.base)) else Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.14f))))
        .clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp),
        color = if (filled) CelebrationInk else Color.White,
        style = MoriTypography.button, textAlign = TextAlign.Center)
}

/** The name the celebration gives each flame colour. */
internal fun tierName(tier: FlameTier): Int = when (tier) {
    FlameTier.Ember -> R.string.flame_ember
    FlameTier.Gold -> R.string.flame_gold
    FlameTier.Rose -> R.string.flame_rose
    FlameTier.Violet -> R.string.flame_violet
    FlameTier.Azure -> R.string.flame_azure
    FlameTier.Aurora -> R.string.flame_aurora
    FlameTier.Celestial -> R.string.flame_celestial
}
