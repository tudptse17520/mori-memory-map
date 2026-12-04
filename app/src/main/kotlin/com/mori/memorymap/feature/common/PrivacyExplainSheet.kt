package com.mori.memorymap.feature.common

import com.mori.memorymap.designsystem.MoriBottomSheet
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.view.HapticFeedbackConstants
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.MoriIconTile
import com.mori.memorymap.designsystem.MoriTileHue
import com.mori.memorymap.designsystem.MoriTileIcon
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.moriEntrance
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * "Ai thấy được ký ức này?" (owner request 2026-11-12: "Chỉ mình tôi" must open something, not be a static label). A
 * padlock snaps shut with a spring and a halo, then three plain answers arrive in turn: only me by default, friends
 * only when you share one memory, never public. Facts match the privacy policy and data-safety drafts. Inferred,
 * awaiting approval: not in Figma.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrivacyExplainSheet(onDismiss: () -> Unit) {
    MoriBottomSheet(onDismissRequest = onDismiss,
        containerColor = MoriColorPrimitives.cream) {
        MoriEntranceHost {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ClosingLock(Modifier.size(84.dp))
                Text(stringResource(R.string.privacy_explain_title), Modifier.moriEntrance().semantics { heading() },
                    color = MoriColorPrimitives.globalText, style = MoriTypography.h2, textAlign = TextAlign.Center)
                Answer(R.string.privacy_private, R.string.privacy_explain_me,
                    MoriTileIcon(R.drawable.line_icon_lock, MoriTileHue.Violet))
                Answer(R.string.privacy_explain_friends_title, R.string.privacy_explain_friends,
                    MoriTileIcon(R.drawable.line_icon_users, MoriTileHue.Azure))
                Answer(R.string.privacy_explain_public_title, R.string.privacy_explain_public,
                    MoriTileIcon(R.drawable.line_icon_shield_check, MoriTileHue.Mint))
                val ok = stringResource(R.string.privacy_explain_ok)
                MoriCoreButton(ok, onDismiss, rememberCoreBackdrop(), unavailable = {
                    CoreUnavailableAction(ok, MoriColorPrimitives.warm, onDismiss)
                }, modifier = Modifier.moriEntrance().fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Answer(@StringRes title: Int, @StringRes body: Int, tile: MoriTileIcon) {
    Row(Modifier.moriEntrance(EntranceStyle.Slide).fillMaxWidth().semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
        MoriIconTile(tile)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(title), color = MoriColorPrimitives.globalText, style = MoriTypography.body)
            Text(stringResource(body), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
    }
}

/** A padlock whose shackle drops shut with a bounce, a tick under the hand and a halo of light. Draw-phase only. */
@Composable
private fun ClosingLock(modifier: Modifier) {
    val moving = animatorScale() != 0f
    val shut = remember { Animatable(if (moving) 0f else 1f) }
    val halo = remember { Animatable(if (moving) 0f else 1f) }
    val view = LocalView.current
    LaunchedEffect(Unit) {
        if (shut.value >= 1f) return@LaunchedEffect
        delay(180)
        launch {
            delay(140)
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            halo.animateTo(1f, tween(700))
        }
        shut.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f))
    }
    Canvas(modifier.clearAndSetSemantics { }) {
        val w = size.width
        val bodyW = w * 0.56f
        val bodyH = w * 0.42f
        val left = (w - bodyW) / 2f
        val top = w * 0.46f
        // The halo: a ring that grows and fades once the lock has shut.
        val h = halo.value
        if (h > 0f && h < 1f) {
            drawCircle(MoriColorPrimitives.gold.copy(alpha = 0.45f * (1f - h)), w * (0.32f + 0.2f * h),
                Offset(w / 2f, top + bodyH / 2f), style = Stroke(3.dp.toPx() * (1f - h) + 1f))
        }
        // The shackle: raised and turned aside when open, down in place when shut.
        val s = shut.value
        val stroke = w * 0.075f
        val lift = (1f - s) * w * 0.14f
        val shackleW = bodyW * 0.62f
        rotate((1f - s) * -24f, Offset(left + bodyW / 2f + shackleW / 2f, top)) {
            drawArc(MoriColorPrimitives.deepWarm, 180f, 180f, false,
                Offset(left + (bodyW - shackleW) / 2f, top - shackleW / 2f - lift - w * 0.06f), Size(shackleW, shackleW),
                style = Stroke(stroke, cap = StrokeCap.Round))
            drawLine(MoriColorPrimitives.deepWarm, Offset(left + (bodyW - shackleW) / 2f, top - lift - w * 0.06f),
                Offset(left + (bodyW - shackleW) / 2f, top + stroke / 2f - lift), stroke, StrokeCap.Round)
            drawLine(MoriColorPrimitives.deepWarm, Offset(left + (bodyW + shackleW) / 2f, top - w * 0.06f),
                Offset(left + (bodyW + shackleW) / 2f, top + stroke / 2f), stroke, StrokeCap.Round)
        }
        drawRoundRect(Brush.verticalGradient(listOf(MoriColorPrimitives.gold, MoriColorPrimitives.orange, MoriColorPrimitives.pink),
            top, top + bodyH), Offset(left, top), Size(bodyW, bodyH), CornerRadius(w * 0.1f))
        // Keyhole.
        drawCircle(MoriColorPrimitives.white, w * 0.05f, Offset(w / 2f, top + bodyH * 0.42f))
        drawLine(MoriColorPrimitives.white, Offset(w / 2f, top + bodyH * 0.42f), Offset(w / 2f, top + bodyH * 0.7f),
            w * 0.045f, StrokeCap.Round)
    }
}
