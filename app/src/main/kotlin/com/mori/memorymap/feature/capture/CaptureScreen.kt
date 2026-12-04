package com.mori.memorymap.feature.capture

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput

import com.mori.memorymap.designsystem.moriEntrance
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.EntranceStyle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.State
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateValueAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.draw.clip
import android.content.Intent
import com.mori.memorymap.feature.friends.Friend
import androidx.activity.compose.BackHandler
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MORI_NOTICE_MILLIS
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriNotice
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.designsystem.rememberPressHaptic
import com.mori.memorymap.feature.map.MainBottomNav
import com.mori.memorymap.feature.map.MainTab
import com.mori.memorymap.feature.map.reserveBottomNavSpace
import com.mori.memorymap.feature.map.fullMainBottomNavHeight
import com.mori.memorymap.feature.map.KeepBottomNavVisible
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.permission.AndroidPermissionAccess
import com.mori.memorymap.feature.permission.CameraPermission
import com.mori.memorymap.feature.permission.PermissionGrant
import com.mori.memorymap.feature.permission.PermissionRules
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Where the camera leads. The host maps these to routes (Friends / Profile go through the session check). */
enum class CaptureDestination { Gallery, Friends, Profile, FriendMemories, Invite, Studio }

/**
 * The camera (UI17 G, owner's reference; recorded as "thiết kế do chủ sở hữu yêu cầu, không có trong Figma"). Top bar:
 * close (back to where the camera was opened), "N Bạn bè" (→ Bạn bè), the avatar (→ Cá nhân). The rounded live preview
 * with flash (when the camera has one) and the zoom levels the device really supports (tap: spring; hold and drag: a
 * dial with a tick at each level). Gallery (→ Import), shutter with the gold ring, flip (when a second camera exists).
 * "Lịch sử" with the number of memories of the last 7 days (→ Dòng thời gian). The Mori bottom navigation stays.
 * Permission: asked once when the screen opens; a denial shows the reason and a retry, a permanent one opens Settings.
 */
