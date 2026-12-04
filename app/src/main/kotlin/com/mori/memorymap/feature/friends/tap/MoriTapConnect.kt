package com.mori.memorymap.feature.friends.tap

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.feature.friends.FriendAvatar
import kotlin.math.cos
import kotlin.math.sin

private val Night = Brush.verticalGradient(listOf(Color(0xFF141233), Color(0xFF2A1E5C), Color(0xFF3B1F5E)))
private val Spark = Brush.horizontalGradient(listOf(Color(0xFFFFB86B), Color(0xFFFF6FA5), Color(0xFF9B7BFF)))

/**
 * The connection moment (owner 2026-12-03: "giao diện… khi kết nối với bạn bè và popup lên để kết bạn kèm nhiều hiệu ứng…
 * chuyên nghiệp, sang trọng"): a full-screen night card; the two profiles fly in from each side on a spring and meet,
 * an energy line between them; each side's answer as a chip; "Kết bạn" in a warm gradient and "Để sau". While the other
 * person has not answered, the line pulses (only while waiting); everything else plays once.
 */
@Composable
internal fun TapConnectPopup(match: TapMatch, busy: Boolean, notice: String?, onConfirm: () -> Unit, onCancel: () -> Unit) {
    Dialog(onDismissRequest = { if (!busy) onCancel() }, DialogProperties(usePlatformDefaultWidth = false)) {
        val moving = animatorScale() != 0f
        val enter = remember { Animatable(if (moving) 0f else 1f) }
        LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = .62f, stiffness = 240f)) }
        val waiting = match.iConfirmed && !match.theyConfirmed
        val pulse = if (waiting && moving) rememberInfiniteTransition(label = "tapWait").animateFloat(.35f, 1f,
            infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "tapPulse").value else 1f
        Box(Modifier.fillMaxSize().background(Night), contentAlignment = Alignment.Center) {
            // A soft glow behind the meeting point.
            Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
                val c = Offset(size.width / 2, size.height * .36f)
                drawCircle(Brush.radialGradient(listOf(Color(0x66FF6FA5), Color(0x229B7BFF), Color.Transparent), c, size.minDimension * .55f),
                    radius = size.minDimension * .55f * (.8f + .2f * enter.value), center = c)
            }
            Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().statusBarsPadding().navigationBarsPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Text(stringResource(R.string.mori_tap_detected), color = Color.White.copy(alpha = .75f), style = MoriTypography.secondary)
                Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxWidth().height(12.dp).clearAndSetSemantics { }) {
                        val half = size.width * .22f * enter.value
                        drawLine(Spark, Offset(size.width / 2 - half, size.height / 2), Offset(size.width / 2 + half, size.height / 2),
                            strokeWidth = 4.dp.toPx() * pulse, cap = StrokeCap.Round, alpha = .4f + .6f * pulse)
                        for (i in 0 until 6) {
                            val a = i * 1.047f + enter.value * 3f
                            drawCircle(Color.White.copy(alpha = .6f * pulse), 2.dp.toPx(),
                                Offset(size.width / 2 + cos(a) * 14.dp.toPx(), size.height / 2 + sin(a) * 10.dp.toPx()))
                        }
                    }
                    ProfileCard(match.mine.name, match.mine.avatar, stringResource(R.string.mori_tap_you), match.iConfirmed, side = -1f, enter = { enter.value },
                        modifier = Modifier.align(Alignment.CenterStart))
                    ProfileCard(match.theirs.name, match.theirs.avatar, match.theirs.name, match.theyConfirmed, side = 1f, enter = { enter.value },
                        modifier = Modifier.align(Alignment.CenterEnd))
                }
                AnimatedContent(match.iConfirmed, transitionSpec = { fadeIn(tween(250)).togetherWith(fadeOut(tween(150))) }, label = "tapTitle") { mine ->
                    Text(stringResource(if (mine) R.string.mori_tap_wait_consent else R.string.mori_tap_review, match.theirs.name),
                        Modifier.semantics { heading() }, color = Color.White, style = MoriTypography.h2, textAlign = TextAlign.Center)
                }
                Text(stringResource(if (busy) R.string.mori_tap_confirming else if (match.theyConfirmed) R.string.mori_tap_peer_yes
                    else R.string.mori_tap_peer_waiting), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = Color.White.copy(alpha = .78f), style = MoriTypography.secondary, textAlign = TextAlign.Center)
                if (notice != null) Text(notice, Modifier.fillMaxWidth().background(Color.White.copy(alpha = .1f), RoundedCornerShape(16.dp))
                    .padding(12.dp), color = Color.White, style = MoriTypography.secondary)
                if (!match.iConfirmed) GlowButton(stringResource(R.string.mori_tap_confirm), enabled = !busy, onClick = onConfirm)
                val press = remember { MutableInteractionSource() }
                Text(stringResource(if (match.iConfirmed) R.string.mori_tap_cancel else R.string.mori_tap_decline),
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).moriPress(press).clip(CircleShape)
                        .border(1.dp, Color.White.copy(alpha = .3f), CircleShape)
                        .clickable(press, indication = null, enabled = !busy, role = Role.Button, onClick = onCancel).padding(vertical = 14.dp),
                    color = Color.White, style = MoriTypography.button, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ProfileCard(name: String, avatar: ByteArray?, caption: String, confirmed: Boolean, side: Float, enter: () -> Float, modifier: Modifier) {
    Column(modifier.width(138.dp).graphicsLayer {
        val e = enter()
        translationX = side * (1f - e) * 160.dp.toPx()
        rotationZ = side * (1f - e) * 12f
        alpha = e.coerceIn(0f, 1f)
    }.shadow(18.dp, RoundedCornerShape(26.dp), ambientColor = Color(0xFF9B7BFF), spotColor = Color(0xFF9B7BFF))
        .clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = .1f))
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .45f), Color.White.copy(alpha = .08f))), RoundedCornerShape(26.dp))
        .padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(80.dp).background(Spark, CircleShape).padding(3.dp)) { FriendAvatar(name, avatar, 0L, 74.dp) }
        Text(caption, color = Color.White, style = MoriTypography.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        AnimatedContent(confirmed, transitionSpec = { fadeIn(tween(220)).togetherWith(fadeOut(tween(120))) }, label = "tapSide") { yes ->
            Text(stringResource(if (yes) R.string.mori_tap_side_yes else R.string.mori_tap_side_waiting),
                Modifier.clip(CircleShape).background(if (yes) Color(0xFF31C76A) else Color.White.copy(alpha = .14f))
                    .padding(horizontal = 10.dp, vertical = 4.dp), color = Color.White, style = MoriTypography.caption)
        }
    }
}

