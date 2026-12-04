package com.mori.memorymap.feature.friends.tap

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriPrimaryAction
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.moriPress

/** What the "ready to tap" popup shows for one radio. */
internal enum class RadioReady { Ready, Off, NeedsPermission, Missing }

/** Whether the popup should open when Mori Tap opens: a radio the phone has is off or not allowed. Pure. */
internal fun tapNeedsSetup(nfc: RadioReady, bluetooth: RadioReady): Boolean =
    nfc == RadioReady.Off || bluetooth == RadioReady.Off || bluetooth == RadioReady.NeedsPermission

/**
 * Owner 2026-12-03: opening Mori Tap asks to turn on what touching needs — NFC (the system's own NFC panel: apps may
 * not switch it themselves) and Bluetooth (the nearby-devices permission, then Android's "allow Mori to turn on
 * Bluetooth?" dialog). Each row turns green with a tick when ready; "Xác nhận" closes. The card rises with a spring.
 */
@Composable
internal fun MoriTapReadyPopup(nfc: RadioReady, bluetooth: RadioReady, blePermissions: Array<String>, onChanged: () -> Unit,
    close: () -> Unit) {
    val context = LocalContext.current
    val enableBt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onChanged() }
    val askBt = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        onChanged()
        if (granted.values.all { it }) runCatching { enableBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
    }
    val nfcPanel = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onChanged() }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        val moving = animatorScale() != 0f
        val rise = remember { Animatable(if (moving) 0f else 1f) }
        LaunchedEffect(Unit) { rise.animateTo(1f, spring(dampingRatio = .72f, stiffness = 380f)) }
        Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = close), contentAlignment = Alignment.BottomCenter) {
            Column(Modifier.navigationBarsPadding().padding(14.dp).widthIn(max = 460.dp).fillMaxWidth()
                .graphicsLayer { translationY = (1f - rise.value) * 80.dp.toPx(); alpha = rise.value.coerceIn(0f, 1f) }
                .clip(RoundedCornerShape(30.dp)).background(MoriColorPrimitives.cream)
                .clickable(remember { MutableInteractionSource() }, null) { }.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(72.dp).background(Brush.linearGradient(listOf(Color(0xFF5B7CFF), Color(0xFFB25BFF))), CircleShape),
                    contentAlignment = Alignment.Center) { Text("📲", fontSize = 34.sp) }
                Text(stringResource(R.string.mori_tap_ready_title), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText,
                    style = MoriTypography.h2, textAlign = TextAlign.Center)
                Text(stringResource(R.string.mori_tap_ready_body), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary,
                    textAlign = TextAlign.Center)
                if (nfc != RadioReady.Missing) RadioRow("📡", stringResource(R.string.mori_tap_ready_nfc), nfc, stringResource(R.string.mori_tap_ready_turn_on)) {
                    val panel = if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_NFC) else Intent(Settings.ACTION_NFC_SETTINGS)
                    runCatching { nfcPanel.launch(panel) }.recoverCatching { nfcPanel.launch(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
                }
                if (bluetooth != RadioReady.Missing) RadioRow("🔵", stringResource(R.string.mori_tap_ready_bluetooth), bluetooth,
                    stringResource(if (bluetooth == RadioReady.NeedsPermission) R.string.mori_tap_ready_allow else R.string.mori_tap_ready_turn_on)) {
                    if (bluetooth == RadioReady.NeedsPermission) askBt.launch(blePermissions)
                    else runCatching { enableBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                }
                MoriPrimaryAction(stringResource(R.string.mori_tap_ready_confirm), close, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun RadioRow(glyph: String, title: String, ready: RadioReady, action: String, onTurnOn: () -> Unit) {
    val on = ready == RadioReady.Ready
    val fill by animateColorAsState(if (on) Color(0xFF31C76A).copy(alpha = .14f) else MoriColorPrimitives.surface, tween(260), label = "radioFill")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(fill).border(1.dp, MoriColorPrimitives.hairline, RoundedCornerShape(20.dp))
        .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(glyph, fontSize = 22.sp)
        Column(Modifier.weight(1f)) {
            Text(title, color = MoriColorPrimitives.globalText, style = MoriTypography.body.copy(fontWeight = FontWeight.SemiBold))
            Text(stringResource(when (ready) {
                RadioReady.Ready -> R.string.mori_tap_ready_on
                RadioReady.NeedsPermission -> R.string.mori_tap_ready_needs_permission
                else -> R.string.mori_tap_ready_off
            }), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
        }
        AnimatedContent(on, transitionSpec = { (scaleIn(spring(dampingRatio = .5f)) + fadeIn()).togetherWith(fadeOut()) }, label = "radioState") { ready ->
            if (ready) Box(Modifier.size(32.dp).background(Color(0xFF31C76A), CircleShape), contentAlignment = Alignment.Center) {
                Text("✓", color = Color.White, style = MoriTypography.button)
            } else {
                val press = remember { MutableInteractionSource() }
                Text(action, Modifier.moriPress(press).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(MoriColorPrimitives.orange, MoriColorPrimitives.pink)))
                    .clickable(press, indication = null, role = Role.Button, onClick = onTurnOn).padding(horizontal = 14.dp, vertical = 8.dp),
                    color = Color.White, style = MoriTypography.caption.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}