@Composable
internal fun CaptureScreen(
    viewModel: CaptureViewModel,
    onClose: () -> Unit,
    onCaptured: (String) -> Unit,
    onNavigate: (CaptureDestination) -> Unit,
    onSelectTab: (MainTab) -> Unit = {},
    onOpenFriend: (Friend) -> Unit = {},
) {
    val activity = LocalActivity.current ?: return
    val state by viewModel.state.collectAsState()
    val published = com.mori.memorymap.feature.map.LocalMapActivity.current.feed
    val newPosts = remember(published.memories, published.seen) {
        published.memories.count { it.photo != null && it.key !in published.seen }
    }
    val openFriendMemories by androidx.compose.runtime.rememberUpdatedState {
        onNavigate(CaptureDestination.FriendMemories)
    }
    val plus = com.mori.memorymap.feature.plus.rememberPlusOn()
    val controls by com.mori.memorymap.feature.control.AppControlStore.state.collectAsState()
    val studioAvailable = plus && controls.enabled(com.mori.memorymap.feature.plus.PlusDestination.CameraStudio)
    val studio = studioStyle()
    val foldDisplay = foldCameraDisplay()
    val cover = foldDisplay.compact
    var toolsOpen by rememberSaveable { mutableStateOf(false) }
    var coverHelp by rememberSaveable { mutableStateOf(false) }
    var pose by remember { mutableStateOf<BoothCountdown?>(null) }
    var boothFrames by remember { mutableStateOf(emptyList<ImageBitmap>()) }
    var boothJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(plus) {
        if (!plus && (state.look.plus || state.booth.plus)) viewModel.setTools(state.look, state.strength, state.booth, state.guides, false)
    }
    val access = remember(activity) { AndroidPermissionAccess(activity, CameraPermission) }
    var grant by remember { mutableStateOf(access.current()) }
    var asked by rememberSaveable { mutableStateOf(false) }
    var requesting by rememberSaveable { mutableStateOf(false) }
    var rationaleBefore by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        requesting = false
        grant = access.afterRequest(rationaleBefore)
    }
    val request = {
        if (!requesting) {
            requesting = true
            asked = true
            rationaleBefore = access.showRationale()
            launcher.launch(access.requested.toTypedArray())
        }
    }
    LifecycleResumeEffect(access) {
        requesting = false
        grant = access.current()
        viewModel.refreshPeople()
        onPauseOrDispose { }
    }
    // Ask once when the camera opens; a recreation (rotation, process restore) keeps `asked` and never asks again.
    LaunchedEffect(Unit) { if (!asked && grant == PermissionGrant.Denied) request() }
    LaunchedEffect(state.captured) { state.captured?.let { viewModel.capturedHandled(it); onCaptured(it) } }

    val granted = PermissionRules.allowsContinue(grant)
    val density = LocalDensity.current
    val topInset = if (cover) WindowInsets.safeDrawing else WindowInsets.statusBars
    val statusTop = with(density) { topInset.getTop(this).toDp() }
    val coverInset = if (cover) with(density) { WindowInsets.safeDrawing.getBottom(this).toDp() } else 0.dp
    val fullNavHeight = if (cover) coverInset else fullMainBottomNavHeight()
    val flash = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val haptic = rememberPressHaptic()
    var camera by remember { mutableStateOf<CameraSession?>(null) }
    val backdrop = rememberCoreBackdrop()
    var friendsOpen by remember { mutableStateOf(false) }
    val faceTracker = remember { BoothFaceTracker() }
    var boothFaces by remember { mutableStateOf(emptyList<TrackedBoothFace>()) }
    val boothProp = state.boothStyle.prop.takeIf { state.booth != BoothMode.Single } ?: BoothProp.None
    BackHandler(enabled = friendsOpen) { friendsOpen = false }
    DisposableEffect(viewModel, friendsOpen) {
        if (friendsOpen) viewModel.watchFriendAvatars(true)
        onDispose { if (friendsOpen) viewModel.watchFriendAvatars(false) }
    }
    val fx = remember { ViewfinderFx() }
    val recorder = rememberHoldRecorder(activity, viewModel) { camera }
    var flipTurns by rememberSaveable { mutableIntStateOf(0) }
    var countdown by remember { mutableStateOf<Int?>(null) }
    val countdownSweep = remember { Animatable(0f) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }
    var chip by remember { mutableStateOf("" to 0) }
    LifecycleResumeEffect(viewModel) {
        onPauseOrDispose { countdownJob?.cancel(); boothJob?.cancel() }
    }
    val session = camera
    val streaming = session?.streaming == true
    // Opened from another screen (not back from its own photo preview): the camera grows out of its button.
    val openingNow = LocalCameraOpening.current
    val opening = remember { openingNow }
    // While the camera opens, the camera itself waits (CameraOpening calls back when its motion is done).
    var cameraOn by remember { mutableStateOf(!opening) }
    val studioAnimation = studioPhase(studio, visible = cameraOn && !state.recording && com.mori.memorymap.designsystem.tabShown())
    val firstFrames = remember { BooleanArray(1) }
    // The iris opens over the first frames, closes when they stop (leaving, background) and opens again on return.
    LaunchedEffect(streaming) {
        if (fx.flipping) return@LaunchedEffect
        if (streaming) {
            // A soft tick as the lens first opens, the camera "waking up" under the hand.
            if (!firstFrames[0] && opening) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            firstFrames[0] = true
            fx.openIris()
        } else fx.cover.animateTo(1f, tween(140))
    }
    fun say(text: String) { chip = text to chip.second + 1 }
    val coverFailed = stringResource(R.string.camera_cover_failed)
    val dualCover = rememberDualCoverCamera(activity, foldDisplay.foldable && !cover) { say(coverFailed) }
    SideEffect {
        dualCover?.updateAppearance(studio, studioAnimation, pose, countdown,
            reservesTimer = state.booth != BoothMode.Single || state.timer != SelfTimer.Off || countdown != null)
    }
    LaunchedEffect(streaming, dualCover, dualCover?.canStart, dualCover?.foreground) {
        if (streaming) dualCover?.startAutomatically()
    }
    val coverSink: ((android.graphics.Bitmap, Boolean, List<BoothFace>) -> Unit)? = dualCover?.takeIf { it.showing }?.let { output ->
        { bitmap, front, faces -> output.showFrame(bitmap, front, faces, state.look, state.strength, boothProp) }
    }
    val lockedText = stringResource(R.string.capture_focus_locked)
    val flashChip = stringResource(R.string.capture_flash_chip, stringResource(flashValue(session?.flash?.next() ?: CameraFlash.Off)))
    val timerChip = timerText(state.timer.next())

    /** Flip (button or double tap): a dark cover closes over the frames while a lens turns over on it, the camera
     *  changes, and the iris opens on the new camera's first frames. */
    fun flip() {
        val current = camera ?: return
        if (!current.hasFront) { viewModel.notice(CaptureNotice.NoFrontCamera); return }
        if (fx.flipping || viewModel.state.value.capturing || countdown != null) return
        fx.flipping = true
        flipTurns++
        haptic()
        fx.clearFocus()
        scope.launch {
            try {
                coroutineScope {
                    launch { fx.turn.snapTo(0f); fx.turn.animateTo(180f, tween(FLIP_TURN_MILLIS, easing = FastOutSlowInEasing)) }
                    fx.iris.snapTo(0f)
                    fx.cover.animateTo(1f, tween(150))
                    current.flip()
                    delay(80)
                    withTimeoutOrNull(1_200) { snapshotFlow { current.streaming }.first { it } }
                }
                fx.turn.snapTo(0f)
                fx.openIris()
            } finally {
                fx.flipping = false
            }
        }
    }

    KeepBottomNavVisible(friendsOpen || toolsOpen || coverHelp || state.recording || pose != null || countdown != null)
    CameraOpening(opening, onOpened = { cameraOn = true }) {
    MoriEntranceHost(play = opening, delayMillis = OPENING_CONTROLS_DELAY_MILLIS) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropSource(backdrop, 0).calmBackground())
        if (studio != null) StudioBackdropArt(studio, studioAnimation, Modifier.matchParentSize())
        val dockLift = if (cover) 0.dp else cameraDockLift(maxHeight)
        val stripSpace = if (state.booth == BoothMode.Single) 0.dp else if (maxHeight >= 570.dp) 64.dp else 48.dp
        val reserved = fullNavHeight + dockLift + stripSpace
        val card = previewCard(maxWidth, maxHeight, statusTop, reserved, state.ratio, cover)
        val stage = previewStage(maxWidth, maxHeight, statusTop, reserved, cover)
        // The card in the stage's own coordinates (dp); its outline morphs to a new ratio with the soft spring, read
        // only in the layer and in placement (the frames never move with it, see below).
        val target = Rect(card.left - stage.left, card.top - stage.top, card.right - stage.left, card.bottom - stage.top)
        val frame = animateValueAsState(target, Rect.VectorConverter, MoriMotion.soft(), label = "cardFrame")
        var ratiosOpen by rememberSaveable { mutableStateOf(false) }

        /** The shutter fires: the card dips and springs back under the white flash, then the photo is made. */
        fun shoot() {
            val current = camera ?: return
            if (!viewModel.startCapture()) return
            fx.punch(scope)
            scope.launch { flash.snapTo(0.72f); delay(120); flash.animateTo(0f, tween(240, easing = EaseOut)) }
            // The whole card is the photo: the preview fills it, so the crop is the full preview.
            val whole = Rect(0f, 0f, card.width, card.height)
            if (state.booth != BoothMode.Single) {
                val mode = state.booth
                val look = state.look
                val strength = state.strength
                val style = state.boothStyle
                boothFrames = emptyList()
                boothJob = scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                    try {
                        viewModel.storePending { file ->
                            writePhotoBooth(file, mode, look, strength, style, onPose = { next ->
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                                    pose = next
                                    if (next.seconds > 0) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                            }, onFrame = { frame ->
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                                    boothFrames = boothFrames + frame.asImageBitmap()
                                }
                            }, capture = { current.nextImage(whole, whole.size) })
                        }
                    } finally { pose = null; boothFrames = emptyList() }
                }
                return
            }
            val look = state.look
            val strength = state.strength
            current.capture(whole, whole.size, onImage = { image ->
                viewModel.store { file -> writeCapture(image, file, look, strength) }
            }, onError = viewModel::captureFailed)
        }
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(statusTop + TopBarGap))
            Box(Modifier.moriEntrance(EntranceStyle.Drop, order = 0, fade = false)) {
                if (cover) {
                    Box(Modifier.fillMaxWidth().height(TopBarHeight).padding(horizontal = 12.dp)) {
                        Box(Modifier.align(Alignment.CenterStart)) {
                            DarkIconButton(R.drawable.camera_icon_close, stringResource(R.string.capture_close), onClick = onClose)
                        }
                        Text(stringResource(R.string.camera_cover_title), Modifier.align(Alignment.Center).padding(horizontal = 50.dp),
                            style = com.mori.memorymap.designsystem.MoriTypography.title,
                            color = com.mori.memorymap.designsystem.MoriColorPrimitives.globalText, maxLines = 1)
                        if (!state.capturing && !state.recording && countdown == null) Box(Modifier.align(Alignment.CenterEnd)) {
                            DarkIconButton(R.drawable.line_icon_palette, stringResource(R.string.camera_tools),
                                guideBody = stringResource(R.string.guide_camera_tools), onClick = { toolsOpen = true })
                        }
                    }
                } else TopBar(state, onClose, onNavigate, onFriends = {
                    // Signed in with a readable list: the drop-down; otherwise the Friends tab (Login for a guest).
                    if (state.friends != null) friendsOpen = !friendsOpen else onNavigate(CaptureDestination.Friends)
                })
            }
            Spacer(Modifier.height(if (cover) CoverGap else PreviewGap))
            Box(Modifier.align(Alignment.CenterHorizontally).size(stage.width.dp, stage.height.dp)) {
                val live = granted && session != null && session.available
                // The dark card, clipped to the morphing outline. The frames take the new ratio's place and size at
                // once (one change of the camera surface: moving or resizing it on every frame cost 55–130 ms frames
                // on the Samsung); the dark card shows where they are cropped while the outline catches up.
                Box(Modifier.matchParentSize().graphicsLayer {
                    shape = FrameShape(frame.value, PreviewRadius.toPx(), this.density)
                    clip = true
                }.background(CameraText)) {
                    Box(Modifier.offset(target.left.dp, target.top.dp).requiredSize(target.width.dp, target.height.dp)) {
                        if (granted && cameraOn) CameraPreview(onSession = { camera = it }, look = state.look, strength = state.strength,
                            trackFaces = boothProp != BoothProp.None, onFaces = { boothFaces = faceTracker.track(it) },
                            coverPhotoOnly = state.booth != BoothMode.Single, onCoverFrame = coverSink,
                            onCoverUnavailable = { dualCover?.cameraUnavailable() })
                        if (live) {
                            if (state.guides) CameraGuides()
                            if (boothProp != BoothProp.None) BoothPropOverlay(boothProp, boothFaces)
                            ViewfinderGestures(session, fx, onFlip = ::flip, onLock = { say(lockedText) })
                            ViewfinderOverlay(fx, hasExposure = !session.exposureRange.isEmpty())
                        }
                    }
                // Shutter flash (B.3 32:522), inside the card only.
                Box(Modifier.matchParentSize().graphicsLayer { alpha = flash.value }.background(Color.White)
                    .clearAndSetSemantics { })
                }
                // The card's own controls follow the outline (placement only).
                Box(Modifier.matchParentSize().followFrame(frame)) {
                val roomyChrome = !cover || target.width >= 200f && target.height >= 135f
                if (studio != null) StudioFrameArt(studio, studioAnimation, Modifier.matchParentSize())
                if (!granted || session?.available == false) {
                    PermissionOrUnavailablePanel(grant, session?.available == false, request = request, openSettings = {
                        activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", activity.packageName, null)))
                    })
                }
                RecordingEdge(state.recording, PreviewRadius)
                // While recording the ratio is locked and the card's buttons step aside (Figma "Ratio locked").
                LaunchedEffect(state.recording) { if (state.recording) ratiosOpen = false }
                RecordingPill(state.recording, session?.recordedSeconds ?: 0, Modifier.align(Alignment.TopCenter)
                    .padding(top = PreviewInset + 6.dp))
                if (live && !cover && session.hasFlash && !state.recording) {
                    FlashButton(session.flash, { say(flashChip); session.cycleFlash() },
                        Modifier.align(Alignment.TopStart).padding(PreviewInset).moriEntrance(EntranceStyle.Pop, order = 2, fade = false))
                }
                if (live && (foldDisplay.showCoverHelp || dualCover?.supported == true) &&
                    !state.recording && !state.capturing && countdown == null) {
                    val place = if (target.width >= 222f) Modifier.align(Alignment.TopStart)
                        .padding(top = PreviewInset, start = PreviewInset + if (session.hasFlash) PreviewButton + 7.dp else 0.dp)
                    else Modifier.align(Alignment.CenterStart).padding(start = PreviewInset)
                    val label = when {
                        dualCover?.running == true -> R.string.camera_cover_off
                        dualCover?.canStart == true -> R.string.camera_cover_on
                        else -> R.string.camera_cover_title
                    }
                    Box(place) {
                        DarkIconButton(R.drawable.camera_icon_cover_preview, stringResource(label),
                            iconTint = if (dualCover?.showing == true) Color(0xFFFFDB9B) else Color.White,
                            guideBody = stringResource(if (dualCover?.supported == true) R.string.camera_cover_dual_guide else R.string.camera_cover_guide),
                            onClick = {
                                if (dualCover != null && (dualCover.running || dualCover.canStart)) dualCover.toggle()
                                else if (foldDisplay.showCoverHelp) coverHelp = true
                                else say(coverFailed)
                            })
                    }
                }
                if (live && roomyChrome && !state.recording && !state.capturing && countdown == null) {
                    TimerButton(state.timer, { say(timerChip); viewModel.cycleTimer() }, Modifier.align(Alignment.TopEnd)
                        .padding(top = PreviewInset, end = PreviewInset + PreviewButton + 6.dp).moriEntrance(EntranceStyle.Pop, order = 3, fade = false))
                    RatioButton(state.ratio, { ratiosOpen = !ratiosOpen }, Modifier.align(Alignment.TopEnd).padding(PreviewInset)
                        .moriEntrance(EntranceStyle.Pop, order = 4, fade = false))
                    if (ratiosOpen) RatioPanel(state.ratio, onPick = {
                        if (it != state.ratio) fx.ratioChanged(scope)
                        viewModel.chooseRatio(it)
                        ratiosOpen = false
                    }, onDismiss = { ratiosOpen = false })
                }
                if (live) {
                    val showTools = !state.recording && !state.capturing && countdown == null
                    Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(PreviewInset),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (showTools && !cover) DarkIconButton(R.drawable.line_icon_palette, stringResource(R.string.camera_tools),
                            iconTint = Color.White, guideBody = stringResource(R.string.guide_camera_tools),
                            onClick = { ratiosOpen = false; toolsOpen = true })
                        if (session.presets.isNotEmpty() && (!cover || target.width >= 135f)) {
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                CameraZoomSelector(session, Modifier.moriEntrance(EntranceStyle.Rise, order = 3, fade = false))
                            }
                        }
                    }
                }
                // Without levels (most front cameras) a pinch shows its ratio in a bubble instead of the wheel.
                if (live && (session.presets.isEmpty() || cover && target.width < 135f)) {
                    ZoomBubble(fx, Modifier.align(Alignment.Center))
                }
                if (!cover) CountdownNumber(countdown ?: 0, Modifier.align(Alignment.Center))
                CardChip(chip.first, chip.second, Modifier.align(Alignment.TopCenter)
                    .padding(top = PreviewInset + PreviewButton + 10.dp))
                }
            }
            Spacer(Modifier.weight(1f).heightIn(min = if (cover) CoverGap else ControlsGap))
            if (stripSpace > 0.dp) BoothFrameTray(state.booth.count, pose?.photo, boothFrames,
                Modifier.align(Alignment.CenterHorizontally).height(stripSpace))
            // The shutter sits exactly on the screen's centre line, like "Lịch sử" under it (owner 2026-11-11: the row
            // spaced its three buttons apart, and their different widths pushed the shutter 4 dp off centre).
            Box(Modifier.fillMaxWidth().padding(horizontal = if (cover) 16.dp else 32.dp)) {
                val aside by animateFloatAsState(if (state.recording) 0f else 1f, MoriMotion.stiff(), label = "aside")
                Box(Modifier.align(Alignment.CenterStart).moriEntrance(EntranceStyle.Pop, order = 2, fade = false)
                    .graphicsLayer { alpha = aside; scaleX = 0.8f + 0.2f * aside; scaleY = 0.8f + 0.2f * aside }) {
                    GalleryButton(state.latest?.let(viewModel::photo), onClick = {
                        if (!state.recording && !state.capturing) onNavigate(CaptureDestination.Gallery)
                    })
                }
                val canShoot = granted && session != null && session.available && !state.capturing
                val shutterState = when {
                    state.capturing -> R.string.capture_shutter_busy
                    !granted -> R.string.capture_shutter_no_permission
                    else -> R.string.capture_shutter_starting
                }
                Box(Modifier.align(Alignment.Center)) {
                    Shutter(enabled = canShoot, disabledState = stringResource(shutterState), busy = state.capturing,
                        countdown = if (countdown != null) ({ countdownSweep.value }) else null,
                        recording = state.recording,
                        booth = pose,
                        coverCountdown = countdown.takeIf { cover },
                        diameter = if (cover) CoverShutterSize else ShutterSize,
                        intro = opening,
                        studioAccent = studio?.let { Color(it.accent) },
                        recorded = { (session?.recordedMillis ?: 0L).toFloat() / VIDEO_LIMIT_MILLIS },
                        onClick = {
                            if (boothJob?.isActive == true) {
                                boothJob?.cancel()
                                return@Shutter
                            }
                            // A tap during the self-timer cancels it.
                            if (countdownJob?.isActive == true) {
                                countdownJob?.cancel()
                                return@Shutter
                            }
                            val seconds = state.timer.seconds
                            if (seconds == 0) shoot() else countdownJob = scope.launch {
                                try {
                                    launch {
                                        countdownSweep.snapTo(0f)
                                        countdownSweep.animateTo(1f, tween(seconds * 1000, easing = LinearEasing))
                                    }
                                    for (left in seconds downTo 1) {
                                        countdown = left
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        delay(1_000)
                                    }
                                } finally {
                                    countdown = null
                                }
                                shoot()
                            }
                        },
                        onHoldStart = {
                            if (state.booth == BoothMode.Single && state.look == CameraLook.Original) recorder.start()
                            else say(activity.getString(R.string.camera_photo_only))
                        }, onHoldMove = recorder::move, onHoldEnd = recorder::end)
                }
                Box(Modifier.align(Alignment.CenterEnd).moriEntrance(EntranceStyle.Pop, order = 2, fade = false).graphicsLayer { alpha = aside }) {
                    if (session?.hasFront == false) {
                        DarkIconButton(R.drawable.camera_icon_switch, stringResource(R.string.capture_flip),
                            onClick = { viewModel.notice(CaptureNotice.NoFrontCamera) })
                    } else FlipButton(flipTurns, onClick = { if (!state.recording && !state.capturing) flip() })
                }
            }
            if (cover) Spacer(Modifier.height(CoverGap + coverInset)) else {
                Spacer(Modifier.height(ControlsGap))
                if (!state.recording && !state.capturing && countdown == null) {
                    val pull = Modifier.pointerInput(Unit) {
                        var movement = 0f
                        detectVerticalDragGestures(onDragStart = { movement = 0f }, onDragEnd = {
                            if (movement < -38.dp.toPx()) openFriendMemories()
                        }) { change, delta -> movement += delta; change.consume() }
                    }
                    HistoryButton(newPosts, openFriendMemories,
                        Modifier.align(Alignment.CenterHorizontally).then(pull)
                            .moriEntrance(EntranceStyle.Rise, order = 3, fade = false), HistoryHeight)
                } else Spacer(Modifier.height(HistoryHeight))
                Spacer(Modifier.reserveBottomNavSpace(HistoryGap + dockLift))
            }
        }
        if (toolsOpen) CameraToolsSheet(state, plus, viewModel,
            onStudio = if (studioAvailable) ({ toolsOpen = false; onNavigate(CaptureDestination.Studio) }) else null) { toolsOpen = false }
        if (!cover) Box(Modifier.align(Alignment.BottomCenter)) { MainBottomNav(MainTab.Capture, onSelectTab) }
        if (coverHelp && foldDisplay.showCoverHelp) FoldCoverHelpSheet { coverHelp = false }
        FriendsDropDown(friendsOpen, state.friends.orEmpty(), state.friendProfiles, top = statusTop + TopBarGap + TopBarHeight + 6.dp,
            onClose = { friendsOpen = false },
            onFriend = { friendsOpen = false; onOpenFriend(it) },
            onAll = { friendsOpen = false; onNavigate(CaptureDestination.Friends) },
            onInvite = { friendsOpen = false; onNavigate(CaptureDestination.Invite) })
        state.notice?.let { notice ->
            val serial = state.noticeSerial
            LaunchedEffect(serial) {
                delay(MORI_NOTICE_MILLIS)
                viewModel.noticeShown(serial)
            }
            MoriNotice(stringResource(noticeText(notice)),
                Modifier.align(Alignment.TopCenter).padding(top = statusTop + TopBarGap + TopBarHeight + 8.dp))
        }
    }
    }
    }
}

/** The controls start arriving while the opening circle is still growing, so the two motions read as one. */
private const val OPENING_CONTROLS_DELAY_MILLIS = 60

private fun noticeText(notice: CaptureNotice) = when (notice) {
    CaptureNotice.NoFrontCamera -> R.string.capture_no_front_camera
    CaptureNotice.CaptureFailed -> R.string.capture_failed
    CaptureNotice.VideoFailed -> R.string.capture_video_failed
    CaptureNotice.VideoTooShort -> R.string.capture_video_short
    CaptureNotice.MicNeeded -> R.string.capture_mic_needed
    CaptureNotice.MicBlocked -> R.string.capture_mic_blocked
}
