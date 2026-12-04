package com.mori.memorymap.feature.detail

import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.feature.memory.MemoryRecipients
import com.mori.memorymap.feature.memory.MemoryRecipientSheet
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.MoriActionSheet
import com.mori.memorymap.designsystem.MoriSheetAction
import com.mori.memorymap.designsystem.CoreBackdropOverscan
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MORI_NOTICE_MILLIS
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriGhostButton
import com.mori.memorymap.designsystem.moriSkeleton
import com.mori.memorymap.designsystem.MoriNotice
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.moriSharedPhoto
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.designsystem.glyphTint
import com.mori.memorymap.designsystem.moriIconPress
import com.mori.memorymap.feature.auth.PrivacyBadge
import com.mori.memorymap.feature.capture.rememberThumbnail
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryGroupOptions
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.mori.memorymap.feature.memory.formatCaptureDay
import com.mori.memorymap.feature.memory.formatCaptureTime
import com.mori.memorymap.feature.onboarding.windowAnchoredCalmBackground

/** Where D.3 leads that is not built: Action/more (no prototype target). Action/share is the system sheet (UI12 G). */
enum class MemoryDetailDestination { Gallery, MoriPlus }

private val HeroHeight = 300.dp
private val Padding = 20.dp

/** Owner request (2026-11-04): the hero photo sits under the action row (16 + 44) with a 16 dp gap, never under it. */
private val ActionsTop = 16.dp
private val ActionSize = 44.dp
private val HeroTop = ActionsTop + ActionSize + 16.dp

/**
 * D.3 Memory Detail 32:1530 for one memory saved on this device: hero photo (radius 20) with Action/back, share and
 * more (Soft glass 44), Privacy/Private, the title, the day and time, the attached location as rounded coordinates
 * (no map), and the note under "Câu chuyện của chúng mình". Figma's people, trip facts, photo collage, route map,
 * timeline row, participants and invite need data this build does not have: not shown. B.8 32:722 is the same layout
 * reached after saving (Back → B.7); the app returns to the Memory Map after saving, so only D.3 is built.
 */
