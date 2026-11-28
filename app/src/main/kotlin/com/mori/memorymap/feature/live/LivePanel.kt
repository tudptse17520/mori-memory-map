package com.mori.memorymap.feature.live

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.friends.Friend
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Opens the map's live panel from elsewhere (Mori+'s "Vị trí trực tiếp" card, 2026-11-17: it used to land on the Friends
 * tab and stop there). In memory only.
 */
object LivePanelRequest {
    private val asked = MutableStateFlow(false)
    val requested: StateFlow<Boolean> = asked.asStateFlow()
    fun request() { asked.value = true }
    fun shown() { asked.value = false }
}

/**
 * "Vị trí trực tiếp" over the main map (owner 2026-11-17: turn it on where it shows, and see friends move on the main
 * map): every friend with what each side agreed and the choice of how long; a friend seen live can be shown and followed
 * on the map. Sharing still needs both to agree.
 */
@Composable
fun LivePanel(state: LiveState, bottomClearance: Dp, onShare: (Friend, LiveSpan?) -> Unit, onShow: (String) -> Unit, onClose: () -> Unit) {
    val moving = animatorScale() != 0f
    val rise = remember { Animatable(if (moving) 1f else 0f) }
    LaunchedEffect(Unit) { rise.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 380f)) }
    val now = remember(state.consents) { System.currentTimeMillis() }
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.66f).dp
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = onClose)) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = bottomClearance)
            .graphicsLayer { translationY = rise.value * 320.dp.toPx(); alpha = 1f - rise.value * 0.6f }
            .clip(RoundedCornerShape(30.dp)).background(MoriColorPrimitives.surface.copy(alpha = 0.97f))
            .clickable(remember { MutableInteractionSource() }, null) {}
            .heightIn(max = maxHeight).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.live_title), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText,
                style = MoriTypography.title)
            Text(stringResource(R.string.live_panel_body), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            if (state.friends.isEmpty()) {
                Text(stringResource(R.string.live_panel_empty), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.body)
            }
            // A consent that could not be saved says so (audit B7): nothing changed on the cloud.
            if (state.shareFailed) Text(stringResource(R.string.live_share_failed), color = MoriColorPrimitives.error,
                style = MoriTypography.caption, modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
            state.friends.forEach { friend ->
                Text(friend.name, color = MoriColorPrimitives.globalText, style = MoriTypography.body, fontWeight = FontWeight.Bold)
                LiveConsentCard(friend, state.consentWith(friend), now) { span -> onShare(friend, span) }
                state.pins.firstOrNull { it.uid == friend.uid }?.let { pin ->
                    Text(stringResource(R.string.live_panel_show, friend.name), Modifier.clip(CircleShape)
                        .background(MoriColorPrimitives.softWarm).clickable(role = Role.Button) { onShow(pin.uid) }
                        .padding(horizontal = 16.dp, vertical = 10.dp), color = MoriColorPrimitives.deepWarm, style = MoriTypography.caption,
                        fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
