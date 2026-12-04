package com.mori.memorymap.feature.friends

import com.mori.memorymap.designsystem.SheetGlyph
import com.mori.memorymap.designsystem.MoriSheetButton
import com.mori.memorymap.designsystem.MoriBottomSheet
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.moriEntrance
import com.mori.memorymap.feature.onboarding.GuidedPanel
import com.mori.memorymap.feature.onboarding.guideAnchor
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.os.Build
import android.os.PersistableBundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import com.google.firebase.FirebaseApp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.memory.formatCaptureDay
import com.mori.memorymap.feature.plus.MoriPlusStatus
import com.mori.memorymap.feature.profile.ProfileExtrasStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun InviteQrIcon(onClick: () -> Unit) {
    val label = stringResource(R.string.invite_qr_mine)
    val ink = MoriColorPrimitives.warm
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(Modifier.size(48.dp).clip(CircleShape).background(MoriColorPrimitives.softWarm)
        .clickable(press, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp)) {
            val unit = size.width / 11
            fun square(x: Int, y: Int, side: Int, outline: Boolean = false) {
                val style = if (outline) androidx.compose.ui.graphics.drawscope.Stroke(unit * .8f)
                    else androidx.compose.ui.graphics.drawscope.Fill
                drawRoundRect(ink, androidx.compose.ui.geometry.Offset(x * unit, y * unit),
                    androidx.compose.ui.geometry.Size(side * unit, side * unit),
                    androidx.compose.ui.geometry.CornerRadius(unit * .38f), style = style)
            }
            for ((x, y) in listOf(1 to 1, 7 to 1, 1 to 7)) {
                square(x, y, 3, true)
                square(x + 1, y + 1, 1)
            }
            square(6, 6, 2); square(9, 7, 1); square(8, 9, 2); square(6, 10, 1)
        }
    }
}

