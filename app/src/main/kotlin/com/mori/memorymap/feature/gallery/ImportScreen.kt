package com.mori.memorymap.feature.gallery

import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.feature.onboarding.GuideKind
import com.mori.memorymap.feature.memory.MemoryRecipients
import com.mori.memorymap.feature.memory.MemoryRecipientSheet
import com.mori.memorymap.feature.memory.Audience
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mori.memorymap.R
import androidx.compose.ui.text.style.TextAlign
import sh.calvin.reorderable.rememberReorderableLazyListState
import sh.calvin.reorderable.ReorderableItem
import com.mori.memorymap.designsystem.MoriMotion
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyRow
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.moriSkeleton
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriCoreButtonVariant
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriGhostButton
import com.mori.memorymap.designsystem.MoriNotice
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.designsystem.glyphTint
import com.mori.memorymap.feature.auth.AuthField
import com.mori.memorymap.feature.auth.PrivacyBadge
import com.mori.memorymap.feature.memory.MemoryNoteField
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.mori.memorymap.feature.memory.SavingMemoryScreen
import com.mori.memorymap.feature.memory.formatCaptureDay
import com.mori.memorymap.feature.memory.placeLabel
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.permission.AndroidPermissionAccess
import com.mori.memorymap.feature.permission.PermissionGrant
import com.mori.memorymap.feature.permission.PhotoPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * C.3 Import Photos 32:1023 and C.4 Suggested Memory 32:1095 (UI14 B) on one route; C.6 Saving is [SavingMemoryScreen].
 * - Access: the photo grant is read on every resume; without one the system dialog is asked once on entry, then the
 *   S10 Gallery denied 42:2131 text and its "Chọn ảnh được phép" (ask again, or app settings when blocked). A partial
 *   grant (API 34+) lists what was allowed and offers the same action to change it (inferred, not in C.3).
 * - Location: "Tiếp tục" asks ACCESS_MEDIA_LOCATION (API 29+) once; refusing still continues, without location.
 * [onLeave]: C.3 Action/back or C.4 "Bỏ qua"; [onSaved]: after "Tạo ký ức" (the Memory Map shows "Đã lưu ký ức").
 */
@Composable
internal fun ImportScreen(
    viewModel: ImportViewModel,
    thumbnail: (LibraryPhoto, Int) -> Bitmap?,
    onLeave: () -> Unit,
    recipients: MemoryRecipients,
    onSaved: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity
    val access = remember(activity) { activity?.let { AndroidPermissionAccess(it, PhotoPermission) } }
    var askedOnEntry by rememberSaveable { mutableStateOf(false) }
    var rationaleBefore by rememberSaveable { mutableStateOf(false) }
    val photoRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        access?.let { viewModel.access(it.afterRequest(rationaleBefore)) }
    }
    val askPhotos = {
        if (access != null) {
            rationaleBefore = access.showRationale()
            photoRequest.launch(access.requested.toTypedArray())
        }
    }
    LifecycleResumeEffect(access) {
        access?.current()?.let(viewModel::access)
        onPauseOrDispose { }
    }
    LaunchedEffect(state.access) {
        if (state.access == PermissionGrant.Denied && !askedOnEntry) {
            askedOnEntry = true
            askPhotos()
        }
    }
    val locationRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.proceed(withLocation = granted)
    }
    val onContinue = {
        when {
            Build.VERSION.SDK_INT < 29 -> viewModel.proceed(withLocation = true) // no separate permission before API 29
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) ==
                PackageManager.PERMISSION_GRANTED -> viewModel.proceed(withLocation = true)
            else -> locationRequest.launch(Manifest.permission.ACCESS_MEDIA_LOCATION)
        }
    }
    val openSettings = {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)))
    }
    val recipientState by recipients.state.collectAsState()
    val suggestion = (state.step as? ImportStep.Suggest) ?: (state.step as? ImportStep.Saving)?.suggest
    MemoryRecipientSheet(recipients, state.savedMemory, suggestion?.keepLocation == true, stageOnly = true, onSave = viewModel::create)
    LaunchedEffect(state.savedMemory, recipientState.group) {
        state.savedMemory?.let { if (recipientState.group == null) onSaved() else recipients.saved(it) }
    }
    LaunchedEffect(state.problem, recipientState.waitingForSave) { if (state.problem != null) recipients.saveFailed() }
    BackHandler(state.step is ImportStep.Suggest) { recipients.keepPrivate(); viewModel.backToGrid() }

    when (val step = state.step) {
        ImportStep.Grid, ImportStep.Reading -> GridScreen(state, viewModel, thumbnail, onLeave,
            onAskAgain = { if (state.access == PermissionGrant.Blocked) openSettings() else askPhotos() },
            onContinue = onContinue)
        is ImportStep.Suggest -> SuggestionScreen(step, state.problem, thumbnail, viewModel, onLeave, recipients)
        is ImportStep.Saving -> {
            val px = with(LocalDensity.current) { 240.dp.roundToPx() }
            val cover = rememberBitmap(step.suggest.chosen.first(), px, thumbnail)
            SavingMemoryScreen(cover, state.audience)
        }
    }
}