@Composable
private fun GlowButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Text(label, Modifier.fillMaxWidth().heightIn(min = 54.dp).moriPress(press)
        .shadow(14.dp, CircleShape, ambientColor = Color(0xFFFF6FA5), spotColor = Color(0xFFFF6FA5)).clip(CircleShape)
        .background(Spark, alpha = if (enabled) 1f else .5f)
        .clickable(press, indication = null, enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 16.dp),
        color = Color.White, style = MoriTypography.button.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.Center)
}

/** A one-time burst of confetti over [modifier]'s box (about 1.8 s), then nothing is drawn. */
@Composable
internal fun TapConfetti(play: Boolean, modifier: Modifier) {
    if (!play || animatorScale() == 0f) return
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(1_800, easing = LinearEasing)) }
    val colors = remember { listOf(Color(0xFFFFB86B), Color(0xFFFF6FA5), Color(0xFF9B7BFF), Color(0xFF4FC3F7), Color(0xFF31C76A)) }
    Canvas(modifier.clearAndSetSemantics { }) {
        val p = t.value
        if (p >= 1f) return@Canvas
        val origin = Offset(size.width / 2, size.height * .3f)
        for (i in 0 until 46) {
            val a = (i * 137.5f) * (Math.PI / 180f).toFloat()
            val speed = size.minDimension * (.35f + (i % 7) * .07f)
            val x = origin.x + cos(a) * speed * p
            val y = origin.y + sin(a) * speed * p * .8f + p * p * size.height * .45f
            val alpha = (1f - p).coerceIn(0f, 1f)
            val w = (5 + i % 4).dp.toPx()
            drawRect(colors[i % colors.size].copy(alpha = alpha), topLeft = Offset(x, y),
                size = androidx.compose.ui.geometry.Size(w, w * .55f))
        }
    }
}
