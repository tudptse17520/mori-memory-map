package com.mori.memorymap.feature.capture

import com.mori.memorymap.feature.onboarding.guideAnchor

import com.mori.memorymap.feature.memory.MemoryRecipients
import com.mori.memorymap.feature.memory.MemoryRecipientSheet
import com.mori.memorymap.feature.memory.Audience
import com.mori.memorymap.designsystem.moriPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.mori.memorymap.designsystem.MoriSheetAction
import com.mori.memorymap.designsystem.MoriActionSheet
import com.mori.memorymap.designsystem.MoriMotion
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.memory.MemoryComposerViewModel
import com.mori.memorymap.feature.memory.SavingMemoryScreen
import com.mori.memorymap.feature.memory.formatCaptureDay
import com.mori.memorymap.feature.memory.formatCaptureTime

/** Where B.4 Photo Preview 32:523 leads besides save/back (prototype reactions). */
enum class PreviewDestination { AddToMemory, CreateMemory }

/**
 * B.4 Photo Preview 32:523 (owner change 2026-11-04: the photo in a 3:4 card above the sheet, not full-bleed): date,
 * privacy, actions. "Lưu" saves the
 * photo as a memory (B.6 while writing); "Chụp lại" and Back discard it and return to the camera. The location line of
 * Figma ("Thủ Đức, TP.HCM") is not shown: no place is known (no geocoding service, nothing attached yet).
 */