@Composable
private fun rememberBitmap(photo: LibraryPhoto, px: Int, thumbnail: (LibraryPhoto, Int) -> Bitmap?): Bitmap? {
    val bitmap by produceState<Bitmap?>(null, photo.id, px) { value = withContext(Dispatchers.IO) { thumbnail(photo, px) } }
    return bitmap
}

/** Top navigation 32:1027: 64 high, padding 20, gap 12; Action/back 44 (Icon/back 24) and the Title. */
@Composable
private fun TopNavigation(title: String, onBack: () -> Unit) {
    val back = stringResource(R.string.detail_back)
    Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = back },
            contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.detail_icon_back), null, Modifier.size(24.dp),
                colorFilter = glyphTint(R.drawable.detail_icon_back))
        }
        Text(title, Modifier.weight(1f).guideAnchor(title, GuideKind.Screen).semantics { heading() }, color = MoriColorPrimitives.globalText,
            style = MoriTypography.title)
    }
}

@Composable
private fun GridScreen(
    state: ImportUiState,
    viewModel: ImportViewModel,
    thumbnail: (LibraryPhoto, Int) -> Bitmap?,
    onBack: () -> Unit,
    onAskAgain: () -> Unit,
    onContinue: () -> Unit,
) {
    val backdrop = rememberCoreBackdrop()
    val shown = viewModel.shown(state)
    val grid = rememberLazyGridState()
    // Paging: the next page once the last loaded photos come into view.
    val nearEnd by remember { derivedStateOf {
        val last = grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        last >= grid.layoutInfo.totalItemsCount - 12
    } }
    LaunchedEffect(nearEnd, state.photos.size) { if (nearEnd) viewModel.loadMore() }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            TopNavigation(stringResource(R.string.import_title), onBack)
            if (state.access != null && !state.canBrowse) {
                // S10 Gallery denied 42:2131 content inside the C.3 frame.
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(stringResource(R.string.import_denied_title), Modifier.semantics { heading() },
                        color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
                    Text(stringResource(R.string.import_denied_body), color = MoriColorPrimitives.globalSecondaryText,
                        style = MoriTypography.secondary)
                    val cta = stringResource(R.string.import_denied_cta)
                    MoriCoreButton(cta, onAskAgain, backdrop, unavailable = {
                        CoreUnavailableAction(cta, MoriColorPrimitives.warm, onAskAgain)
                    }, Modifier.fillMaxWidth())
                }
                return@Column
            }
            LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f).fillMaxWidth(), grid,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(pluralStringResource(R.plurals.import_count, state.selection.count, state.selection.count), Modifier.semantics { heading() },
                            color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
                        Text(stringResource(R.string.import_question), color = MoriColorPrimitives.globalSecondaryText,
                            style = MoriTypography.secondary)
                        if (state.access == PermissionGrant.Limited) {
                            MoriGhostButton(stringResource(R.string.import_denied_cta), onAskAgain, Modifier.fillMaxWidth())
                        }
                        TimeChips(state.chip, backdrop, viewModel::chip)
                        if (shown.isEmpty() && !state.loading) {
                            Text(stringResource(R.string.import_none), color = MoriColorPrimitives.globalSecondaryText,
                                style = MoriTypography.secondary)
                        }
                    }
                }
                items(shown, key = { it.id }) { photo ->
                    PhotoCell(photo, photo.id in state.selection, thumbnail) { viewModel.toggle(photo.id) }
                }
            }
            val cta = stringResource(R.string.import_continue)
            val enabled = state.selection.canContinue && state.step == ImportStep.Grid
            Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(20.dp)) {
                MoriCoreButton(cta, onContinue, backdrop, unavailable = {
                    CoreUnavailableAction(cta, MoriColorPrimitives.warm, onContinue, enabled = enabled)
                }, Modifier.fillMaxWidth(), enabled = enabled)
            }
        }
    }
}

