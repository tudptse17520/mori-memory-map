package com.mori.memorymap.feature.friends.tap

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.friends.FriendAvatar
import com.mori.memorymap.feature.friends.Heading
import com.mori.memorymap.feature.friends.Secondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val approachMillis = 1_020
private const val retreatMillis = 1_180
private const val contactPauseMillis = 100L

@Composable
internal fun TapIllustrationPanel(content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(MoriShapes.radius24)
    val background = lerp(MoriColorPrimitives.surface, MoriColorPrimitives.softWarm, .81f)
    Box(Modifier.fillMaxWidth().clip(shape).background(background),
        contentAlignment = Alignment.Center, content = content)
}

@Composable
internal fun TapPhones(repeatApproach: Boolean, exchanging: Boolean, animate: Boolean) {
    val ink = MoriColorPrimitives.warm
    val illustration = remember { TapHandIllustration() }
    val left = TapHandPalette(
        Color(0xFFC19A8F), Color(0xFFA4776C), lerp(Color(0xFFD8DDE5), ink, .17f),
        lerp(Color(0xFFF0F2F5), ink, .08f), Color(0xFF3A4150), lerp(Color(0xFF253A60), ink, .54f),
    )
    val right = TapHandPalette(
        Color(0xFF9C7769), Color(0xFF7F5B51), lerp(Color(0xFF283143), ink, .16f),
        lerp(Color(0xFF505969), ink, .20f), Color(0xFF182133),
        lerp(Color.White, ink, .34f),
    )
    val movement = animate && animatorScale() != 0f
    val looping = movement && repeatApproach && !exchanging
    val restingPose = if (exchanging) 1f else .46f
    val approach = remember { Animatable(if (looping) .22f else restingPose) }
    LaunchedEffect(movement, looping, exchanging) {
        when {
            !movement -> approach.snapTo(restingPose)
            exchanging -> approach.animateTo(1f, tween(MoriMotion.PAGE_MILLIS, easing = MoriMotion.EmphasizedDecelerate))
            looping -> while (isActive) {
                approach.animateTo(.82f, tween(approachMillis, easing = FastOutSlowInEasing))
                delay(contactPauseMillis)
                approach.animateTo(.22f, tween(retreatMillis, easing = FastOutSlowInEasing))
            }
            else -> approach.animateTo(restingPose, MoriMotion.stiff())
        }
    }
    val pulse = if (looping) {
        rememberInfiniteTransition(label = "tapSignal").animateFloat(
            0f, 1f, infiniteRepeatable(tween(approachMillis + contactPauseMillis.toInt() + retreatMillis,
                easing = LinearEasing)), label = "wave",
        )
    } else remember { mutableFloatStateOf(0f) }
    TapIllustrationPanel {
        Canvas(Modifier.fillMaxWidth().height(216.dp)) {
            val unit = minOf(size.width / 338f, size.height / 209f)
            val origin = Offset(center.x, size.height * .45f)
            val signalCenter = origin - Offset(0f, 12f * unit)
            val progress = approach.value
            val halfGap = (65f - 32f * progress) * unit
            drawCircle(ink.copy(alpha = .08f), 65f * unit, signalCenter)
            for (ring in 0..1) {
                val wave = (pulse.value + ring * .5f) % 1f
                drawCircle(ink.copy(alpha = if (looping) (.31f * (1f - wave)) else .22f),
                    (24f + 38f * wave) * unit, signalCenter, style = Stroke(1.5f * unit))
            }
            illustration.draw(this, origin - Offset(halfGap, 0f), unit, right = false,
                approach = progress, signal = progress, palette = left)
            illustration.draw(this, origin + Offset(halfGap, 0f), unit, right = true,
                approach = progress, signal = progress, palette = right)
            if (exchanging) {
                val strength = ((progress - .78f) / .22f).coerceIn(0f, 1f)
                drawCircle(ink.copy(alpha = .42f * strength), 13f * unit, signalCenter, style = Stroke(1.7f * unit))
                drawCircle(ink.copy(alpha = strength), 3f * unit, signalCenter)
            }
        }
    }
}