@Composable
internal fun MemoryDetailScreen(
    viewModel: MemoryDetailViewModel,
    recipients: MemoryRecipients? = null,
    onBack: () -> Unit,
    onNavigate: (MemoryDetailDestination) -> Unit,
    /**
     * Action/share: hands the photo to the system share sheet (with the place name when the preview's switch is on);
     * false when it could not be prepared.
     */
    onShare: suspend (Memory, File, Boolean) -> Boolean,
) {
    var previewing by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf(false) }
    val plusOn = com.mori.memorymap.feature.plus.rememberPlusOn()
    var withPlace by remember { mutableStateOf(false) }
    val state by viewModel.state.collectAsState()
    val groupEdit by viewModel.groupEdit.collectAsState()
    val scope = rememberCoroutineScope()
    var shareFailed by remember { mutableIntStateOf(0) }
    val backdrop = rememberCoreBackdrop()
    val memory = (state as? MemoryDetailState.Ready)?.memory
    if (memory != null && recipients != null) MemoryRecipientSheet(recipients, memory, memory.location != null)
    val file by viewModel.photo.collectAsState()
    // Back in the foreground (another app, the photo restored…): look the file up again (UI08 D).
    LifecycleResumeEffect(viewModel) {
        viewModel.recheckPhoto()
        onPauseOrDispose {}
    }
    val width = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val bitmap = rememberThumbnail(file, width)
    // "Viên nang thời gian" (Mori+): the choice, then the sealing; a sleeping memory shows its capsule instead.
    var sealing by remember { mutableStateOf(false) }
    var ceremony by remember { mutableStateOf<Triple<Long?, Boolean, String>?>(null) }
    val photoImage = remember(bitmap) { bitmap?.asImageBitmap() }
    ceremony?.let { (day, place, line) ->
        com.mori.memorymap.feature.plus.SealCeremony(photoImage, line) { viewModel.seal(day, place); ceremony = null }
        return
    }
    if (memory != null && memory.capsule != null && memory.capsule.openedAtMillis == null) {
        com.mori.memorymap.feature.plus.CapsuleDetail(memory, onBack, onOpened = viewModel::openCapsule,
            onCancel = viewModel::cancelCapsule, photo = photoImage)
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))) {
        val viewport = maxHeight
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // Backdrop source: background + hero photo (the hero actions' Soft glass and the badge sample them).
            Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).windowAnchoredCalmBackground()) {
                // The overscan box starts CoreBackdropOverscan outside the screen: the photo is inset by the page padding
                // and starts below the actions.
                val hero = Modifier.padding(start = CoreBackdropOverscan + Padding, top = CoreBackdropOverscan + HeroTop,
                    end = CoreBackdropOverscan + Padding).fillMaxWidth().height(HeroHeight)
                    .let { m -> memory?.let { m.moriSharedPhoto(it.id) } ?: m }
                    .clip(RoundedCornerShape(MoriShapes.radius20))
                if (bitmap != null) {
                    Image(bitmap.asImageBitmap(), stringResource(R.string.detail_photo), hero, contentScale = ContentScale.Crop)
                } else {
                    // UI17 F: loading (the file exists) → moving placeholder; missing → still, with its message below.
                    Box(if (file != null) hero.moriSkeleton() else hero.background(MoriColorPrimitives.softWarm))
                }
            }
            Column(Modifier.fillMaxWidth().heightIn(min = viewport)) {
                Box(Modifier.fillMaxWidth().height(HeroTop + HeroHeight)) {
                    // A video memory plays in place of its photo (owner request 2026-11-12).
                    val clip by viewModel.video.collectAsState()
                    clip?.let { video ->
                        DetailVideo(video, memory?.videoMillis, Modifier.padding(start = Padding, top = HeroTop, end = Padding)
                            .fillMaxWidth().height(HeroHeight).clip(RoundedCornerShape(MoriShapes.radius20)))
                    }
                    if (memory != null) com.mori.memorymap.feature.map.MemoryReactionBurst(memory.id,
                        Modifier.align(Alignment.Center).padding(top = HeroTop))
                    Row(Modifier.fillMaxWidth().padding(start = Padding, top = ActionsTop, end = Padding),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        RoundAction(R.drawable.detail_icon_back, R.string.detail_back, backdrop, onBack)
                        Box(Modifier.weight(1f))
                        if (memory != null) {
                            RoundAction(R.drawable.detail_icon_share, R.string.detail_share, backdrop) {
                                // One photo or nothing: without the photo file there is nothing to hand over.
                                val photo = file
                                when {
                                    photo == null -> shareFailed++
                                    else -> { withPlace = false; previewing = true } // UI17 E3: preview first
                                }
                            }
                            RoundAction(R.drawable.detail_icon_more, R.string.detail_more, backdrop) {
                                options = true // owner request 2026-11-04: the options sheet, not "chưa có"
                            }
                        }
                    }
                    if (memory != null && file == null) {
                        Text(stringResource(R.string.detail_photo_missing), Modifier.align(Alignment.Center)
                            .padding(start = Padding, top = HeroTop, end = Padding),
                            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary,
                            textAlign = TextAlign.Center)
                    }
                }
                val bottom = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() } + 36.dp
                Column(Modifier.fillMaxWidth().padding(start = Padding, top = Padding, end = Padding, bottom = bottom),
                    verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    when (val current = state) {
                        is MemoryDetailState.Ready -> {
                            Story(current.memory, backdrop, recipients?.let { picker -> { group ->
                                picker.open(group, current.memory)
                            } })
                            if (current.memory.audience != com.mori.memorymap.feature.memory.Audience.Private)
                                com.mori.memorymap.feature.memory.PublishedMemoryViewsButton(current.memory.id)
                            // "Nhật ký giọng nói" (Mori+): the memory told in one's own voice; without Mori+, its introduction.
                            if (plusOn) com.mori.memorymap.feature.plus.voice.VoiceNoteCard(current.memory, viewModel::voiceFile,
                                onSave = { file, millis, wave, done -> viewModel.setVoice(file, millis, wave, done) },
                                onRemove = { viewModel.setVoice(null, 0, "") })

                            val gallery = stringResource(R.string.photos_gallery)
                            com.mori.memorymap.designsystem.MoriCoreButton(gallery, { onNavigate(MemoryDetailDestination.Gallery) },
                                backdrop, unavailable = { CoreUnavailableAction(gallery,
                                    MoriColorPrimitives.warm, { onNavigate(MemoryDetailDestination.Gallery) }) }, modifier = Modifier.fillMaxWidth())
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.memory_groups), Modifier.semantics { heading() },
                                    color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                                Text(stringResource(R.string.memory_groups_hint), color = MoriColorPrimitives.globalSecondaryText,
                                    style = MoriTypography.secondary)
                                MemoryGroupOptions(current.memory.groups, groupEdit != GroupEditStep.Saving, backdrop,
                                    viewModel::toggleGroup)
                                if (groupEdit != GroupEditStep.Idle) {
                                    Text(stringResource(if (groupEdit == GroupEditStep.Saving) R.string.memory_groups_saving
                                        else R.string.memory_groups_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                        color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                                }
                            }
                            // UI17 C (owner decision): a secondary action at the end of the memory.
                            MoriGhostButton(stringResource(R.string.detail_delete), viewModel::askDelete,
                                Modifier.fillMaxWidth())
                        }
                        MemoryDetailState.NotFound -> Message(R.string.detail_not_found)
                        MemoryDetailState.Unavailable -> Message(R.string.timeline_unavailable)
                    }
                }
            }
        }
        val shown = memory
        val photo = file
        if (previewing && shown != null && photo != null) {
            SharePreviewDialog(shown, withPlace, onToggle = { withPlace = !withPlace }, onShare = {
                previewing = false
                val place = withPlace
                scope.launch { if (!onShare(shown, photo, place)) shareFailed++ }
            }, onCancel = { previewing = false })
        }
        val deletion by viewModel.deletion.collectAsState()
        LaunchedEffect(deletion) { if (deletion == DeleteStep.Deleted) onBack() }
        if (deletion == DeleteStep.Confirm || deletion == DeleteStep.Deleting || deletion == DeleteStep.Failed) {
            DeleteMemoryDialog(deletion, viewModel::confirmDelete, viewModel::keep)
        }
        if (options && memory != null) {
            MoriActionSheet(stringResource(R.string.detail_more), listOf(
                MoriSheetAction(stringResource(if (memory.favorite) R.string.detail_unfavorite else R.string.detail_favorite),
                    onClick = viewModel::toggleFavorite),
                MoriSheetAction(stringResource(R.string.detail_share)) {
                    if (file != null) { withPlace = false; previewing = true } else shareFailed++
                },
                MoriSheetAction(stringResource(R.string.detail_delete), destructive = true, onClick = viewModel::askDelete),
            ).let { actions ->
                // "Viên nang thời gian" only with Mori+ (owner 2026-11-18), before "Xoá".
                if (plusOn) actions.toMutableList().apply { add(size - 1, MoriSheetAction(stringResource(R.string.capsule_seal_menu)) { sealing = true }) }
                else actions
            }, onDismiss = { options = false })
        }
        if (sealing && memory != null) {
            val dayLine = stringResource(R.string.capsule_opens_on)
            val placeLine = stringResource(R.string.capsule_opens_at_place, memory.placeName ?: stringResource(R.string.capsule_this_place))
            com.mori.memorymap.feature.plus.SealCapsuleSheet(memory, onSeal = { day, place ->
                sealing = false
                val line = if (day != null) dayLine.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")
                    .format(java.time.Instant.ofEpochMilli(day).atZone(java.time.ZoneId.systemDefault()))) else placeLine
                ceremony = Triple(day, place, line)
            }, onClose = { sealing = false })
        }
        if (shareFailed != 0) {
            val serial = shareFailed
            LaunchedEffect(serial) {
                delay(MORI_NOTICE_MILLIS)
                if (shareFailed == serial) shareFailed = 0
            }
            MoriNotice(stringResource(R.string.share_failed), Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun Story(memory: Memory, backdrop: CoreBackdropHandle, onAudience: ((com.mori.memorymap.feature.memory.Audience) -> Unit)?) {
    PrivacyBadge(backdrop, memory.audience, onChange = onAudience)
    Text(memory.title ?: stringResource(R.string.timeline_untitled), Modifier.fillMaxWidth().semantics { heading() },
        color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
    val day = formatCaptureDay(memory.createdAtMillis, full = true)
    val lines = listOfNotNull(stringResource(R.string.detail_when, day, formatCaptureTime(memory.createdAtMillis)),
        memory.location?.let {
            stringResource(R.string.detail_location,
                com.mori.memorymap.feature.memory.placeLabel(memory.placeDetail, memory.placeName))
        })
    Text(lines.joinToString("\n"), Modifier.fillMaxWidth(), color = MoriColorPrimitives.globalSecondaryText,
        style = MoriTypography.secondary)
    // A located memory without an address because place names are off: a tap asks again (owner 2026-12-03).
    val placeControl = com.mori.memorymap.feature.memory.LocalPlaceNameControl.current
    if (memory.location != null && memory.placeDetail == null && memory.placeName == null &&
        com.mori.memorymap.feature.memory.placeNamesOff()) {
        Text(stringResource(R.string.place_address_turn_on),
            Modifier.fillMaxWidth().then(if (placeControl != null) Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button) {
                placeControl.ask() } else Modifier),
            color = MoriColorPrimitives.warm, style = MoriTypography.secondary)
    }
    memory.note?.takeIf { it.isNotBlank() }?.let { note ->
        Text(stringResource(R.string.detail_story_title), Modifier.fillMaxWidth().semantics { heading() },
            color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
        Text(note, Modifier.fillMaxWidth(), color = MoriColorPrimitives.globalText, style = MoriTypography.body)
    }
}

@Composable
private fun Message(@StringRes text: Int) {
    Text(stringResource(text), Modifier.fillMaxWidth(), color = MoriColorPrimitives.globalSecondaryText,
        style = MoriTypography.secondary)
}

/** Action/back, Action/share, Action/more 32:1538…: 44 dp Soft glass circle, padding 10, icon 24. */
@Composable
private fun RoundAction(@DrawableRes icon: Int, @StringRes label: Int, backdrop: CoreBackdropHandle, onClick: () -> Unit) {
    val description = stringResource(label)
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val content: @Composable BoxScope.() -> Unit = {
        Image(painterResource(icon), null, Modifier.align(Alignment.Center).size(24.dp).moriIconPress(interaction),
            colorFilter = glyphTint(icon))
    }
    MoriCoreGlassPanel(CoreSurface.Soft, backdrop, MoriShapes.radius999, unavailable = { content() },
        Modifier.size(ActionSize).guideAnchor(label)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        content = content)
}