/** Filters 32:1034: Chip/Default and Chip/Selected hugging their labels, gap 8, scrolling sideways at large sizes. */
@Composable
private fun TimeChips(selected: TimeChip, backdrop: CoreBackdropHandle, onSelect: (TimeChip) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((chip, label) in listOf(TimeChip.Today to R.string.import_today, TimeChip.ThisWeek to R.string.import_week,
            TimeChip.ThisMonth to R.string.import_month, TimeChip.All to R.string.map_filter_all)) {
            val on = chip == selected
            val content: @Composable BoxScope.() -> Unit = {
                Text(stringResource(label), Modifier.align(Alignment.Center).padding(horizontal = 14.dp, vertical = 12.dp),
                    color = if (on) MoriColorPrimitives.deepWarm else MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary, maxLines = 1)
            }
            MoriCoreGlassPanel(if (on) CoreSurface.Selected else CoreSurface.Soft, backdrop, MoriShapes.radius999,
                unavailable = { content() }, Modifier.heightIn(min = 44.dp)
                    .selectable(on, role = Role.Tab, onClick = { onSelect(chip) }), content = content)
        }
    }
}

/**
 * Selectable photo 32:1041: 112 × 125, radius 16, the photo cropped; chosen: Selected photo 32:1043 (24 dp Violet circle
 * at 8 from the top and right, Icon/check 16). One accessible checkbox per photo, named by its day.
 */
@Composable
private fun PhotoCell(photo: LibraryPhoto, selected: Boolean, thumbnail: (LibraryPhoto, Int) -> Bitmap?, onToggle: () -> Unit) {
    val px = with(LocalDensity.current) { 125.dp.roundToPx() }
    val bitmap = rememberBitmap(photo, px, thumbnail)
    val label = stringResource(R.string.import_photo, formatCaptureDay(photo.takenAtMillis, full = true))
    val shape = RoundedCornerShape(MoriShapes.radius16)
    val state = stringResource(photoCellState(selected))
    // clearAndSetSemantics, not semantics: with a description of its own and children, a merging node moves the
    // description to a separate (fake) child node, so no single node said both the day and the checkbox state
    // (UI15 E finding, UI16 A+1). Cleared children: the label, the state and the toggle live on this one node.
    Box(Modifier.fillMaxWidth().aspectRatio(112f / 125f).clip(shape).background(MoriColorPrimitives.softWarm)
        .toggleable(selected, role = Role.Checkbox, onValueChange = { onToggle() })
        .clearAndSetSemantics { contentDescription = label; stateDescription = state }) {
        // UI17 F: the library thumbnail is being made (MediaStore): a moving placeholder until it arrives.
        if (bitmap == null) Box(Modifier.fillMaxSize().moriSkeleton())
        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (selected) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp).size(24.dp)
                .background(MoriColorPrimitives.warmFill, CircleShape), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.gallery_icon_check), null, Modifier.size(16.dp),
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White))
            }
        }
    }
}