@Composable
internal fun PhotoPreviewScreen(
    viewModel: MemoryComposerViewModel,
    onRetake: () -> Unit,
    recipients: MemoryRecipients,
    onSaved: () -> Unit,
    onMissing: () -> Unit,
    onNavigate: (PreviewDestination) -> Unit,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(state.capturedAtMillis) { if (state.capturedAtMillis == null) onMissing() }
    val recipientState by recipients.state.collectAsState()
    MemoryRecipientSheet(recipients, state.saved, state.location != null, stageOnly = true, onAddPlace = {
        recipients.dismiss(); onNavigate(PreviewDestination.CreateMemory)
    }) { viewModel.save(withDetails = false) }
    LaunchedEffect(state.saved, recipientState.group) {
        state.saved?.let { if (recipientState.group == null) onSaved() else recipients.saved(it) }
    }
    LaunchedEffect(state.saveFailed, recipientState.waitingForSave) {
        if (state.saveFailed) recipients.saveFailed()
    }
    val retake = { viewModel.discard(); onRetake() }
    BackHandler(enabled = !state.saving, onBack = retake)
    val at = state.capturedAtMillis ?: return
    val density = LocalDensity.current
    val screenPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.roundToPx() }
    // Read the pending file once: saving moves it into the memory store, and B.6 shows this decoded bitmap.
    val file = remember { viewModel.photo() }
    // A held shutter recorded a clip: it plays here in a loop, its first frame being the photo that is saved with it.
    val clip = remember { viewModel.video() }
    val bitmap = rememberThumbnail(file, screenPx)
    if (state.saving || state.saved != null) {
        SavingMemoryScreen(bitmap, state.audience)
        return
    }
    val cover = foldCameraDisplay().compact
    val safe = WindowInsets.safeDrawing
    val statusTop = with(density) { (if (cover) safe else WindowInsets.statusBars).getTop(this).toDp() }
    val navBottom = with(density) { (if (cover) safe else WindowInsets.navigationBars).getBottom(this).toDp() }
    // Owner request 2026-11-04: the photo is not full-screen. It sits in a 3:4 card where the viewfinder was (same
    // side margin and corner as the camera card), shown whole (the capture is the card's 3:4 frame, so nothing is
    // cropped away and the framing matches what the viewfinder showed), with the sheet below it. Entrance: the card
    // settles from 94 % with the soft spring and fades in, the sheet rises; animator scale 0 shows the end state.
    val enter = remember { Animatable(0f) }
    var options by remember { mutableStateOf(false) }
    val draft = recipientState.draft
    val save = { viewModel.save(withDetails = false) }
    val send = {
        if (draft == null) recipients.open(Audience.Friends, null)
        else recipients.sendDraft(state.location != null, save)
    }
    // A clip cannot be added to another memory yet (audit B3): the action is offered for photos only.
    val addLabel = stringResource(R.string.preview_add_to_memory)
    if (options) {
        MoriActionSheet(stringResource(R.string.preview_more), listOf(
            MoriSheetAction(stringResource(R.string.preview_create_memory)) { onNavigate(PreviewDestination.CreateMemory) },
            MoriSheetAction(stringResource(R.string.preview_add_to_memory)) { onNavigate(PreviewDestination.AddToMemory) },
            MoriSheetAction(stringResource(R.string.preview_retake), destructive = true, onClick = retake),
        ).filter { clip == null || it.label != addLabel }, onDismiss = { options = false })
    }
    LaunchedEffect(Unit) { enter.animateTo(1f, MoriMotion.soft()) }
    BoxWithConstraints(Modifier.fillMaxSize().background(MoriColorPrimitives.cream)) {
      val panelHeight = maxHeight * if (cover) .39f else .62f
      val gap = if (cover) 6.dp else 12.dp
      val narrow = maxWidth < 340.dp
      Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(statusTop + 8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            PreviewIconButton(R.drawable.preview_icon_back, stringResource(R.string.preview_back_to_camera), retake)
            PreviewIconButton(R.drawable.preview_icon_more, stringResource(R.string.preview_more)) {
                options = true // owner request 2026-11-04: an options sheet instead of "chưa có"
            }
        }
        Spacer(Modifier.height(gap))
        // Audit B11: a held shutter recorded a clip, so the preview is described as a video.
        val photoDescription = stringResource(if (clip != null) R.string.preview_video else R.string.preview_photo)
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = PreviewSide), contentAlignment = Alignment.TopCenter) {
            // The photo's own shape (UI20 5: the camera can save 3:4, 9:16, 1:1, 16:9 …); 3:4 until it is decoded.
            val shape = bitmap?.let { it.width.toFloat() / it.height.coerceAtLeast(1) } ?: (3f / 4f)
            Box(Modifier.aspectRatio(shape, matchHeightConstraintsFirst = shape < 1f)
                .graphicsLayer {
                    val t = enter.value
                    scaleX = 0.94f + 0.06f * t; scaleY = 0.94f + 0.06f * t
                    alpha = t.coerceIn(0f, 1f)
                }
                .clip(RoundedCornerShape(PreviewRadius)).background(MoriColorPrimitives.cameraText)
                .semantics { contentDescription = photoDescription }) {
                if (clip != null) {
                    ClipPlayer(clip, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                } else if (bitmap != null) {
                    Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
            }
        }
        Spacer(Modifier.height(gap))
        val sheet = RoundedCornerShape(MoriShapes.radius32)
        CameraSurfaceBox(CameraSurface.Sheet, sheet, Modifier.fillMaxWidth().padding(horizontal = PreviewSide)
            .padding(bottom = maxOf(navBottom, 8.dp)).graphicsLayer {
                translationY = (1f - enter.value) * 48.dp.toPx()
            }) {
            Column(Modifier.fillMaxWidth().heightIn(max = panelHeight + 54.dp)
                .padding(if (cover) 9.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
              Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(gap)) {
                val audience = @Composable {
                    PrivacyPill(draft?.group ?: state.audience, onPick = { group ->
                        if (group == Audience.Private) recipients.keepPrivate() else recipients.open(group, null)
                    })
                }
                val date = @Composable {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(formatCaptureDay(at), style = MoriTypography.caption, color = MoriColorPrimitives.cameraSecondaryText)
                        Text(formatCaptureTime(at), style = MoriTypography.title, color = MoriColorPrimitives.cameraText,
                            modifier = Modifier.semantics { heading() })
                    }
                }
                if (!cover && (density.fontScale > 1.3f || narrow)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { date(); audience() }
                } else if (!cover) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).padding(end = 10.dp)) { date() }
                        audience()
                    }
                }
                if (cover) Box(Modifier.align(Alignment.CenterHorizontally)) { audience() }
                if (draft != null) {
                    val summary = if (draft.includeLocation && state.location != null) R.string.recipient_pin else R.string.recipient_no_pin
                    Text(stringResource(summary), style = MoriTypography.caption, color = MoriColorPrimitives.cameraSecondaryText)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreviewAction(CameraSurface.PreviewAction, R.drawable.preview_icon_retake, R.string.preview_retake,
                        MoriColorPrimitives.cameraAction, Modifier.weight(1f), onClick = retake)
                    PreviewAction(CameraSurface.PreviewAction, R.drawable.preview_icon_save, R.string.preview_save_private,
                        MoriColorPrimitives.cameraAction, Modifier.weight(1f), onClick = { recipients.keepPrivate(); save() })
                }
                val extraShape = RoundedCornerShape(18.dp)
                val divider = MoriColorPrimitives.cameraSecondaryText.copy(alpha = .16f)
                if (!cover) Column(Modifier.fillMaxWidth().clip(extraShape).border(1.dp, divider, extraShape)) {
                    if (clip == null) {
                        PreviewLink(R.drawable.preview_icon_add, R.string.preview_add_to_memory) {
                            onNavigate(PreviewDestination.AddToMemory)
                        }
                        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(divider))
                    }
                    PreviewLink(R.drawable.preview_icon_retake, R.string.preview_create_memory) {
                        onNavigate(PreviewDestination.CreateMemory)
                    }
                }
                if (state.saveFailed) {
                    Text(stringResource(R.string.memory_save_failed), Modifier.fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite }, color = MoriColorPrimitives.cameraAction,
                        style = MoriTypography.caption)
                }
              }
              val sendLabel = if (draft == null) stringResource(R.string.recipient_send)
                  else pluralStringResource(R.plurals.recipient_send_to, draft.viewers.size, draft.viewers.size)
              com.mori.memorymap.designsystem.MoriPrimaryAction(sendLabel, send,
                  Modifier.fillMaxWidth(), icon = R.drawable.line_icon_send)
            }
        }
      }
    }
}