@Composable
internal fun inviteProject(): String? {
    val context = LocalContext.current
    return remember(context) { FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }?.options?.projectId }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InviteQrSheet(vm: InviteViewModel, name: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state by vm.state.collectAsState()
    val project = inviteProject()
    val plus = remember(context) { MoriPlusStatus.of(context) }
    val active by plus.active.collectAsState()
    val visible by plus.showToFriends.collectAsState()
    val extras = remember(context) { ProfileExtrasStore.of(context) }
    val avatarVersion by extras.avatarVersion.collectAsState()
    val subtitle = stringResource(R.string.invite_qr_card_text)
    val invite = state.invite
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(invite?.expiresAtMillis) {
        now = System.currentTimeMillis()
        val remaining = invite?.expiresAtMillis?.minus(now) ?: 0
        if (remaining > 0) { delay(remaining); now = System.currentTimeMillis() }
    }
    val link = invite?.takeIf { it.expiresAtMillis > now }?.let { item ->
        project?.let { InviteCodes.webLink(it, item.code, active && visible) }
    }
    LaunchedEffect(vm, project) { if (project != null) vm.ensureInvite() }
    val bitmap by produceState<Bitmap?>(null, link, name, avatarVersion, subtitle) {
        value = null
        if (link != null) value = inviteQrCard(link, name, extras.avatarFile.takeIf { avatarVersion != 0L }, subtitle)
    }
    val scope = rememberCoroutineScope()
    var feedback by remember(link) { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    fun save(image: Bitmap, document: android.net.Uri? = null) {
        saving = true
        scope.launch {
            feedback = if (saveInviteQr(context, image, document)) R.string.invite_qr_saved else R.string.invite_qr_failed
            saving = false
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) bitmap?.let { save(it, uri) }
    }
    MoriBottomSheet(onDismissRequest = onDismiss, containerColor = MoriColorPrimitives.cream) {
        GuidedPanel("invite-qr") { MoriEntranceHost {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.invite_qr_mine), Modifier.moriEntrance().semantics { heading() },
                    color = MoriColorPrimitives.globalText, style = MoriTypography.h2, textAlign = TextAlign.Center)
                Text(stringResource(R.string.invite_qr_hint), Modifier.moriEntrance(),
                    color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary,
                    textAlign = TextAlign.Center)
                Crossfade(bitmap, Modifier.moriEntrance(EntranceStyle.Pop),
                    animationSpec = MoriMotion.smartAnimate(), label = "Mori invite QR") { card ->
                    if (card != null) Image(card.asImageBitmap(), stringResource(R.string.invite_qr_card_text),
                        Modifier.widthIn(max = 306.dp).fillMaxWidth().guideAnchor(R.string.invite_qr_mine, R.string.guide_qr_use).aspectRatio(InviteQrCardWidth.toFloat() / InviteQrCardHeight)
                            .shadow(13.dp, RoundedCornerShape(26.dp), clip = true))
                    else Box(Modifier.height(84.dp), contentAlignment = Alignment.Center) {
                        if (state.creating || link != null) CircularProgressIndicator(color = MoriColorPrimitives.warm)
                        else Text(stringResource(state.createFailed?.let(::friendsFailureText)
                            ?: if (project == null) R.string.invite_qr_failed else R.string.invite_qr_expired),
                            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                    }
                }
                if (link != null) {
                    val card = bitmap
                    Row(Modifier.widthIn(max = 384.dp).fillMaxWidth().moriEntrance(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        InviteQrAction(QrActionIcon.Save, R.string.invite_qr_save, card != null && !saving, Modifier.weight(1f)) {
                            if (card != null) {
                                if (Build.VERSION.SDK_INT >= 29) save(card) else export.launch("Mori-QR.png")
                            }
                        }
                        InviteQrAction(QrActionIcon.Copy, R.string.invite_copy_link, card != null, Modifier.weight(1f)) {
                            feedback = try {
                                val clip = ClipData.newPlainText("Mori", link)
                                if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply {
                                    putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                                }
                                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                                R.string.invite_link_copied
                            } catch (_: RuntimeException) { R.string.invite_copy_failed }
                        }
                        InviteQrAction(QrActionIcon.Share, R.string.invite_qr_share, card != null && !saving, Modifier.weight(1f)) {
                            if (card != null) scope.launch {
                                if (!shareInviteQr(context, card, link)) feedback = R.string.invite_qr_failed
                            }
                        }
                    }
                    if (invite != null) Text(stringResource(R.string.friends_code_valid, formatCaptureDay(invite.expiresAtMillis, full = true)),
                        color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption, textAlign = TextAlign.Center)
                }
                if (!state.creating && project != null) {
                    val action = if (link == null) R.string.friends_create_code else R.string.invite_qr_new
                    MoriSheetButton(stringResource(action), vm::createInvite, Modifier.guideAnchor(action),
                        enabled = !saving, glyph = SheetGlyph.Plus)
                }
                feedback?.let { Text(stringResource(it), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MoriColorPrimitives.globalText, style = MoriTypography.caption) }
            }
        } }
    }
}

private enum class QrActionIcon { Save, Copy, Share }

@Composable
private fun InviteQrAction(icon: QrActionIcon, label: Int, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = MoriColorPrimitives.warm.copy(alpha = if (enabled) 1f else .44f)
    Column(modifier.guideAnchor(label, enabled = enabled).clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 2.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(MoriColorPrimitives.softWarm), contentAlignment = Alignment.Center) {
            when (icon) {
                QrActionIcon.Copy -> Icon(painterResource(R.drawable.line_icon_copy), null, Modifier.size(22.dp), tint = color)
                QrActionIcon.Save, QrActionIcon.Share -> Canvas(Modifier.size(23.dp)) {
                    val u = size.minDimension / 24f
                    val share = icon == QrActionIcon.Share
                    val y = if (share) 3f else 15f
                    val direction = if (share) 1f else -1f
                    drawLine(color, Offset(12f * u, 3f * u), Offset(12f * u, 15f * u), 2f * u, StrokeCap.Round)
                    for (s in listOf(-1f, 1f)) {
                        drawLine(color, Offset(12f * u, y * u), Offset((12f + s * 4f) * u, (y + direction * 4f) * u), 2f * u, StrokeCap.Round)
                    }
                    drawRoundRect(color, Offset(4f * u, 17f * u), Size(16f * u, 4f * u), CornerRadius(2f * u), style = Stroke(1.7f * u))
                }
            }
        }
        Text(stringResource(label), color = MoriColorPrimitives.globalText.copy(alpha = if (enabled) 1f else .53f),
            style = MoriTypography.caption, textAlign = TextAlign.Center)
    }
}