/**
 * C.4 Suggested Memory 32:1095: "Dành cho bạn"; H1 "✨ Chúng mình tìm thấy một ký ức."; Media/Photo Collage 32:1105
 * (353 × 196: one photo filling the left, two 128 wide on the right, gap 8, radius 20); the counts line; Privacy/Private;
 * "Chỉnh sửa" / "Bỏ qua"; fixed footer: Icon/lock 14 + "Chỉ mình tôi", CTA "Tạo ký ức".
 * Not shown (inferred): the place title ("ĐÀ LẠT") and Map/Canvas, which need a place-name lookup or map tiles (the
 * import reads nothing from the network). Added (inferred, UI14 B5): the proposed location and "Bỏ vị trí" / "Giữ vị trí".
 * "Chỉnh sửa" (UI17 L) opens the name and note fields of 985:283 on this screen; its people, tags and audience rows
 * are not shown (they need Friends tagging and audiences that do not exist yet).
 */
@Composable
private fun SuggestionScreen(
    step: ImportStep.Suggest,
    problem: ImportProblem?,
    thumbnail: (LibraryPhoto, Int) -> Bitmap?,
    viewModel: ImportViewModel,
    onSkip: () -> Unit,
    recipients: MemoryRecipients,
) {
    val backdrop = rememberCoreBackdrop()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            TopNavigation(stringResource(R.string.suggest_nav)) { recipients.keepPrivate(); viewModel.backToGrid() }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.suggest_title), Modifier.semantics { heading() },
                    color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
                Collage(step.chosen, thumbnail)
                if (step.chosen.size >= 2) PhotoOrder(step.chosen, thumbnail, viewModel::movePhoto)
                val s = step.suggestion
                Text(stringResource(R.string.suggest_counts, pluralStringResource(R.plurals.count_photos, s.photos, s.photos), pluralStringResource(R.plurals.count_spots, s.places, s.places), pluralStringResource(R.plurals.count_days, s.days, s.days)),
                    color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                s.location?.let {
                    val placeLookup by viewModel.placeLookup.collectAsState()
                    Text(if (step.keepLocation) stringResource(R.string.suggest_location, placeLabel(placeLookup))
                        else stringResource(R.string.suggest_location_removed),
                        color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                    MoriGhostButton(stringResource(if (step.keepLocation) R.string.suggest_remove_location
                        else R.string.suggest_keep_location), { viewModel.keepLocation(!step.keepLocation) },
                        Modifier.fillMaxWidth())
                }
                if (step.editing) {
                    // UI17 L: 985:283's name field and note area (the same fields as C.5).
                    AuthField(viewModel.title, R.string.memory_title_placeholder, R.drawable.auth_icon_user, backdrop,
                        error = null, readOnly = false, imeAction = ImeAction.Next, onImeAction = {},
                        label = R.string.memory_title_label, capitalization = KeyboardCapitalization.Sentences)
                    MemoryNoteField(viewModel.note)
                }
                val draft by recipients.state.collectAsState()
                val audience = viewModel.state.collectAsState().value.audience
                PrivacyBadge(backdrop, draft.draft?.group ?: audience, onChange = { group ->
                    if (group == Audience.Private) recipients.keepPrivate() else recipients.open(group, null)
                })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!step.editing) {
                        val edit = stringResource(R.string.suggest_edit)
                        MoriCoreButton(edit, viewModel::edit, backdrop, unavailable = {
                            CoreUnavailableAction(edit, MoriColorPrimitives.warm, viewModel::edit)
                        }, Modifier.weight(1f), variant = MoriCoreButtonVariant.Secondary)
                    }
                    MoriGhostButton(stringResource(R.string.suggest_skip), onSkip, Modifier.weight(1f))
                }
            }
            // Fixed save footer 46:1935.
            Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 20.dp,
                vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val recipientState by recipients.state.collectAsState()
                val draft = recipientState.draft
                val create = if (draft == null) stringResource(R.string.suggest_create)
                    else pluralStringResource(R.plurals.recipient_send_to, draft.viewers.size, draft.viewers.size)
                val submit = { if (draft == null) viewModel.create() else recipients.sendDraft(step.keepLocation, viewModel::create) }
                MoriCoreButton(create, submit, backdrop, unavailable = {
                    CoreUnavailableAction(create, MoriColorPrimitives.warm, submit)
                }, Modifier.fillMaxWidth())
            }
        }
        val message = when {
            problem == ImportProblem.NothingReadable -> stringResource(R.string.import_nothing_readable)
            problem == ImportProblem.StorageFailed -> stringResource(R.string.memory_save_failed)
            else -> null
        }
        if (message != null) {
            MoriNotice(message, Modifier.align(Alignment.BottomCenter), lift = 140.dp)
        }
    }
}