@Composable
internal fun TapAvatars(match: TapMatch, linked: Boolean, progress: () -> Float = { 0f }) {
    val ink = MoriColorPrimitives.warm
    val surface = MoriColorPrimitives.surface
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, MoriMotion.stiff()) }
    val connection = animateFloatAsState(if (linked) 1f else 0f, MoriMotion.stiff(), label = "tapLink")
    Box(Modifier.fillMaxWidth().height(142.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val celebration = progress()
            val linkedWidth = (56f - (connection.value * 8f + celebration * 13f)).dp.toPx()
            drawCircle(ink.copy(alpha = .08f), 65.dp.toPx())
            drawLine(ink.copy(alpha = .22f * connection.value),
                center - Offset(linkedWidth, 0f), center + Offset(linkedWidth, 0f), 9.dp.toPx(), StrokeCap.Round)
            drawLine(ink.copy(alpha = .58f * connection.value),
                center - Offset(linkedWidth, 0f), center + Offset(linkedWidth, 0f), 2.dp.toPx(), StrokeCap.Round)
            if (celebration > 0f && celebration < 1f) {
                val fade = (1f - celebration)
                val color = ink.copy(alpha = .50f * fade)
                for (side in -1..1 step 2) {
                    val ringCenter = center + Offset(side * linkedWidth, 0f)
                    drawCircle(color, (34f + celebration * 23f).dp.toPx(), ringCenter,
                        style = Stroke(1.4.dp.toPx()))
                }
                for (index in 0..7) {
                    val angle = (index + .5) * PI / 4
                    val ray = center + Offset(cos(angle).toFloat() * (62f + 39f * celebration).dp.toPx(),
                        sin(angle).toFloat() * (33f + 23f * celebration).dp.toPx())
                    val extent = (if (index % 2 == 0) 3.dp else 1.5.dp).toPx()
                    drawLine(color, ray - Offset(extent, 0f), ray + Offset(extent, 0f),
                        1.25.dp.toPx(), StrokeCap.Round)
                    drawLine(color, ray - Offset(0f, extent), ray + Offset(0f, extent),
                        1.25.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        TapAvatar(match.mine, surface, -1f, { reveal.value }, { connection.value }, progress)
        TapAvatar(match.theirs, surface, 1f, { reveal.value }, { connection.value }, progress)
    }
}

@Composable
private fun TapAvatar(
    person: TapPerson, surface: Color, side: Float, reveal: () -> Float, link: () -> Float, success: () -> Float,
) {
    FriendAvatar(person.name, person.avatar, 0L, 70.dp, Modifier.graphicsLayer {
        alpha = reveal().coerceIn(0f, 1f)
        scaleX = .90f + .10f * reveal()
        scaleY = scaleX
        translationX = side * (53f + (1f - reveal()) * 8f - link() * 8f - success() * 14f).dp.toPx()
    }.border(2.dp, surface, CircleShape))
}

@Composable
internal fun TapSuccess(
    match: TapMatch, visible: Boolean, pending: Boolean, playOnce: () -> Boolean, haptic: () -> Unit,
) {
    val reduced = animatorScale() == 0f
    val stage = remember { Animatable(if (pending && !reduced) 0f else 1f) }
    LaunchedEffect(visible, reduced) {
        if (visible && playOnce()) {
            haptic()
            if (!reduced) {
                stage.snapTo(0f)
                stage.animateTo(1f, tween(1_180, easing = LinearEasing))
            }
        } else stage.snapTo(1f)
    }
    val checkVisible by remember { derivedStateOf { stage.value > .48f } }
    val check = animateFloatAsState(if (checkVisible) 1f else 0f, MoriMotion.soft(), label = "tapCheck")
    val ink = MoriColorPrimitives.warm
    val surface = MoriColorPrimitives.surface
    TapIllustrationPanel {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TapAvatars(match, linked = true) { MoriMotion.EmphasizedDecelerate.transform(stage.value) }
            TapConfetti(pending && !reduced, Modifier.matchParentSize())
            Canvas(Modifier.align(Alignment.BottomCenter).size(32.dp).graphicsLayer {
                scaleX = check.value
                scaleY = check.value
            }.background(surface, CircleShape).border(1.dp, ink.copy(alpha = .28f), CircleShape)) {
                drawLine(ink, center + Offset(-6.dp.toPx(), 0f), center + Offset(-2.dp.toPx(), 4.dp.toPx()),
                    2.dp.toPx(), StrokeCap.Round)
                drawLine(ink, center + Offset(-2.dp.toPx(), 4.dp.toPx()), center + Offset(7.dp.toPx(), -5.dp.toPx()),
                    2.dp.toPx(), StrokeCap.Round)
            }
        }
    }
    Box(staged(.58f) { stage.value }) { Heading(stringResource(R.string.mori_tap_success)) }
    Secondary(stringResource(R.string.mori_tap_success_body), staged(.75f) { stage.value })
}

private fun staged(start: Float, stage: () -> Float) = Modifier.graphicsLayer {
    alpha = ((stage() - start) / (1f - start)).coerceIn(0f, 1f)
    translationY = (1f - alpha) * 8.dp.toPx()
}
