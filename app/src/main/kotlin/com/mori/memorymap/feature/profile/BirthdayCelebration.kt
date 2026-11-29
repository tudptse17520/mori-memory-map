package com.mori.memorymap.feature.profile

import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.FlameMode
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriFlame
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.streak.confettiAt
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A balloon at a moment: centre, radius, its string's sway, and colour index. */
internal data class BalloonPose(val x: Float, val y: Float, val radius: Float, val sway: Float, val colour: Int)

/** How many balloons rise, and how long the celebration's clock runs before the scene rests. */
internal const val BALLOONS = 9
internal const val BIRTHDAY_SCENE_SECONDS = 16f

/**
 * Balloon [index] [seconds] into the celebration in a [width] × [height] scene: each starts below the bottom edge at
 * its own column and pace, rises with a gentle sway, and is gone above the top. Null when not on screen. Pure.
 */
internal fun balloonAt(index: Int, seconds: Float, width: Float, height: Float, unit: Float): BalloonPose? {
    val column = ((index * 0.618034f) % 1f) * 0.84f + 0.08f
    val radius = unit * (17f + (index * 37 % 9))
    val speed = unit * (52f + (index * 29 % 5) * 11f)
    val start = height + radius * 3f + (index % 4) * unit * 70f
    val y = start - speed * seconds
    if (y < -radius * 4f || y > height + radius * 4f) return null
    val sway = sin(seconds * (0.9f + index * 0.07f) + index * 1.3f)
    return BalloonPose(width * column + sway * unit * 14f, y, radius, sway, index % 5)
}

private val BalloonColours = listOf(Color(0xFFFFC45E), Color(0xFFFF547C), Color(0xFFFF8A70), Color(0xFFB7A3FF), Color(0xFF8DBBFF))
private val ConfettiColours = listOf(Color(0xFFFFC45E), Color(0xFFFF547C), Color(0xFFFF9470), Color(0xFFFFFFFF), Color(0xFFB7A3FF))
private val Night = Brush.verticalGradient(listOf(Color(0xFF241232), Color(0xFF4A1E3E), Color(0xFF8A3346)))

/**
 * Happy birthday (owner request 2026-11-12), shown once on the user's birthday when the app opens: a warm night sky,
 * balloons rising, a burst of confetti, "Chúc mừng sinh nhật" word by word, the user's name in gold, and a cake whose
 * candles really burn. Tapping the cake or "Thổi nến" blows them out: the flames go, smoke curls up, a second burst,
 * a tick under the hand, and a wish line. "Chụp ảnh sinh nhật" opens the camera. The scene's clock stops after
 * [BIRTHDAY_SCENE_SECONDS]; with animations off everything is simply there. Inferred, awaiting approval: not in Figma.
 */