@Composable
private fun PreviewLink(icon: Int, label: Int, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val ink = MoriColorPrimitives.cameraAction
    Row(Modifier.fillMaxWidth().heightIn(min = 45.dp).guideAnchor(label).moriPress(source)
        .clickable(source, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painterResource(icon), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(ink))
        Text(stringResource(label), modifier = Modifier.weight(1f), color = MoriColorPrimitives.cameraText, style = MoriTypography.button)
        Image(painterResource(R.drawable.preview_icon_chevron_right), null, Modifier.size(14.dp), colorFilter = ColorFilter.tint(ink))
    }
}

/** Camera / Icon Button (Surface=Dark) 44 dp, no separate 48 dp slot in the preview top navigation. */
@Composable
private fun PreviewIconButton(icon: Int, label: String, onClick: () -> Unit) {
    CameraSurfaceBox(CameraSurface.Dark, CircleShape, Modifier.size(48.dp).padding(2.dp).guideAnchor(label)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }) {
        Image(painterResource(icon), null, Modifier.size(24.dp))
    }
}

/** Preview / Privacy Badge 366:2831 (informational in Photo Preview): 130 × 32, lock 16 + "Chỉ mình tôi". */
@Composable
private fun PrivacyPill(audience: com.mori.memorymap.feature.memory.Audience,
    onPick: (com.mori.memorymap.feature.memory.Audience) -> Unit) {
    // The pill changes the recipient draft. Only the send action submits it.
    var open by remember { mutableStateOf(false) }
    if (open) com.mori.memorymap.feature.memory.AudienceSheet(audience, R.string.audience_sheet_title,
        onPick = { onPick(it); open = false }, onDismiss = { open = false })
    val interaction = remember { MutableInteractionSource() }
    val hint = stringResource(R.string.memory_audience_change)
    CameraSurfaceBox(CameraSurface.PreviewAction, CircleShape, Modifier.heightIn(min = 44.dp)
        .guideAnchor(R.string.memory_audience_change, R.string.guide_memory_audience)
        .moriPress(interaction).clickable(interaction, indication = null, role = Role.Button, onClickLabel = hint) { open = true }
        .semantics(mergeDescendants = true) { }, edge = CameraWarmEdge) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (audience == com.mori.memorymap.feature.memory.Audience.Private) {
                Image(painterResource(R.drawable.preview_icon_lock), null, Modifier.size(16.dp),
                    colorFilter = ColorFilter.tint(MoriColorPrimitives.cameraAction))
            } else {
                Image(painterResource(com.mori.memorymap.feature.memory.audienceIcon(audience)), null, Modifier.size(16.dp),
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MoriColorPrimitives.cameraAction))
            }
            Text(stringResource(com.mori.memorymap.feature.memory.audienceLabel(audience)), color = MoriColorPrimitives.cameraSecondaryText,
                style = MoriTypography.caption)
        }
    }
}

@Composable
private fun PreviewAction(
    surface: CameraSurface,
    icon: Int,
    label: Int,
    color: Color,
    modifier: Modifier,
    edge: Color = CameraWarmEdge,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    CameraSurfaceBox(surface, RoundedCornerShape(MoriShapes.radius20), modifier.heightIn(min = 52.dp)
        .guideAnchor(label).moriPress(source)
        .clickable(source, indication = null, role = Role.Button, onClick = onClick), edge = edge) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(icon), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(color))
            Text(stringResource(label), color = color, style = MoriTypography.button)
        }
    }
}
