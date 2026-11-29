package com.mori.memorymap.feature.memory

import com.mori.memorymap.designsystem.MoriBottomSheet
import com.mori.memorymap.feature.onboarding.GuidedPanel
import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.feature.onboarding.GuideKind
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriPress

/** The words and icon of an audience. */
internal fun audienceLabel(audience: Audience): Int = when (audience) {
    Audience.Private -> R.string.privacy_private
    Audience.CloseFriends -> R.string.audience_close
    Audience.Friends -> R.string.audience_friends
}

internal fun audienceLine(audience: Audience): Int = when (audience) {
    Audience.Private -> R.string.audience_private_line
    Audience.CloseFriends -> R.string.audience_close_line
    Audience.Friends -> R.string.audience_friends_line
}

internal fun audienceIcon(audience: Audience): Int = when (audience) {
    Audience.Private -> com.mori.memorymap.R.drawable.line_icon_lock
    Audience.CloseFriends -> com.mori.memorymap.R.drawable.line_icon_heart
    Audience.Friends -> com.mori.memorymap.R.drawable.line_icon_users
}

/**
 * "Ai xem ký ức này?" (owner 2026-11-16: choosing who sees a memory works for real): only me, close friends, or all
 * friends, each a card that is a radio button; the chosen one has the warm border and a tick that springs in. A tap
 * chooses and closes. [title] says what is being chosen (one memory, or the default for new ones).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudienceSheet(current: Audience, title: Int, onPick: (Audience) -> Unit, onDismiss: () -> Unit) {
    val view = LocalView.current
    MoriBottomSheet(onDismissRequest = onDismiss,
        containerColor = MoriColorPrimitives.cream) {
        GuidedPanel("audience") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 20.dp)
                .verticalScroll(rememberScrollState()).selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(title), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
                Text(stringResource(R.string.audience_sheet_body), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                for (audience in Audience.entries) {
                    val chosen = audience == current
                    val border by animateColorAsState(if (chosen) MoriColorPrimitives.warm else Color.Transparent, MoriMotion.stiff(), label = "audience")
                    val press = remember { MutableInteractionSource() }
                    Row(Modifier.fillMaxWidth().guideAnchor(audienceLabel(audience), audienceLine(audience), GuideKind.Choice).moriPress(press).background(MoriColorPrimitives.surface, RoundedCornerShape(20.dp))
                        .border(2.dp, border, RoundedCornerShape(20.dp))
                        .selectable(chosen, press, indication = null, role = Role.RadioButton) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onPick(audience)
                        }.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.size(44.dp).background(MoriColorPrimitives.softWarm, CircleShape), contentAlignment = Alignment.Center) {
                            Image(painterResource(audienceIcon(audience)), null, Modifier.size(22.dp),
                                colorFilter = ColorFilter.tint(MoriColorPrimitives.warm))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(audienceLabel(audience)), color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                            Text(stringResource(audienceLine(audience)), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                        }
                        AnimatedVisibility(chosen, enter = scaleIn(MoriMotion.stiff()) + fadeIn(), exit = scaleOut() + fadeOut()) {
                            Box(Modifier.size(26.dp).background(MoriColorPrimitives.warm, CircleShape), contentAlignment = Alignment.Center) {
                                Text("✓", color = Color.White, style = MoriTypography.caption)
                            }
                        }
                    }
                }
            }
        }
    }
}