@Composable
internal fun BirthdayCelebration(name: String?, age: Int?, onDismiss: () -> Unit, onCamera: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val moving = animatorScale() != 0f
        val view = LocalView.current
        val scope = rememberCoroutineScope()
        var seconds by remember { mutableFloatStateOf(if (moving) 0f else BIRTHDAY_SCENE_SECONDS) }
        var blown by remember { mutableStateOf(false) }
        var blownAt by remember { mutableFloatStateOf(-10f) }
        val appear = remember { Animatable(if (moving) 0f else 1f) }
        LaunchedEffect(Unit) {
            launch { appear.animateTo(1f, tween(520)) }
            if (!moving) return@LaunchedEffect
            val start = withFrameMillis { it }
            while (seconds < BIRTHDAY_SCENE_SECONDS) withFrameMillis { now -> seconds = (now - start) / 1000f }
        }
        fun blow() {
            if (blown) return
            blown = true
            blownAt = seconds
            view.performHapticFeedback(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS)
            // Keep the clock going long enough for the second burst and the smoke.
            if (moving && seconds >= BIRTHDAY_SCENE_SECONDS - 4f) scope.launch {
                val start = withFrameMillis { it } - (seconds * 1000).toLong()
                val until = seconds + 4f
                while (seconds < until) withFrameMillis { now -> seconds = (now - start) / 1000f }
            }
        }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = appear.value }.background(Night)) {
            Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
                val t = seconds
                val unit = density
                drawGlow(t)
                for (i in 0 until BALLOONS) balloonAt(i, t - 0.2f - i * 0.18f, size.width, size.height, unit)?.let { drawBalloon(it, unit) }
                drawBurst(t - 0.15f, Offset(size.width / 2f, size.height * 0.36f))
                if (blown) drawBurst(t - blownAt - 0.1f, Offset(size.width / 2f, size.height * 0.58f))
            }
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.weight(0.8f))
                Greeting(seconds)
                Spacer(Modifier.height(10.dp))
                if (!name.isNullOrBlank()) {
                    Text(name, Modifier.graphicsLayer {
                        val p = ((seconds - 0.9f) / 0.6f).coerceIn(0f, 1f)
                        alpha = p
                        val s = 0.8f + 0.2f * (1f - (1f - p) * (1f - p))
                        scaleX = s
                        scaleY = s
                    }, style = TextStyle(brush = Brush.horizontalGradient(listOf(Color(0xFFFFE3A3), Color(0xFFFFC45E), Color(0xFFFF9470))),
                        fontSize = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center), maxLines = 2)
                }
                if (age != null) {
                    Text(stringResource(R.string.birthday_party_age, age), Modifier.padding(top = 6.dp).graphicsLayer {
                        alpha = ((seconds - 1.3f) / 0.5f).coerceIn(0f, 1f)
                    }, color = Color.White.copy(alpha = 0.82f), style = MoriTypography.body, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.weight(0.5f))
                Cake(blown, onBlow = ::blow, blownFor = if (blown) seconds - blownAt else 0f, Modifier.graphicsLayer {
                    val p = ((seconds - 0.5f) / 0.7f).coerceIn(0f, 1f)
                    translationY = (1f - p) * 60f * density
                    alpha = p
                })
                Spacer(Modifier.height(20.dp))
                AnimatedContent(blown, transitionSpec = {
                    (fadeIn(tween(320)) + slideInVertically { it / 3 }) togetherWith fadeOut(tween(180))
                }, label = "wish") { done ->
                    Text(stringResource(if (done) R.string.birthday_party_wish else R.string.birthday_party_message),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Color.White.copy(alpha = 0.9f),
                        style = MoriTypography.body, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.weight(1f))
                Column(Modifier.fillMaxWidth().padding(bottom = 16.dp).graphicsLayer {
                    alpha = ((seconds - 1.6f) / 0.5f).coerceIn(0f, 1f)
                }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PartyButton(stringResource(if (blown) R.string.birthday_party_thanks else R.string.birthday_party_blow), filled = true,
                        onClick = { if (blown) onDismiss() else blow() })
                    PartyButton(stringResource(R.string.birthday_party_camera), filled = false, onClick = onCamera)
                }
            }
        }
    }
}

