package com.mori.memorymap.feature.plus

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriPlusBadge
import com.mori.memorymap.designsystem.MoriPlusColours
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.drawStar
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** One piece of gold confetti: where it starts across the top, how it falls, turns and sways. Pure data. */
private class Flake(val x: Float, val delay: Float, val speed: Float, val sway: Float, val spin: Float, val size: Float, val kind: Int)

private val Flakes = Random(2026).let { r ->
    List(70) { Flake(r.nextFloat(), r.nextFloat() * 0.45f, 0.55f + r.nextFloat() * 0.6f, 0.02f + r.nextFloat() * 0.05f,
        (r.nextFloat() - 0.5f) * 900f, 3f + r.nextFloat() * 6f, r.nextInt(3)) }
}

/**
 * The moment Mori+ turns on (owner request 2026-11-13: the upgrade should make people say "wow"): the screen dims into
 * a night-violet sky with an aurora, the new Mori+ icon turns in with a spring and a gold halo, gold confetti and stars
 * fall, then the welcome and the badge. Once per upgrade; every animation runs once and stops.
 */
@Composable
fun MoriPlusWelcome(onDone: () -> Unit, onSkip: () -> Unit = onDone) {
    val moving = animatorScale() != 0f
    val sky = remember { Animatable(if (moving) 0f else 1f) }
    val icon = remember { Animatable(if (moving) 0f else 1f) }
    val halo = remember { Animatable(if (moving) 0f else 1f) }
    val fall = remember { Animatable(if (moving) 0f else 1f) }
    val words = remember { Animatable(if (moving) 0f else 1f) }
    val view = LocalView.current
    BackHandler(onBack = onSkip)
    LaunchedEffect(Unit) {
        if (!moving) return@LaunchedEffect
        sky.animateTo(1f, tween(500, easing = FastOutSlowInEasing))
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        coroutineScope {
            launch { icon.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 140f)) }
            launch { delay(150); halo.animateTo(1f, tween(1_400, easing = LinearEasing)) }
            launch { delay(200); fall.animateTo(1f, tween(3_600, easing = LinearEasing)) }
            launch { delay(650); words.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 200f)) }
        }
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = sky.value }
        .background(Brush.verticalGradient(listOf(Color(0xFF080604), MoriPlusColours.Night, Color(0xFF3E2C12))))
        .clickable(remember { MutableInteractionSource() }, null) { }) {
        // Aurora veils and the falling gold, in one canvas, drawn only while they move.
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
            val w = size.width
            val h = size.height
            // Aurora veils: soft round glows squashed flat, fading to nothing at their edge (no hard rim).
            for (k in 0 until 3) {
                val c = Offset(w * (0.25f + 0.28f * k), h * (0.15f + 0.06f * k))
                val r = w * 0.75f
                withTransform({ scale(1f, 0.28f, pivot = c) }) {
                    drawCircle(Brush.radialGradient(listOf(if (k == 1) Color(0x55FFE2A0) else Color(0x44E8A84A), Color.Transparent), c, r), r, c)
                }
            }
            val f = fall.value
            if (f > 0f && f < 1f) {
                Flakes.forEach { flake ->
                    val t = ((f - flake.delay) / (1f - flake.delay)).coerceIn(0f, 1f)
                    if (t <= 0f) return@forEach
                    val y = -20f + (h + 40f) * t * flake.speed * 1.4f
                    val x = w * flake.x + sin(t * 9f + flake.x * 20f) * w * flake.sway
                    val alpha = (1f - t).coerceIn(0f, 1f)
                    val colour = if (flake.kind == 0) MoriPlusColours.GoldLight else if (flake.kind == 1) MoriPlusColours.Gold else Color(0xFFFFF6E0)
                    rotate(flake.spin * t, Offset(x, y)) {
                        if (flake.kind == 2) drawStar(Offset(x, y), flake.size.dp.toPx() * 0.9f, colour.copy(alpha = alpha))
                        else {
                            val s = flake.size.dp.toPx()
                            drawRect(colour.copy(alpha = alpha), Offset(x - s * 0.4f, y - s * 0.18f), androidx.compose.ui.geometry.Size(s * 0.8f, s * 0.35f))
                        }
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Box(contentAlignment = Alignment.Center) {
                // The halo: two gold rings growing out and fading, and eight rays turning.
                Canvas(Modifier.size(260.dp).clearAndSetSemantics { }) {
                    val hv = halo.value
                    if (hv > 0f && hv < 1f) {
                        for (ring in 0..1) {
                            val t = (hv * 1.3f - ring * 0.3f).coerceIn(0f, 1f)
                            drawCircle(MoriPlusColours.Gold.copy(alpha = 0.6f * (1f - t)), size.minDimension * (0.28f + 0.22f * t),
                                style = Stroke(3.dp.toPx() * (1f - t) + 0.5f))
                        }
                        rotate(hv * 60f) {
                            for (k in 0 until 8) {
                                val a = (PI * 2 * k / 8).toFloat()
                                val r0 = size.minDimension * 0.3f
                                val r1 = size.minDimension * (0.36f + 0.12f * hv)
                                drawLine(MoriPlusColours.GoldLight.copy(alpha = 0.5f * (1f - hv)), center + Offset(cos(a), sin(a)) * r0,
                                    center + Offset(cos(a), sin(a)) * r1, 2.dp.toPx())
                            }
                        }
                    }
                    drawCircle(Brush.radialGradient(listOf(Color(0x66F2C14E), Color.Transparent)), size.minDimension * 0.45f * icon.value.coerceIn(0f, 1f))
                }
                Image(painterResource(R.drawable.ic_launcher_plus_art), null, Modifier.size(132.dp)
                    .graphicsLayer {
                        val v = icon.value
                        alpha = v.coerceIn(0f, 1f)
                        val s = 0.3f + 0.7f * v
                        scaleX = s; scaleY = s
                        rotationY = (1f - v) * 180f
                        cameraDistance = 14f * density
                    }
                    .shadow(24.dp, RoundedCornerShape(34.dp), ambientColor = MoriPlusColours.Gold, spotColor = MoriPlusColours.Gold)
                    .clip(RoundedCornerShape(34.dp)), contentScale = ContentScale.Crop)
            }
            Column(Modifier.graphicsLayer { alpha = words.value.coerceIn(0f, 1f); translationY = (1f - words.value) * 40.dp.toPx() },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                MoriPlusBadge(celebrate = true)
                Text(stringResource(R.string.plus_welcome_title), Modifier.semantics { heading() },
                    style = TextStyle(brush = MoriPlusColours.goldText, fontSize = 28.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center))
                Text(stringResource(R.string.plus_welcome_body), color = Color(0xD9FFFFFF), style = MoriTypography.body, textAlign = TextAlign.Center)
            }
        }
        Text(stringResource(R.string.plus_welcome_ok), Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 40.dp)
            .graphicsLayer { alpha = words.value.coerceIn(0f, 1f) }
            .clip(CircleShape).background(Brush.horizontalGradient(listOf(MoriPlusColours.GoldLight, MoriPlusColours.Gold, MoriPlusColours.GoldDeep)))
            .clickable(role = Role.Button, onClick = onDone).padding(horizontal = 40.dp, vertical = 14.dp),
            color = MoriPlusColours.Night, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}