/** Media/Photo Collage 32:1105 with the first three chosen photos (one or two: they share the width; inferred). */
@Composable
private fun Collage(chosen: List<LibraryPhoto>, thumbnail: (LibraryPhoto, Int) -> Bitmap?) {
    val shape = RoundedCornerShape(MoriShapes.radius20)
    val px = with(LocalDensity.current) { 240.dp.roundToPx() }
    @Composable
    fun Photo(photo: LibraryPhoto, modifier: Modifier) {
        val bitmap = rememberBitmap(photo, px, thumbnail)
        Box(modifier.clip(shape).background(MoriColorPrimitives.softWarm)) {
            bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
    }
    Row(Modifier.fillMaxWidth().height(196.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Photo(chosen[0], Modifier.weight(1f).fillMaxSize())
        when {
            chosen.size >= 3 -> Column(Modifier.width(128.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Photo(chosen[1], Modifier.fillMaxWidth().weight(1f))
                Photo(chosen[2], Modifier.fillMaxWidth().weight(1f))
            }
            chosen.size == 2 -> Photo(chosen[1], Modifier.weight(1f).fillMaxSize())
        }
    }
}

/**
 * C.4 photo order (owner request 2026-11-04; Reorderable 3.1.0): hold a photo, then drag it along the row; the others
 * make room with a spring and the first one is the cover. The row still scrolls with a plain swipe (dragging starts
 * only after the long press). TalkBack: "Đưa sang trái / phải" actions on every photo.
 */
@Composable
private fun PhotoOrder(chosen: List<LibraryPhoto>, thumbnail: (LibraryPhoto, Int) -> Bitmap?, onMove: (Int, Int) -> Unit) {
    val px = with(LocalDensity.current) { 72.dp.roundToPx() }
    val listState = rememberLazyListState()
    val haptic = LocalView.current
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        onMove(from.index, to.index)
        haptic.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.suggest_order_hint), color = MoriColorPrimitives.globalSecondaryText,
            style = MoriTypography.caption)
        LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(chosen, key = { _, photo -> photo.id }) { index, photo ->
                ReorderableItem(reorder, key = photo.id) { dragging ->
                    val lift by animateFloatAsState(if (dragging) 1.08f else 1f, MoriMotion.stiff(), label = "lift")
                    val bitmap = rememberBitmap(photo, px, thumbnail)
                    val left = stringResource(R.string.suggest_order_left)
                    val right = stringResource(R.string.suggest_order_right)
                    val label = stringResource(if (index == 0) R.string.suggest_order_cover else R.string.suggest_order_photo,
                        index + 1)
                    Box(Modifier.size(72.dp).graphicsLayer { scaleX = lift; scaleY = lift; shadowElevation = if (dragging) 12f else 0f
                        shape = RoundedCornerShape(14.dp); clip = true }
                        .background(MoriColorPrimitives.softWarm)
                        .longPressDraggableHandle()
                        .semantics {
                            contentDescription = label
                            customActions = listOfNotNull(
                                if (index > 0) CustomAccessibilityAction(left) { onMove(index, index - 1); true } else null,
                                if (index < chosen.lastIndex) CustomAccessibilityAction(right) { onMove(index, index + 1); true } else null,
                            )
                        }) {
                        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                        if (index == 0) {
                            Text(stringResource(R.string.suggest_order_cover_badge), Modifier.align(Alignment.BottomCenter)
                                .fillMaxWidth().background(MoriColorPrimitives.warmFill.copy(alpha = 0.85f))
                                .clearAndSetSemantics { }, color = MoriColorPrimitives.white,
                                style = MoriTypography.caption, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}