/** "Chúc mừng sinh nhật": each word springs up in turn. */
@Composable
private fun Greeting(seconds: Float) {
    val words = stringResource(R.string.birthday_party_title).split(' ')
    Row(Modifier.semantics(mergeDescendants = true) { heading() }, horizontalArrangement = Arrangement.spacedBy(8.dp,
        Alignment.CenterHorizontally)) {
        words.forEachIndexed { i, word ->
            Text(word, Modifier.graphicsLayer {
                val p = ((seconds - 0.35f - i * 0.12f) / 0.45f).coerceIn(0f, 1f)
                val u = p - 1f
                val back = 1f + 2.4f * u * u * u + 1.4f * u * u
                alpha = (p * 2f).coerceAtMost(1f)
                translationY = (1f - back) * 26f * density
                scaleX = 0.7f + 0.3f * back
                scaleY = scaleX
            }, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The cake: two tiers, dripping cream, sprinkles, three striped candles whose flames really burn until blown out. */
@Composable
private fun Cake(blown: Boolean, onBlow: () -> Unit, blownFor: Float, modifier: Modifier) {
    val label = stringResource(R.string.birthday_party_blow)
    // Remembered: a new source on every frame of the flame animation would drop a press that is in progress.
    val press = remember { MutableInteractionSource() }
    Box(modifier.size(220.dp, 190.dp).clickable(press, null, role = Role.Button,
        onClickLabel = label, onClick = onBlow), contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) { drawCake(blownFor, blown) }
        // Flames over the three candles (the canvas puts candles at 33 %, 50 %, 67 % of the width).
        for ((i, x) in listOf(-37, 0, 37).withIndex()) {
            Box(Modifier.offset(x = x.dp, y = (-16).dp)) {
                MoriFlame(if (blown) FlameMode.Out else FlameMode.Lit, 22.dp, seed = i * 1.7f)
            }
        }
    }
}

@Composable
private fun PartyButton(label: String, filled: Boolean, onClick: () -> Unit) {
    val shape = CircleShape
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp)
        .background(if (filled) Brush.horizontalGradient(listOf(MoriColorPrimitives.gold, MoriColorPrimitives.orange,
            MoriColorPrimitives.pink)) else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.08f))), shape)
        .clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = if (filled) MoriColorPrimitives.onBrandGradient else Color.White, style = MoriTypography.button)
    }
}

private fun DrawScope.drawGlow(t: Float) {
    val c = Offset(size.width / 2f, size.height * 0.6f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFC45E).copy(alpha = 0.28f), Color.Transparent), c, size.width * 0.75f),
        size.width * 0.75f, c)
    // Slow rays behind the cake.
    rotate(t * 8f, c) {
        for (i in 0 until 12) {
            rotate(i * 30f, c) {
                drawLine(Color.White.copy(alpha = 0.05f), c, Offset(c.x, c.y - size.height), size.width * 0.06f)
            }
        }
    }
}

private fun DrawScope.drawBalloon(b: BalloonPose, unit: Float) {
    val colour = BalloonColours[b.colour]
    val string = Path().apply {
        moveTo(b.x, b.y + b.radius * 1.2f)
        quadraticTo(b.x + b.sway * unit * 10f, b.y + b.radius * 2.4f, b.x - b.sway * unit * 4f, b.y + b.radius * 3.6f)
    }
    drawPath(string, Color.White.copy(alpha = 0.45f), style = Stroke(1.2f * unit))
    drawOval(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), colour, colour.copy(alpha = 0.92f)),
        Offset(b.x - b.radius * 0.35f, b.y - b.radius * 0.45f), b.radius * 1.4f),
        Offset(b.x - b.radius, b.y - b.radius * 1.2f), Size(b.radius * 2f, b.radius * 2.4f))
    val knot = Path().apply {
        moveTo(b.x, b.y + b.radius * 1.15f)
        lineTo(b.x - 4f * unit, b.y + b.radius * 1.15f + 6f * unit)
        lineTo(b.x + 4f * unit, b.y + b.radius * 1.15f + 6f * unit)
        close()
    }
    drawPath(knot, colour)
}

private fun DrawScope.drawBurst(seconds: Float, centre: Offset) {
    for (i in 0 until 64) {
        val c = confettiAt(i, seconds, size.width, size.height, centre.x, centre.y) ?: continue
        rotate(c.angle, Offset(c.x, c.y)) {
            drawRect(ConfettiColours[c.colour].copy(alpha = c.alpha), Offset(c.x - 4f * density, c.y - 2f * density),
                Size(8f * density, 4f * density))
        }
    }
}

