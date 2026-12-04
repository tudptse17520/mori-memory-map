package com.mori.memorymap.feature.memory

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.MoriGhostButton
import com.mori.memorymap.designsystem.MoriPrimaryAction
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.moriEntrance
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.designsystem.glyphTint
import com.mori.memorymap.feature.auth.AuthField
import com.mori.memorymap.feature.auth.PrivacyBadge
import com.mori.memorymap.feature.capture.rememberMemoryThumbnail
import com.mori.memorymap.feature.capture.rememberThumbnail
import com.mori.memorymap.feature.onboarding.windowAnchoredCalmBackground
import com.mori.memorymap.feature.permission.AndroidPermissionAccess
import com.mori.memorymap.feature.permission.LocationPermission
import com.mori.memorymap.feature.permission.PermissionGrant
import androidx.compose.foundation.border
import com.mori.memorymap.feature.settings.SettingsRowFallback
import androidx.compose.ui.text.style.TextOverflow
import com.mori.memorymap.designsystem.MoriMotion
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade

/** Where B.5 Create Memory 32:545 leads besides back/save. */
enum class CreateMemoryDestination { Audience }

/**
 * B.5 Create Memory 32:545 for the pending capture: title, the capture day/time, an optional location the user
 * attaches (only from the OS, only after the permission), a note, the audience (private). Figma's people (Avatar/Stack,
 * "+ Thêm bạn") and tag chips are sample data that need accounts/friends: not shown (report UI04.5). "Tạo ký ức" saves
 * (B.6) and returns to Memory Map (B.7).
 */
@Composable
internal fun CreateMemoryScreen(
    viewModel: MemoryComposerViewModel,
    onBack: () -> Unit,
    recipients: MemoryRecipients,
    onSaved: () -> Unit,
    onMissing: () -> Unit,
    onNavigate: (CreateMemoryDestination) -> Unit,
) {
    val activity = LocalActivity.current ?: return
    val state by viewModel.state.collectAsState()
    LaunchedEffect(state.capturedAtMillis) { if (state.capturedAtMillis == null) onMissing() }
    val recipientState by recipients.state.collectAsState()
    MemoryRecipientSheet(recipients, state.saved, state.location != null, stageOnly = true) { viewModel.save(withDetails = true) }
    LaunchedEffect(state.saved, recipientState.group) {
        state.saved?.let { if (recipientState.group == null) onSaved() else recipients.saved(it) }
    }
    LaunchedEffect(state.saveFailed, recipientState.waitingForSave) {
        if (state.saveFailed) recipients.saveFailed()
    }
    BackHandler(enabled = !state.saving, onBack = onBack)
    val at = state.capturedAtMillis ?: return
    // Read the pending file once: saving moves it into the memory store, and B.6 shows this decoded bitmap.
    val file = remember { viewModel.photo() }
    val bitmap = rememberThumbnail(file, 780)
    if (state.saving || state.saved != null) {
        SavingMemoryScreen(bitmap, state.audience)
        return
    }
    val context = LocalContext.current
    val access = remember(activity) { AndroidPermissionAccess(activity, LocationPermission) }
    val locate = { fetchLocation(context, viewModel) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (access.afterRequest(false).let { it == PermissionGrant.Full || it == PermissionGrant.Limited }) locate()
        else viewModel.locationResult(null, LocationProblem.PermissionDenied)
    }
    val onLocationRow = {
        when {
            state.locating -> Unit
            state.location != null -> viewModel.removeLocation()
            else -> when (access.current()) {
                PermissionGrant.Full, PermissionGrant.Limited -> locate()
                PermissionGrant.Denied -> launcher.launch(access.requested.toTypedArray())
                PermissionGrant.Blocked -> activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", activity.packageName, null)))
            }
        }
    }
    val backdrop = rememberCoreBackdrop()
    val locationLookup by viewModel.placeLookup.collectAsState()
    val draft = recipientState.draft
    val save = { viewModel.save(withDetails = true) }
    val submit = { if (draft == null) save() else recipients.sendDraft(state.location != null, save) }
    Column(Modifier.fillMaxSize().windowAnchoredCalmBackground()
        .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
        .windowInsetsPadding(WindowInsets.ime.only(WindowInsetsSides.Bottom))) {
        MoriEntranceHost {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val back = stringResource(R.string.memory_back)
                val press = remember { MutableInteractionSource() }
                Box(Modifier.size(48.dp).moriPress(press).clip(CircleShape).background(MoriColorPrimitives.surface)
                    .clickable(press, indication = null, role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = back }, contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.auth_icon_back), null, Modifier.size(23.dp),
                        colorFilter = glyphTint(R.drawable.auth_icon_back))
                }
                Text(stringResource(R.string.memory_create_title), Modifier.semantics { heading() },
                    color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val wide = maxWidth >= 690.dp
                val viewport = maxHeight
                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0)
                        .windowAnchoredCalmBackground())
                    val body = Modifier.widthIn(max = if (wide) 1060.dp else 560.dp).fillMaxWidth()
                        .heightIn(min = viewport).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 20.dp)
                    val editor: @Composable () -> Unit = {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Column(Modifier.moriEntrance(order = 1).editorSurface(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                EditorHeading(R.string.memory_editor_story)
                                AuthField(viewModel.title, R.string.memory_title_placeholder, R.drawable.line_icon_stamp,
                                    backdrop, error = null, readOnly = false, imeAction = ImeAction.Next, onImeAction = {},
                                    label = R.string.memory_title_label, capitalization = KeyboardCapitalization.Sentences)
                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .background(MoriColorPrimitives.cream).padding(12.dp)) {
                                    MemoryNoteField(viewModel.note)
                                }
                            }
                            EditorLocation(state, locationLookup, Modifier.moriEntrance(order = 2),
                                onAdd = onLocationRow, onRemove = viewModel::removeLocation)
                            AnimatedVisibility(state.familiar != null, enter = fadeIn(MoriMotion.smartAnimate()) +
                                expandVertically(MoriMotion.soft()), exit = fadeOut() + shrinkVertically()) {
                                state.familiar?.let { FamiliarPlaceCard(it, viewModel::photoOf, backdrop) }
                            }
                            Column(Modifier.moriEntrance(order = 3).editorSurface(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                EditorHeading(R.string.memory_editor_privacy)
                                PrivacyBadge(backdrop, draft?.group ?: state.audience, onChange = { group ->
                                    if (group == Audience.Private) recipients.keepPrivate() else recipients.open(group, null)
                                })
                                Crossfade(draft != null, animationSpec = MoriMotion.smartAnimate(), label = "memory privacy") { shared ->
                                    val message = when {
                                        !shared -> R.string.audience_private_line
                                        draft?.includeLocation == true && state.location != null -> R.string.recipient_pin
                                        else -> R.string.recipient_no_pin
                                    }
                                    Text(stringResource(message), style = MoriTypography.secondary, color = MoriColorPrimitives.globalSecondaryText)
                                }
                            }
                            if (state.saveFailed) {
                                Text(stringResource(R.string.memory_save_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                    color = MoriColorPrimitives.warm, style = MoriTypography.caption)
                            }
                        }
                    }
                    val hero: @Composable () -> Unit = {
                        EditorCover(bitmap?.asImageBitmap(), at, Modifier.moriEntrance(EntranceStyle.Pop, order = 0))
                    }
                    if (wide) {
                        Row(body, horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Top) {
                            Box(Modifier.weight(0.9f)) { hero() }
                            Box(Modifier.weight(1.1f)) { editor() }
                        }
                    } else {
                        Column(body, verticalArrangement = Arrangement.spacedBy(14.dp)) { hero(); editor() }
                    }
                }
            }
            val create = if (draft == null) stringResource(R.string.memory_create_cta)
                else pluralStringResource(R.plurals.recipient_send_to, draft.viewers.size, draft.viewers.size)
            Box(Modifier.fillMaxWidth().background(MoriColorPrimitives.surface)
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .padding(horizontal = 18.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                MoriPrimaryAction(create, submit, Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                    icon = if (draft == null) R.drawable.line_icon_check else R.drawable.line_icon_send)
            }
        }
    }
}

