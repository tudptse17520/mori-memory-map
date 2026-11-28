package com.mori.memorymap.feature.memory

import com.mori.memorymap.feature.onboarding.guideAnchor
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriCoreSoftCapsule
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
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
import java.util.Locale
import androidx.compose.foundation.border
import com.mori.memorymap.feature.settings.SettingsRowFallback
import androidx.compose.ui.text.style.TextOverflow
import com.mori.memorymap.designsystem.MoriMotion
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility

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
    MemoryRecipientSheet(recipients, state.saved, state.location != null) { viewModel.save(withDetails = true) }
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
    val content = rememberCoreBackdrop()
    val footer = rememberCoreBackdrop()
    Column(Modifier.fillMaxSize().windowAnchoredCalmBackground()
        .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
        .windowInsetsPadding(WindowInsets.ime.only(WindowInsetsSides.Bottom))) {
        // Top navigation 32:549: back 44 + Title "Tạo ký ức".
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val back = stringResource(R.string.memory_back)
            Box(Modifier.size(44.dp).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = back },
                contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.auth_icon_back), null, Modifier.size(24.dp),
                    colorFilter = glyphTint(R.drawable.auth_icon_back))
            }
            Text(stringResource(R.string.memory_create_title), Modifier.semantics { heading() },
                color = MoriColorPrimitives.globalText, style = MoriTypography.title)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val viewport = maxHeight
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(content, 0)
                    .windowAnchoredCalmBackground())
                Column(Modifier.fillMaxWidth().heightIn(min = viewport).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (bitmap != null) {
                        Image(bitmap.asImageBitmap(), stringResource(R.string.preview_photo), Modifier.fillMaxWidth()
                            .height(126.dp).clip(RoundedCornerShape(MoriShapes.radius20)), contentScale = ContentScale.Crop)
                    }
                    AuthField(viewModel.title, R.string.memory_title_placeholder, R.drawable.auth_icon_user, content,
                        error = null, readOnly = false, imeAction = ImeAction.Next, onImeAction = {},
                        label = R.string.memory_title_label, capitalization = KeyboardCapitalization.Sentences)
                    DetailRow(content, formatCaptureDay(at, full = true), formatCaptureTime(at), R.drawable.memory_icon_clock,
                        onClick = null)
                    val location = state.location
                    val (line1, line2) = when {
                        state.locating -> stringResource(R.string.memory_location_locating) to null
                        location != null -> stringResource(R.string.memory_location_attached) to
                            formatCoordinates(location)
                        state.locationProblem == LocationProblem.PermissionDenied ->
                            stringResource(R.string.memory_location_add) to stringResource(R.string.memory_location_denied)
                        state.locationProblem == LocationProblem.Unavailable ->
                            stringResource(R.string.memory_location_add) to stringResource(R.string.memory_location_unavailable)
                        else -> stringResource(R.string.memory_location_add) to stringResource(R.string.memory_location_hint)
                    }
                    DetailRow(content, line1, line2, R.drawable.memory_icon_pin, onClick = onLocationRow,
                        state = stringResource(if (location != null) R.string.memory_location_state_on
                            else R.string.memory_location_state_off))
                    // UI20 5, Figma 37 "You Are Here Again": the place was saved before; said once, softly, under it.
                    AnimatedVisibility(state.familiar != null, enter = fadeIn(MoriMotion.smartAnimate()) +
                        expandVertically(MoriMotion.soft()), exit = fadeOut() + shrinkVertically()) {
                        state.familiar?.let { FamiliarPlaceCard(it, viewModel::photoOf, content) }
                    }
                    MemoryNoteField(viewModel.note)
                    PrivacyBadge(content, state.audience, onChange = { group -> if (group != Audience.Private) recipients.open(group, null) })
                    if (state.saveFailed) {
                        Text(stringResource(R.string.memory_save_failed), Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                        }, color = MoriColorPrimitives.warm, style = MoriTypography.caption)
                    }
                }
            }
        }
        // Fixed save footer 46:1934: white, privacy reminder (lock 14 + "Chỉ mình tôi"), CTA "Tạo ký ức". The white
        // fill is the CTA's backdrop source as a sibling (never a parent of the glass that samples it).
        Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().coreBackdropSource(footer, 0).background(MoriColorPrimitives.surface))
        // Figma 46:1934 is 124 dp tall from the top (12 + 16 + 8 + CTA 52), leaving 36 dp under the CTA that include the
        // home-indicator area: the footer stays white to the screen edge, max(36 dp, navigation bar + 12 dp) below.
        val navBottom = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
        Column(Modifier.fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = maxOf(36.dp, navBottom + 12.dp)), verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            val create = stringResource(R.string.memory_create_cta)
            MoriCoreButton(create, { viewModel.save(withDetails = true) }, footer, unavailable = {
                CoreUnavailableAction(create, MoriColorPrimitives.warm, { viewModel.save(withDetails = true) })
            }, modifier = Modifier.fillMaxWidth())
        }
        }
    }
}

/** Row/date and Row/location (Mori Glass / Elevated, radius 16, padding 16): two lines + 24 dp icon. */
@Composable
private fun DetailRow(
    backdrop: CoreBackdropHandle,
    line1: String,
    line2: String?,
    icon: Int,
    onClick: (() -> Unit)?,
    state: String? = null,
) {
    val content: @Composable BoxScope.() -> Unit = {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(line1, color = MoriColorPrimitives.globalText, style = MoriTypography.body)
                if (line2 != null) Text(line2, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            }
            Image(painterResource(icon), null, Modifier.size(24.dp), colorFilter = glyphTint(icon))
        }
    }
    val interaction = if (onClick != null) Modifier.guideAnchor(line1, body = line2).clickable(role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { if (state != null) stateDescription = state } else Modifier
        .semantics(mergeDescendants = true) { }
    MoriCoreGlassPanel(CoreSurface.Elevated, backdrop, MoriShapes.radius16, unavailable = { content() },
        Modifier.fillMaxWidth().then(interaction), content = content)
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

internal fun formatCoordinates(location: MemoryLocation): String =
    String.format(Locale.ROOT, "%.5f, %.5f", location.latitude, location.longitude) +
        (location.accuracyMeters?.let { String.format(Locale.ROOT, " · ±%d m", it.toInt()) } ?: "")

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
