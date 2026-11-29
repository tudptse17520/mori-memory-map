package com.mori.memorymap.feature.live

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.friends.Friend
import com.mori.memorymap.feature.memory.capsuleMetres
import com.mori.memorymap.feature.plus.formatDistance

private val LiveGradient = Brush.linearGradient(listOf(Color(0xFF3EE6B0), Color(0xFF2F6BFF)))

/**
 * "Vị trí trực tiếp" with one friend (Friend / Manage): what each side agreed to, and the choice of how long — an hour,
 * until tonight, always — or off. Both must agree before either sees the other.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LiveConsentCard(friend: Friend, consent: LiveConsent?, now: Long, onShare: (LiveSpan?) -> Unit) {
    val view = LocalView.current
    val mine = consent?.mine(now) == true
    val theirs = consent?.theirs(now) == true
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MoriColorPrimitives.surface.copy(alpha = 0.92f))
        .padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LiveDot(mine && theirs)
            Text(stringResource(R.string.live_title), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText,
                style = MoriTypography.title)
        }
        Text(stringResource(when {
            mine && theirs -> R.string.live_status_mutual
            mine -> R.string.live_status_waiting
            theirs -> R.string.live_status_invited
            else -> R.string.live_status_off
        }, friend.name), color = if (mine && theirs) MoriColorPrimitives.deepWarm else MoriColorPrimitives.globalSecondaryText,
            style = MoriTypography.secondary, fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.live_body), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((span, label) in listOf(LiveSpan.Hour to R.string.live_hour, LiveSpan.Today to R.string.live_today,
                LiveSpan.Always to R.string.live_always)) {
                Text(stringResource(label), Modifier.clip(CircleShape).background(MoriColorPrimitives.softWarm)
                    .clickable(role = Role.Button) { view.performHapticFeedback(HapticFeedbackConstants.CONFIRM); onShare(span) }
                    .padding(horizontal = 14.dp, vertical = 8.dp), color = MoriColorPrimitives.deepWarm, style = MoriTypography.caption)
            }
            if (mine) Text(stringResource(R.string.live_off), Modifier.clip(CircleShape).background(MoriColorPrimitives.hairline)
                .clickable(role = Role.Button) { onShare(null) }.padding(horizontal = 14.dp, vertical = 8.dp),
                color = MoriColorPrimitives.globalText, style = MoriTypography.caption)
        }
    }
}

/** A small live mark: green and breathing once when both share, grey otherwise. */
@Composable
private fun LiveDot(on: Boolean) {
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(on) { if (on) repeat(3) { pulse.snapTo(0f); pulse.animateTo(1f, androidx.compose.animation.core.tween(900)) } }
    Canvas(Modifier.size(16.dp)) {
        val c = if (on) Color(0xFF3EE6B0) else Color(0xFFB8B0AA)
        if (on && pulse.value < 1f) drawCircle(c.copy(alpha = 0.5f * (1f - pulse.value)), size.minDimension / 2 * (0.6f + pulse.value))
        drawCircle(c, size.minDimension / 4)
    }
}

/**
 * A friend's card on the map: name, moving at what speed or staying put, how fresh, how far, and "Theo dõi" (the
 * camera follows) with "Tự bám khi di chuyển". Rises in with a spring.
 */
@Composable
fun LiveFriendCard(pin: LiveFriendPin, here: Pair<Double, Double>?, now: Long, following: Boolean, autoFollow: Boolean,
    onFollow: () -> Unit, onAuto: () -> Unit, onClose: () -> Unit, modifier: Modifier) {
    val rise = remember(pin.uid) { Animatable(0f) }
    LaunchedEffect(pin.uid) { rise.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 380f)) }
    Column(modifier.graphicsLayer { translationY = (1f - rise.value) * 120.dp.toPx(); alpha = rise.value }
        .clip(RoundedCornerShape(24.dp)).background(MoriColorPrimitives.surface.copy(alpha = 0.97f)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.hsv(pin.hue, 0.55f, 0.9f)), contentAlignment = Alignment.Center) {
                Text(pin.name.take(1).uppercase(), color = Color.White, style = MoriTypography.title)
            }
            Column(Modifier.weight(1f)) {
                Text(pin.name, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                val motion = if (pin.moving) stringResource(R.string.live_moving, kmh(pin.speed) ?: 0) else stringResource(R.string.live_still)
                val minutes = ((now - pin.atMillis) / 60_000).toInt()
                val fresh = if (minutes <= 0) stringResource(R.string.live_just_now) else stringResource(R.string.live_ago, minutes)
                Text("$motion · ${stringResource(R.string.live_updated, fresh)}", color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.caption)
                here?.let { (lat, lon) ->
                    Text(stringResource(R.string.live_away, formatDistance(capsuleMetres(lat, lon, pin.latitude, pin.longitude))),
                        color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
                }
            }
            Text("✕", Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClose).padding(8.dp),
                color = MoriColorPrimitives.globalSecondaryText)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(if (following) R.string.live_following else R.string.live_follow), Modifier.clip(CircleShape)
                .background(if (following) LiveGradient else Brush.linearGradient(listOf(MoriColorPrimitives.softWarm, MoriColorPrimitives.softWarm)))
                .clickable(role = Role.Button, onClick = onFollow).padding(horizontal = 18.dp, vertical = 10.dp),
                color = if (following) Color.White else MoriColorPrimitives.deepWarm, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.live_auto), Modifier.weight(1f), color = MoriColorPrimitives.globalText, style = MoriTypography.caption)
            Switch(autoFollow, { onAuto() })
        }
    }
}