@Composable
private fun EditorCover(bitmap: ImageBitmap?, at: Long, modifier: Modifier) {
    val shape = RoundedCornerShape(26.dp)
    Box(modifier.fillMaxWidth().aspectRatio(1.65f).clip(shape)
        .background(Brush.linearGradient(listOf(MoriColorPrimitives.softWarm, MoriColorPrimitives.surface)))) {
        if (bitmap != null) {
            Image(bitmap, stringResource(R.string.preview_photo), Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0.32f to Color.Transparent, 1f to Color.Black.copy(alpha = .78f))))
        } else {
            Image(painterResource(R.drawable.line_icon_camera), null, Modifier.align(Alignment.Center).size(32.dp),
                colorFilter = ColorFilter.tint(MoriColorPrimitives.warm))
        }
        val ink = if (bitmap == null) MoriColorPrimitives.globalText else Color.White
        Row(Modifier.align(Alignment.BottomStart).padding(15.dp).semantics(mergeDescendants = true) { },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(painterResource(R.drawable.memory_icon_clock), null, Modifier.size(19.dp), colorFilter = ColorFilter.tint(ink))
            Text("${formatCaptureDay(at, full = true)} · ${formatCaptureTime(at)}",
                color = ink, style = MoriTypography.caption)
        }
    }
}

@Composable
private fun Modifier.editorSurface(): Modifier {
    val shape = RoundedCornerShape(23.dp)
    return fillMaxWidth().background(MoriColorPrimitives.surface, shape)
        .border(1.dp, MoriColorPrimitives.warm.copy(alpha = .13f), shape).padding(14.dp)
}

@Composable
private fun EditorHeading(id: Int) {
    Text(stringResource(id), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText,
        style = MoriTypography.title)
}