private fun DrawScope.drawCake(blownFor: Float, blown: Boolean) {
    val w = size.width
    val u = density
    val plateY = size.height - 14f * u
    drawOval(Color.White.copy(alpha = 0.85f), Offset(w * 0.08f, plateY - 8f * u), Size(w * 0.84f, 18f * u))
    // Bottom tier.
    val bottom = Offset(w * 0.14f, plateY - 78f * u)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFF8AA6), Color(0xFFE5486F)), bottom.y, plateY),
        bottom, Size(w * 0.72f, 74f * u), CornerRadius(14f * u))
    // Top tier.
    val top = Offset(w * 0.26f, bottom.y - 56f * u)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE3A3), Color(0xFFFFC45E)), top.y, bottom.y),
        top, Size(w * 0.48f, 58f * u), CornerRadius(12f * u))
    // Cream drips on each tier.
    for ((origin, width) in listOf(bottom to w * 0.72f, top to w * 0.48f)) {
        val drip = Path().apply {
            moveTo(origin.x, origin.y + 8f * u)
            var x = origin.x
            var k = 0
            while (x < origin.x + width) {
                val step = width / 7f
                val depth = (10f + (k % 3) * 7f) * u
                quadraticTo(x + step / 2f, origin.y + 8f * u + depth, x + step, origin.y + 8f * u)
                x += step
                k++
            }
            lineTo(origin.x + width, origin.y)
            lineTo(origin.x, origin.y)
            close()
        }
        drawPath(drip, Color(0xFFFFF6EE))
    }
    // Sprinkles.
    for (i in 0 until 18) {
        val sx = bottom.x + (i * 37f % 100f) / 100f * w * 0.7f
        val sy = bottom.y + 30f * u + (i * 53 % 34) * u
        rotate(i * 47f, Offset(sx, sy)) {
            drawLine(BalloonColours[i % 5], Offset(sx - 3f * u, sy), Offset(sx + 3f * u, sy), 2.4f * u, StrokeCap.Round)
        }
    }
    // Candles at 33 %, 50 %, 67 %.
    for (fx in listOf(0.332f, 0.5f, 0.668f)) {
        val cx = w * fx
        val ct = top.y - 30f * u
        drawRoundRect(Color.White, Offset(cx - 4f * u, ct), Size(8f * u, 32f * u), CornerRadius(3f * u))
        for (s in 0 until 3) {
            drawLine(Color(0xFFFF547C), Offset(cx - 4f * u, ct + (6f + s * 10f) * u), Offset(cx + 4f * u, ct + (2f + s * 10f) * u), 2f * u)
        }
        drawLine(Color(0xFF3B2A2A), Offset(cx, ct), Offset(cx, ct - 5f * u), 1.4f * u)
        // Smoke after blowing: curls rising and fading for a second and a half.
        if (blown && blownFor in 0f..1.6f) {
            val p = blownFor / 1.6f
            for (k in 0 until 3) {
                val rise = (p * 46f + k * 9f) * u
                val curl = sin((p * 6f + k) * PI.toFloat()) * 5f * u
                drawCircle(Color.White.copy(alpha = 0.35f * (1f - p)), (3f + p * 6f + k) * u, Offset(cx + curl, ct - 8f * u - rise))
            }
        }
    }
}

/**
 * Shows [BirthdayCelebration] when the app is open on the user's birthday ([active]: signed in, on a main screen),
 * once a year on this device. The name comes from the account; the age only when a birth year was given.
 */
@Composable
internal fun BirthdayCelebrationHost(
    extras: ProfileExtrasStore,
    active: Boolean,
    account: suspend () -> com.mori.memorymap.feature.auth.AuthAccount?,
    onCamera: () -> Unit,
) {
    val birthday by extras.birthday.collectAsState()
    val celebrated by extras.celebratedYear.collectAsState()
    val today = remember { java.time.LocalDate.now() }
    if (!active || !shouldCelebrateBirthday(birthday, today, celebrated)) return
    val name by produceState<String?>(null) { value = runCatching { account()?.displayName }.getOrNull() }
    BirthdayCelebration(name, ageTurned(birthday, today), onDismiss = { extras.markCelebrated(today.year) },
        onCamera = { extras.markCelebrated(today.year); onCamera() })
}