@Composable
private fun EditorLocation(
    state: MemoryComposerUiState, lookup: PlaceLookup, modifier: Modifier, onAdd: () -> Unit, onRemove: () -> Unit,
) {
    val attached = state.location != null
    val description = when {
        state.locating -> stringResource(R.string.memory_location_locating)
        attached -> placeLabel(lookup)
        state.locationProblem == LocationProblem.PermissionDenied -> stringResource(R.string.memory_location_denied)
        state.locationProblem == LocationProblem.Unavailable -> stringResource(R.string.memory_location_unavailable)
        else -> stringResource(R.string.memory_location_hint)
    }
    val action = if (attached) R.string.suggest_remove_location else R.string.memory_location_add
    Column(modifier.editorSurface(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(MoriColorPrimitives.softWarm, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.memory_icon_pin), null, Modifier.size(22.dp),
                    colorFilter = ColorFilter.tint(MoriColorPrimitives.warm))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                EditorHeading(R.string.memory_editor_location)
                // Place names off: the line says so and a tap asks the one-time question again (owner 2026-12-03).
                val askable = Modifier.askPlaceNames(LocalPlaceNameControl.current, attached && lookup == PlaceLookup.Disabled)
                Crossfade(description, animationSpec = MoriMotion.smartAnimate(), label = "memory address") { text ->
                    Text(text, askable.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                }
            }
        }
        MoriGhostButton(stringResource(action), if (attached) onRemove else onAdd,
            Modifier.fillMaxWidth(), enabled = !state.locating)
    }
}

/** "Thêm vài dòng về hôm nay…" 32:575: plain Secondary text area (no surface), multi-line. */
@Composable
internal fun MemoryNoteField(note: TextFieldState) {
    val label = stringResource(R.string.memory_note_label)
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        if (note.text.isEmpty()) {
            Text(stringResource(R.string.memory_note_placeholder), Modifier.clearAndSetSemantics { },
                color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
        BasicTextField(note, Modifier.fillMaxWidth().semantics { contentDescription = label },
            textStyle = MoriTypography.secondary.copy(color = MoriColorPrimitives.globalText),
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2), cursorBrush = SolidColor(MoriColorPrimitives.warm))
    }
}

/**
 * One fix from the OS, asked from each enabled provider in turn until one answers (GPS first when precise location is
 * granted, then fused, then network): nothing in the background, nothing invented, no stale "last known" position.
 */
@SuppressLint("MissingPermission") // only called after the location permission was confirmed
private fun fetchLocation(context: Context, viewModel: MemoryComposerViewModel) {
    val manager = context.getSystemService(LocationManager::class.java)
    val precise = ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
    val order = buildList {
        if (precise) add(LocationManager.GPS_PROVIDER)
        if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
    }.filter { it in manager.allProviders && manager.isProviderEnabled(it) }
    if (order.isEmpty()) {
        viewModel.locationResult(null, LocationProblem.Unavailable)
        return
    }
    viewModel.locating()
    val executor = ContextCompat.getMainExecutor(context)
    fun ask(index: Int) {
        LocationManagerCompat.getCurrentLocation(manager, order[index], CancellationSignal(), executor) { location ->
            when {
                location != null -> viewModel.locationResult(MemoryLocation(location.latitude, location.longitude,
                    if (location.hasAccuracy()) location.accuracy else null), null)
                index + 1 < order.size -> ask(index + 1)
                else -> viewModel.locationResult(null, LocationProblem.Unavailable)
            }
        }
    }
    ask(0)
}

/** "Bạn từng ở đây": the newest memory saved near here, its photo and how near; information only (no navigation). */
@Composable
private fun FamiliarPlaceCard(place: FamiliarPlace, photo: (Memory) -> java.io.File?, backdrop: CoreBackdropHandle) {
    val image = rememberMemoryThumbnail(place.memory, photo, 160).bitmap
    val title = place.memory.title ?: formatCaptureDay(place.memory.createdAtMillis, full = true)
    val line = if (place.visits > 1) stringResource(R.string.memory_familiar_line_many, place.meters, place.visits)
        else stringResource(R.string.memory_familiar_line, place.meters)
    val shape = RoundedCornerShape(MoriShapes.radius16)
    val content: @Composable BoxScope.() -> Unit = {
        Row(Modifier.fillMaxWidth().padding(12.dp).semantics(mergeDescendants = true) { },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(MoriColorPrimitives.softWarm)) {
                if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.memory_familiar_title), color = MoriColorPrimitives.warm, style = MoriTypography.caption)
                Text(title, color = MoriColorPrimitives.globalText, style = MoriTypography.body, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Text(line, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            }
        }
    }
    MoriCoreGlassPanel(CoreSurface.Elevated, backdrop, MoriShapes.radius16, unavailable = {
        Box(Modifier.matchParentSize().background(SettingsRowFallback, shape))
        content()
    }, Modifier.fillMaxWidth().border(1.dp, MoriColorPrimitives.warm.copy(alpha = 0.35f), shape), content = content)
}
