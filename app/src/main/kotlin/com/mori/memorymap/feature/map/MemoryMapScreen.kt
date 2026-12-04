package com.mori.memorymap.feature.map

import com.mori.memorymap.feature.onboarding.guideAnchor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.togetherWith
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.moriEntrance
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.stateDescription
import com.mori.memorymap.designsystem.MoriMotion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mori.memorymap.feature.control.SocialNoticeOpen
import com.mori.memorymap.R
import com.mori.memorymap.feature.streak.StreakBadge
import com.mori.memorymap.feature.streak.StreakBadgeState
import com.mori.memorymap.feature.streak.StreakCelebration
import com.mori.memorymap.feature.streak.photoCelebrationWords
import com.mori.memorymap.feature.memory.MemoryGroup
import com.mori.memorymap.feature.memory.labelResource
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriCoreButtonVariant
import com.mori.memorymap.feature.permission.LocationPermission
import com.mori.memorymap.feature.onboarding.TourTarget
import com.mori.memorymap.feature.onboarding.tourTarget
import com.mori.memorymap.feature.permission.PermissionRules
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreBackdropOverscan
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.MORI_NOTICE_MILLIS
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriNotice
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import kotlinx.coroutines.delay
import com.mori.memorymap.designsystem.themed

/** Figma 32:354 (393 × 852, status bar 54): offsets below are measured from the bottom of the status bar. */
private val HeaderTop = 8.dp // 62 − 54
private val ScreenPadding = 20.dp
private val HeaderToFilters = 21.dp // 151 − (62 + 68)
private val FiltersToActions = 12.dp // 207 − (151 + 44)
private val ActionGap = 10.dp // 261 − (207 + 44)
private val ActionSize = 44.dp
private val SummaryAboveNav = 16.dp // 754 − 738
private val LocateAboveNav = 27.dp // 754 − 727

/**
 * B.1 Memory Map 32:354. The map is [canvas]: MapLibre on the Vietmap style when the build has a key (pins of the
 * memories that have a location, the user's position only with the grant), else the labelled illustration. Every
 * prototype reaction is a typed [MemoryMapDestination]; Action/pin (no reaction) gives an honest notice.
 * Glass samples an explicit backdrop: the map slot only.
 */
@Composable
internal fun MemoryMapScreen(
    viewModel: MemoryMapViewModel,
    onNavigate: (MemoryMapDestination) -> Unit,
    onOpenMemory: (memoryId: String) -> Unit = {},
    onRequestPlace: (com.mori.memorymap.feature.memory.Memory) -> Unit = {},
    canvas: MemoryMapCanvas = IllustrationMapCanvas,
    /** Streak / Photo Badge 453:4077; null while the streak's data is not known (nothing rather than a wrong 0). */
    streak: StreakBadgeState? = null,
    onStreakLit: () -> Unit = {},
    onStreakCelebrated: () -> Unit = {},
    /** Live location with friends (Mori+); null where there is no account. */
    live: com.mori.memorymap.feature.live.LiveLocationViewModel? = null,
    /** Friends' shared memories with a place (2026-11-17), and what tapping one opens. */
    friendMemories: List<FriendMemoryPin> = emptyList(),
    /** A Mori+ feature from the map's "Khám phá" button (owner 2026-11-17). */
    onPlus: (com.mori.memorymap.feature.plus.PlusDestination) -> Unit = {},
    /** The road really taken (owner request 2026-12-03); null where the host has no recorder (tests, previews). */
    journey: com.mori.memorymap.feature.journey.JourneyViewModel? = null,
) {
    val state by viewModel.state.collectAsState()
    val journeyUi = journey?.state?.collectAsState()?.value
    var journeySheet by remember { mutableStateOf(false) }
    var tray by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val mapActivity = LocalMapActivity.current
    val receivedEmoji = remember(mapActivity.reactions.received) {
        mapActivity.reactions.received.mapValues { (_, rows) -> rows.first().emoji }
    }
    val sentEmoji = remember(mapActivity.reactions.sent) {
        mapActivity.reactions.sent.mapValues { (_, reaction) -> reaction.emoji }
    }
    var ownCards by remember { mutableStateOf(emptyList<String>()) }
    var friendCards by remember { mutableStateOf(emptyList<String>()) }
    var postFly by remember { mutableStateOf<FlyRequest?>(null) }
    var postFlyId by remember { mutableIntStateOf(2_000_000) }
    LaunchedEffect(postFly) {
        if (postFly != null) { delay(950); postFly = null }
    }
    LaunchedEffect(mapActivity.openPin, friendMemories, mapActivity.account) {
        val target = mapActivity.openPin ?: return@LaunchedEffect
        val pin = friendMemories.firstOrNull { it.shareId == target.key }
        if (target.uid == mapActivity.account && pin != null) {
            postFly = FlyRequest(++postFlyId, pin.latitude, pin.longitude, 15.0, millis = 780)
            ownCards = emptyList()
            friendCards = listOf(target.key)
            SocialNoticeOpen.clear(target)
        }
    }
    val liveState = live?.state?.collectAsState()?.value
    // Following a friend: the camera flies to each new position (its own serials, apart from the tour's).
    val followed = liveState?.following?.let { uid -> liveState.pins.firstOrNull { it.uid == uid } }
    val followFly = remember(followed?.uid, followed?.latitude, followed?.longitude) {
        followed?.let { FlyRequest(1_000_000 + (it.atMillis % 1_000_000).toInt(), it.latitude, it.longitude, 16.0, millis = 1_000) }
    }
    val backdrop = rememberCoreBackdrop()
    // Audit B5 (owner's choice, 2026-11-18): while the camera moves, the glass over the map rests on its last frame.
    val mapMoving = remember { mutableStateOf(false) }
    val pageTransition = com.mori.memorymap.designsystem.LocalRouteScope.current?.transition
    // The foreground location grant, read again on every resume (Settings may have changed it): a real map shows the
    // user's position only with it, and never asks for it from here.
    val context = LocalContext.current
    LifecycleResumeEffect(viewModel) {
        val grant = LocationPermission.current(Build.VERSION.SDK_INT) {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        viewModel.locationAccess(PermissionRules.allowsContinue(grant))
        onPauseOrDispose {}
    }
    val density = LocalDensity.current
    val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    // "Bản đồ nghệ thuật" (Mori+, owner request 2026-11-12): the chosen style and its picker (also asked for by Mori+).
    val artStore = remember(context) { MapArtStore.of(context) }
    val chosenArt by artStore.art.collectAsState()
    // Plain Mori (owner 2026-11-17): the classic map; a chosen style shows again once Mori+ is on.
    val plusOn = com.mori.memorymap.feature.plus.rememberPlusOn()
    val art = if (plusOn) chosenArt else MapArt.Classic
    var artSheet by remember { mutableStateOf(false) }
    // The map's own colours change when the overlay starts showing a style (its texture is ready), together.
    var paintedArt by remember { mutableStateOf(art) }
    var artOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset(0.5f, 0.85f)) }
    val artAsked by artStore.pickerRequested.collectAsState()
    LaunchedEffect(artAsked) { if (artAsked) { artSheet = true; artStore.pickerShown() } }
    // "Vị trí trực tiếp" (2026-11-17): turned on from the map itself, or from Mori+'s card, which opens it here.
    var liveSheet by remember { mutableStateOf(false) }
    val liveAsked by com.mori.memorymap.feature.live.LivePanelRequest.requested.collectAsState()
    LaunchedEffect(liveAsked, live) {
        if (liveAsked && live != null) { liveSheet = true; com.mori.memorymap.feature.live.LivePanelRequest.shown() }
    }
    MoriEntranceHost(once = "map") {
    Box(Modifier.fillMaxSize()) {
        // Backdrop source: the map slot (Map/Canvas fills the frame, under the status bar). A map continues past the
        // viewport, and the edge-anchored glass (bottom navigation, header, Map tab) needs a sampling neighbourhood
        // beyond the screen edge; the source is therefore laid out [CoreBackdropOverscan] larger on every side (map
        // background there), while the canvas itself keeps the screen bounds.
        Box(Modifier.fillMaxSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0, frozen = {
            mapMoving.value || pageTransition?.targetState == androidx.compose.animation.EnterExitState.PostExit
        })
            .background(MapBackground)
            .padding(CoreBackdropOverscan)) {
            canvas.Draw(state.canvas.copy(art = if (canvas.showsGeography) paintedArt else art, friends = liveState?.pins.orEmpty(),
                friendMemories = friendMemories, unreadFriends = mapActivity.unreadPins,
                journey = journeyUi?.map ?: state.canvas.journey,
                receivedEmoji = receivedEmoji, sentEmoji = sentEmoji, fly = followFly ?: postFly ?: state.canvas.fly), MemoryMapCanvasEvents(
                onMarkerSelected = { ownCards = listOf(it); friendCards = emptyList() },
                onClusterSelected = viewModel::openCluster,
                onCameraMoved = { camera -> viewModel.cameraMoved(camera); live?.follow(null) },
                onMovingChanged = { moving -> mapMoving.value = moving },
                onLocateRequested = viewModel::locate,
                onLocationPermissionNeeded = { viewModel.mapNotice(MapNotice.LocationNotAllowed) },
                onLocateFailed = { viewModel.mapNotice(MapNotice.PositionUnknown) },
                onStatus = viewModel::mapStatus,
                onFriendSelected = { uid -> live?.select(uid) },
                onMapPhotosSelected = { own, friends -> ownCards = own; friendCards = friends },
            ), Modifier.fillMaxSize())
            if (canvas.showsGeography) MapArtOverlay(art, Modifier.fillMaxSize(), artOrigin) { paintedArt = it }
        }
        // Owner 2026-12-03 (map motion): "Vị trí của tôi" sends three soft rings out from where the map settles, once.
        LocateRipple(state.canvas.locateRequest, state.canvas.myLocationAllowed, Modifier.fillMaxSize())
        // While the flight through memories plays, the screen's own controls step aside (owner request 2026-11-12).
        val calm by animateFloatAsState(if (state.tour == null) 1f else 0f, tween(320), label = "mapCalm")
        Column(Modifier.fillMaxWidth().padding(top = statusTop + HeaderTop).graphicsLayer { alpha = calm }) {
            MapHeader(backdrop, onSearch = { onNavigate(MemoryMapDestination.Search) },
                Modifier.padding(horizontal = ScreenPadding).moriEntrance(EntranceStyle.Drop))
            Spacer(Modifier.height(HeaderToFilters))
            Box(Modifier.moriEntrance(EntranceStyle.Slide).tourTarget(TourTarget.Filters).guideAnchor(TourTarget.Filters.title, TourTarget.Filters.body)) {
                FilterRow(state.year, state.filter, backdrop, onAll = viewModel::clearFilters,
                    onGroup = viewModel::selectGroup, onYear = viewModel::selectYear, onMore = viewModel::openFilters)
            }
            Spacer(Modifier.height(FiltersToActions))
            Row(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding), verticalAlignment = Alignment.Top) {
                // Illustration: the map slot must say it is an illustration (the canvas tells assistive technology).
                if (canvas.attribution != null) {
                    Spacer(Modifier.weight(1f))
                } else {
                    Text(stringResource(R.string.map_illustration_notice), Modifier.weight(1f).padding(end = 12.dp)
                        .clearAndSetSemantics {}, color = MoriColorPrimitives.globalSecondaryText,
                        style = MoriTypography.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Column(Modifier.moriEntrance(EntranceStyle.Pop), verticalArrangement = Arrangement.spacedBy(ActionGap)) {
                    RoundAction(R.drawable.line_icon_bell, R.string.map_notifications, backdrop,
                        Modifier.tourTarget(TourTarget.Notices).guideAnchor(TourTarget.Notices.title, TourTarget.Notices.body)) {
                        onNavigate(MemoryMapDestination.Notifications)
                    }
                    // Action/Import → C.2 32:917, the import sheet over this map (UI14 B).
                    RoundAction(R.drawable.line_icon_image_plus, R.string.map_import, backdrop,
                        Modifier.tourTarget(TourTarget.Import).guideAnchor(TourTarget.Import.title, TourTarget.Import.body), onClick = viewModel::openImport)
                    // Plain Mori (owner 2026-11-18): no Mori+ button on the map; they live in the Mori+ introduction.
                    if (plusOn && canvas.showsGeography) RoundAction(R.drawable.line_icon_brush, R.string.art_title, backdrop) { artSheet = true }
                    if (plusOn && live != null) RoundAction(R.drawable.line_icon_map_pinned, R.string.live_title, backdrop,
                        tint = if (liveState?.pins.isNullOrEmpty()) MoriColorPrimitives.globalText else MoriColorPrimitives.deepWarm) {
                        liveSheet = true
                    }
                    // "Bay qua ký ức": the camera flies through the memories, oldest to newest (real map, two places or more).
                    if (plusOn && canvas.showsGeography && state.canvas.pins.size >= 2) {
                        RoundAction(R.drawable.line_icon_send, R.string.map_tour, backdrop, tint = MoriColorPrimitives.warm,
                            onClick = viewModel::startTour)
                    }
                    // "Khám phá" (owner 2026-11-17: Mori+ in the screens): trips, the 3D world and the passport fan out.
                    if (plusOn) ExploreAction(backdrop, onPlus)
                }
            }
        }
        // A time capsule whose day has come, or whose place the user is at (Mori+).
        val capsuleNow = remember(state.capsules) { System.currentTimeMillis() }
        var here by remember { mutableStateOf<com.mori.memorymap.feature.memory.MemoryLocation?>(null) }
        LifecycleResumeEffect(state.capsules) {
            if (state.capsules.any { it.capsule?.atPlace == true }) here = com.mori.memorymap.feature.plus.lastKnownHere(context)
            onPauseOrDispose {}
        }
        val readyCapsule = state.capsules.firstOrNull { com.mori.memorymap.feature.memory.capsuleReady(it, capsuleNow, here) }
        if (state.tour == null && readyCapsule != null) {
            com.mori.memorymap.feature.plus.CapsuleReadyCard(onOpen = { onOpenMemory(readyCapsule.id) },
                Modifier.align(Alignment.BottomCenter).padding(horizontal = ScreenPadding)
                    .reserveBottomNavSpace(SummaryAboveNav + 204.dp))
        }
        if (state.tour == null) {
            OnThisDayCard(state.onThisDay, viewModel::photo, onOpen = { memory -> viewModel.onThisDayDone(); onOpenMemory(memory.id) },
                onClose = viewModel::onThisDayDone, Modifier.align(Alignment.BottomStart)
                    .padding(horizontal = ScreenPadding).reserveBottomNavSpace(SummaryAboveNav + 118.dp))
        }
        // Owner request 2026-12-04: the year summary, the streak and Hành trình fold into one round button whose tray
        // opens above it, so the map stays clear. A tap anywhere else, or Back, closes the tray.
        val trayClose = { tray = false }
        if (tray) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { tray = false } })
        BackHandler(tray, trayClose)
        // Fixed above the open dock (owner 2026-12-04: when a tap brought the dock up, the glass buttons riding on it
        // stuttered — each frame re-blurred the map behind them). Only the dock moves now.
        val dockHeight = fullMainBottomNavHeight()
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .moriEntrance(EntranceStyle.Rise).graphicsLayer { alpha = calm; translationY = -dockHeight.toPx() }) {
            Box(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding)) {
                // The tray stays composed (its glass and the streak flame are ready) and is only placed while it shows,
                // so opening it builds nothing: it fades and rises 10 dp, a layer-only animation (owner 2026-12-04: the
                // first version, composed and scaled on open, stuttered).
                val trayShown by animateFloatAsState(if (tray) 1f else 0f,
                    tween(if (tray) 220 else 140, easing = MoriMotion.EmphasizedDecelerate), label = "trayShown")
                Column(Modifier.align(Alignment.BottomStart)
                    .padding(bottom = LocateAboveNav + ActionSize + 10.dp, end = ActionSize + 12.dp)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) { if (trayShown > 0f) placeable.placeWithLayer(0, 0) {
                            alpha = trayShown
                            translationY = (1f - trayShown) * 10.dp.toPx()
                        } }
                    }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    YearSummaryCapsule(state.summary, backdrop, Modifier) {
                        tray = false; onNavigate(MemoryMapDestination.YearStats)
                    }
                    if (streak != null) StreakBadge(streak, onClick = { tray = false; onNavigate(MemoryMapDestination.Streak) },
                        onIgnited = onStreakLit)
                    if (journeyUi != null && canvas.showsGeography)
                        com.mori.memorymap.feature.journey.JourneyChip(journeyUi, backdrop) { tray = false; journeySheet = true }
                }
                MapTrayButton(tray, backdrop, Modifier.align(Alignment.BottomStart).padding(bottom = LocateAboveNav),
                    recording = journeyUi?.choice?.active(System.currentTimeMillis()) == true,
                    streakAtRisk = streak?.phase == com.mori.memorymap.feature.streak.StreakPhase.AtRisk) { tray = !tray }
                RoundAction(R.drawable.line_icon_locate_fixed, R.string.map_locate, backdrop,
                    Modifier.align(Alignment.BottomEnd).padding(bottom = LocateAboveNav), tint = MoriColorPrimitives.warm,
                    onClick = if (canvas.showsGeography) viewModel::locateOnMap else viewModel::locate)
            }
            canvas.attribution?.let { credit ->
                Text(credit, Modifier.padding(start = ScreenPadding, bottom = 3.dp)
                    .background(MoriColorPrimitives.surface, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                    color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption, maxLines = 1)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = calm }) {
            MainBottomNav(MainTab.Map) { tab ->
                when (tab) {
                    MainTab.Map -> Unit
                    MainTab.Timeline -> onNavigate(MemoryMapDestination.Timeline)
                    MainTab.Capture -> onNavigate(MemoryMapDestination.Capture)
                    MainTab.Friends -> onNavigate(MemoryMapDestination.Friends)
                    MainTab.Profile -> onNavigate(MemoryMapDestination.Profile)
                }
            }
        }
        if (ownCards.isNotEmpty() || friendCards.isNotEmpty()) {
            MapPhotoCard(ownCards.mapNotNull(viewModel::memory), friendCards.mapNotNull { id ->
                friendMemories.firstOrNull { it.shareId == id }
            }, viewModel::photo, onOpenMemory, onRequestPlace) { ownCards = emptyList(); friendCards = emptyList() }
        }
        if (state.importSheet) {
            BackHandler(onBack = viewModel::closeImport)
            MemoryImportSheet(backdrop, bottomClearance = mainBottomNavHeight() + 8.dp,
                onChoose = { viewModel.closeImport(); onNavigate(MemoryMapDestination.Import) },
                onClose = viewModel::closeImport)
        }
        // A live friend's card, and a short word when a friend sets off (Mori+).
        liveState?.selected?.let { uid -> liveState.pins.firstOrNull { it.uid == uid } }?.let { pin ->
            val hereNow = remember(pin.uid) { com.mori.memorymap.feature.plus.lastKnownHere(context)?.let { it.latitude to it.longitude } }
            com.mori.memorymap.feature.live.LiveFriendCard(pin, hereNow, System.currentTimeMillis(), following = liveState.following == pin.uid,
                autoFollow = pin.uid in liveState.autoFollow,
                onFollow = { live?.follow(if (liveState.following == pin.uid) null else pin.uid) },
                onAuto = { live?.toggleAutoFollow(pin.uid) }, onClose = { live?.select(null) },
                modifier = Modifier.align(Alignment.BottomCenter).padding(start = ScreenPadding, end = ScreenPadding,
                    bottom = mainBottomNavHeight() + 12.dp).fillMaxWidth())
        }
        liveState?.startedMoving?.let { (uid, serial) ->
            var shownSerial by remember { mutableStateOf(0) }
            val name = liveState.pins.firstOrNull { it.uid == uid }?.name
            if (serial != shownSerial && name != null) {
                LaunchedEffect(serial) { delay(MORI_NOTICE_MILLIS); shownSerial = serial }
                MoriNotice(stringResource(R.string.live_started_moving, name), Modifier.align(Alignment.BottomCenter), lift = memoryMapNoticeLift())
            }
        }
        if (artSheet) {
            BackHandler { artSheet = false }
            MapArtSheet(art, bottomClearance = mainBottomNavHeight() + 8.dp, onChoose = { chosen, origin ->
                artOrigin = origin
                artStore.choose(chosen)
            },
                onClose = { artSheet = false })
        }
        if (liveSheet && live != null && liveState != null) {
            BackHandler { liveSheet = false }
            com.mori.memorymap.feature.live.LivePanel(liveState, bottomClearance = mainBottomNavHeight() + 8.dp,
                onShare = { friend, span -> live.share(friend, span) },
                onShow = { uid -> live.select(uid); live.follow(uid); liveSheet = false },
                onClose = { liveSheet = false })
        }
        state.tour?.let { tour ->
            BackHandler(onBack = viewModel::stopTour)
            TourOverlay(tour, viewModel::photo, onStep = viewModel::tourStep, onStop = viewModel::stopTour,
                onOpen = { memory -> viewModel.stopTour(); onOpenMemory(memory.id) })
        }
        state.clusterSheet?.let { sheet ->
            BackHandler(onBack = viewModel::closeCluster)
            MapPhotoCard(sheet.memories, emptyList(), viewModel::photo, onOpenMemory, onRequestPlace, viewModel::closeCluster)
        }
        state.filterSheet?.let { sheet ->
            BackHandler(onBack = viewModel::closeFilters)
            MemoryFilterSheet(sheet,
                onYear = viewModel::filterYear, onPlace = viewModel::filterPlace, onReset = viewModel::resetFilters,
                onApply = viewModel::applyFilters, onClose = viewModel::closeFilters, onLocation = viewModel::filterLocation,
                onGroup = viewModel::filterGroup)
        }
        val failure = (state.mapStatus as? MapStatus.Failed)?.failure
        if (canvas.showsGeography && failure != null) {
            MapFailureCard(failure, backdrop, viewModel::retryMap,
                Modifier.align(Alignment.Center).padding(horizontal = ScreenPadding))
        }
        if (state.mapNotice != 0) {
            val serial = state.mapNotice
            LaunchedEffect(serial) {
                delay(MORI_NOTICE_MILLIS)
                viewModel.mapNoticeShown(serial)
            }
            MoriNotice(stringResource(when (state.mapNoticeKind) {
                MapNotice.LocationNotAllowed -> R.string.map_locate_not_allowed
                MapNotice.PositionUnknown -> R.string.map_locate_unknown
            }), Modifier.align(Alignment.BottomCenter), lift = memoryMapNoticeLift())
        }
        if (state.locateNotice != 0) {
            val serial = state.locateNotice
            LaunchedEffect(serial) {
                delay(MORI_NOTICE_MILLIS)
                viewModel.locateNoticeShown(serial)
            }
            MoriNotice(stringResource(R.string.unavailable_locate), Modifier.align(Alignment.BottomCenter),
                lift = memoryMapNoticeLift())
        }
        if (streak != null && streak.celebrate) StreakCelebration(streak.count, photoCelebrationWords(streak.count), onStreakCelebrated) {
            onStreakCelebrated()
            onNavigate(MemoryMapDestination.Streak)
        }
        if (state.savedFeedback != 0) {
            val serial = state.savedFeedback
            LaunchedEffect(serial) {
                delay(MORI_NOTICE_MILLIS)
                viewModel.savedFeedbackShown(serial)
            }
        }
        SavedToast(state.savedFeedback != 0, backdrop, state.savedAudience, Modifier.align(Alignment.BottomCenter)
            .padding(horizontal = ScreenPadding).reserveBottomNavSpace(SummaryAboveNav + 54.dp))
        if (journeySheet && journey != null) com.mori.memorymap.feature.journey.JourneySheet(journey) { journeySheet = false }
    }
    }
}

/**
 * Not in Figma (UI09 E4): a real map that could not load says why, on Soft glass in the middle of the map, with one
 * "Thử lại" (the ViewModel ignores repeated taps within its cooldown). Quota and offline read differently.
 */
@Composable
private fun MapFailureCard(failure: MapFailure, backdrop: CoreBackdropHandle, onRetry: () -> Unit, modifier: Modifier) {
    val text = stringResource(when (failure) {
        MapFailure.Offline -> R.string.map_failure_offline
        MapFailure.QuotaExceeded -> R.string.map_failure_quota
        MapFailure.KeyRejected -> R.string.map_failure_key
        MapFailure.ServiceUnavailable -> R.string.map_failure_service
    })
    val retry = stringResource(R.string.map_retry)
    val content: @Composable BoxScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                color = MoriColorPrimitives.globalText, style = MoriTypography.secondary)
            MoriCoreButton(retry, onRetry, backdrop, unavailable = {
                CoreUnavailableAction(retry, MoriColorPrimitives.warm, onRetry)
            }, modifier = Modifier.fillMaxWidth(), variant = MoriCoreButtonVariant.Secondary)
        }
    }
    MoriCoreGlassPanel(CoreSurface.Soft, backdrop, MoriShapes.radius20, unavailable = { content() },
        modifier.widthIn(max = 420.dp).fillMaxWidth(), content = content)
}

/** Extra lift for notices on this screen so they sit above the bottom navigation instead of covering it. */
@Composable
internal fun memoryMapNoticeLift(): Dp {
    val navInset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    // Notice bottom = inset + 12 + lift; navigation top = NavTop + item + max(NavBottom, inset) from the bottom.
    return mainBottomNavHeight() - navInset - 4.dp
}

private val MapBackground get() = themed(Color(0xFFFAF8F5), Color(0xFF1A1614)) // Map/Canvas frame fill

/** Toast 32:650 sits 10 dp above the year summary (Figma y 600–684 over 694). */

/**
 * B.7 Feedback/Toast 32:650: Soft glass, radius 20, padding 16, "Đã lưu ký ức" and who sees it. Owner 2026-12-05:
 * the line follows the stored memory (private, close friends, friends), with an icon for that audience, and the
 * toast arrives as a popup: it rises from below with a soft spring while settling from 92 %, the icon pops in and a
 * tick lands on it; when the audience changes (a share acknowledged) the line slides over; it leaves by sinking and
 * fading. Every animation is one-shot and scales with the system animator setting (scale 0 shows the end state).
 */
@Composable
private fun SavedToast(
    visible: Boolean,
    backdrop: CoreBackdropHandle,
    audience: com.mori.memorymap.feature.memory.Audience,
    modifier: Modifier,
) {
    androidx.compose.animation.AnimatedVisibility(visible, modifier,
        enter = androidx.compose.animation.fadeIn(tween(180)) +
            androidx.compose.animation.slideInVertically(
                androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 380f)) { it / 2 } +
            androidx.compose.animation.scaleIn(
                androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 420f), initialScale = 0.92f,
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)),
        exit = androidx.compose.animation.fadeOut(tween(180)) +
            androidx.compose.animation.slideOutVertically(tween(220, easing = androidx.compose.animation.core.FastOutLinearInEasing)) { it / 3 } +
            androidx.compose.animation.scaleOut(tween(220), targetScale = 0.96f,
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)),
    ) {
        val content: @Composable BoxScope.() -> Unit = {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                SavedToastIcon(audience)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.memory_saved_title), color = MoriColorPrimitives.globalText,
                        style = MoriTypography.title)
                    androidx.compose.animation.AnimatedContent(audience, label = "savedAudience",
                        transitionSpec = {
                            (androidx.compose.animation.fadeIn(tween(220, delayMillis = 60)) +
                                androidx.compose.animation.slideInVertically(tween(260, easing = MoriMotion.EmphasizedDecelerate)) { it / 2 })
                                .togetherWith(androidx.compose.animation.fadeOut(tween(120)) +
                                    androidx.compose.animation.slideOutVertically(tween(160)) { -it / 2 })
                        }) { shown ->
                        Text(stringResource(when (shown) {
                            com.mori.memorymap.feature.memory.Audience.Private -> R.string.memory_saved_body
                            com.mori.memorymap.feature.memory.Audience.CloseFriends -> R.string.memory_saved_close
                            com.mori.memorymap.feature.memory.Audience.Friends -> R.string.memory_saved_friends
                        }), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                    }
                }
            }
        }
        MoriCoreGlassPanel(CoreSurface.Soft, backdrop, MoriShapes.radius20, unavailable = { content() },
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            content = content)
    }
}

/** The audience icon in a 44 dp disc that pops in, with a small tick that lands on it a beat later. */
@Composable
private fun SavedToastIcon(audience: com.mori.memorymap.feature.memory.Audience) {
    val shared = audience != com.mori.memorymap.feature.memory.Audience.Private
    val pop = remember { androidx.compose.animation.core.Animatable(0.4f) }
    val tick = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 420f))
    }
    LaunchedEffect(Unit) {
        delay(200)
        tick.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f))
    }
    val disc by androidx.compose.animation.animateColorAsState(
        if (shared) MoriColorPrimitives.softWarm else MoriColorPrimitives.globalSecondaryText.copy(alpha = 0.14f),
        tween(240), label = "savedDisc")
    val ink by androidx.compose.animation.animateColorAsState(
        if (shared) MoriColorPrimitives.warm else MoriColorPrimitives.globalText, tween(240), label = "savedInk")
    Box(Modifier.size(44.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
        .clearAndSetSemantics { }) {
        Box(Modifier.fillMaxSize().background(disc, CircleShape), contentAlignment = Alignment.Center) {
            androidx.compose.animation.Crossfade(audience, animationSpec = tween(200), label = "savedIcon") { shown ->
                Image(painterResource(com.mori.memorymap.feature.memory.audienceIcon(shown)), null, Modifier.size(22.dp),
                    colorFilter = ColorFilter.tint(ink))
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).offset(x = 3.dp, y = 3.dp).size(18.dp)
            .graphicsLayer { scaleX = tick.value; scaleY = tick.value; alpha = tick.value.coerceIn(0f, 1f) }
            .background(MoriColorPrimitives.warmFill, CircleShape)
            .border(2.dp, MoriColorPrimitives.surface, CircleShape), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.line_icon_check), null, Modifier.size(11.dp),
                colorFilter = ColorFilter.tint(MoriColorPrimitives.white))
        }
    }
}

/** Map header 32:359: Floating glass, radius 24, padding 12, gap 12: avatar 40, title + caption, Action/search. */
@Composable
private fun MapHeader(backdrop: CoreBackdropHandle, onSearch: () -> Unit, modifier: Modifier) {
    val content: @Composable BoxScope.() -> Unit = {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val plus by com.mori.memorymap.feature.plus.MoriPlusStatus.of(androidx.compose.ui.platform.LocalContext.current)
                .active.collectAsState()
            // Mori+ (owner request 2026-11-13): a gold ring round the avatar and the badge under it like a medal's
            // ribbon, arriving with its moment once per run; the title and subtitle stay whole.
            Box(contentAlignment = Alignment.Center) {
                Avatar(plus)
                if (plus) com.mori.memorymap.designsystem.MoriPlusBadge(Modifier.align(Alignment.BottomCenter).offset(y = 11.dp),
                    celebrate = remember { com.mori.memorymap.designsystem.PlusBadgeMoments.first("map") })
            }
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                Text(stringResource(R.string.map_title), color = MoriColorPrimitives.globalText,
                    style = MoriTypography.title)
                Text(stringResource(R.string.map_subtitle), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.caption)
            }
            RoundAction(R.drawable.line_icon_search, R.string.map_search, backdrop,
                Modifier.tourTarget(TourTarget.Search).guideAnchor(TourTarget.Search.title, TourTarget.Search.body), onClick = onSearch)
        }
    }
    MoriCoreGlassPanel(CoreSurface.Floating, backdrop, MoriShapes.radius24, unavailable = { content() },
        modifier.fillMaxWidth(), content = content)
}

/**
 * Avatar/Initials 46:2694 slot: SoftViolet circle. No profile exists (no account data), so it shows the generic user
 * icon in DeepViolet instead of the sample initials. Decorative.
 */
@Composable
private fun Avatar(plus: Boolean = false) {
    // Mori+: a polished gold ring round the avatar.
    val ring = if (plus) Modifier.border(2.dp, com.mori.memorymap.designsystem.MoriPlusColours.goldRim, CircleShape).padding(3.dp)
        else Modifier
    Box(Modifier.size(40.dp).then(ring).background(MoriColorPrimitives.softWarm, CircleShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.line_icon_user_round), contentDescription = null, Modifier.size(22.dp),
            colorFilter = ColorFilter.tint(MoriColorPrimitives.deepWarm))
    }
}

/**
 * Owner-requested quick filters: each chip owns its action and selected semantics. The row only scrolls.
 * A pinned button opens the full draft/apply sheet while the quick filters scroll.
 */
@Composable
private fun FilterRow(year: Int, filter: MemoryFilter, backdrop: CoreBackdropHandle,
                      onAll: () -> Unit, onGroup: (MemoryGroup) -> Unit, onYear: () -> Unit, onMore: () -> Unit) {
    val all = stringResource(R.string.map_filter_all)
    Row(Modifier.fillMaxWidth().padding(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        MemoryToolbarAction(stringResource(R.string.map_filter_more), R.drawable.mori_filter_sliders,
            com.mori.memorymap.designsystem.MoriTileHue.Violet, active = !filter.isDefault, iconOnly = true, onClick = onMore)
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(ChipGap)) {
            FilterChip(all, selected = filter.isDefault, backdrop, onAll)
            for (group in MemoryGroup.entries) {
                FilterChip(stringResource(group.labelResource), selected = filter.group == group, backdrop) { onGroup(group) }
            }
            FilterChip(year.toString(), selected = filter.year == year, backdrop, onYear)
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, backdrop: CoreBackdropHandle, onClick: () -> Unit) {
    val content: @Composable BoxScope.() -> Unit = {
        Text(label, Modifier.align(Alignment.Center).padding(horizontal = 14.dp, vertical = 12.dp),
            color = if (selected) MoriColorPrimitives.deepWarm else MoriColorPrimitives.globalSecondaryText,
            style = MoriTypography.secondary, maxLines = 1)
    }
    // Owner request 2026-11-04: each chip reads as its own button. The Soft glass edge (depth 14, drop 14) blended into
    // the next chip across an 8 dp gap; a wider gap and a light hairline give every capsule its own outline. The glass
    // material itself is unchanged.
    val shape = RoundedCornerShape(percent = 50)
    MoriCoreGlassPanel(if (selected) CoreSurface.Selected else CoreSurface.Soft, backdrop, MoriShapes.radius999,
        unavailable = { content() }, Modifier.heightIn(min = 44.dp)
            .border(1.dp, if (selected) MoriColorPrimitives.warm.copy(alpha = 0.35f) else MoriColorPrimitives.hairline,
                shape)
            .selectable(selected, role = Role.Button, onClick = onClick), content = content)
}

/** Gap between quick-filter chips (owner request 2026-11-04: they must not look joined). */
private val ChipGap = 12.dp

/**
 * The map's "Khám phá" button: its Mori+ features (paused ones left out) spring out to its left as pills, one after
 * another; a tap outside folds them back.
 */
@Composable
private fun ExploreAction(backdrop: CoreBackdropHandle, onPlus: (com.mori.memorymap.feature.plus.PlusDestination) -> Unit) {
    val items = com.mori.memorymap.feature.plus.enabledShortcuts(com.mori.memorymap.feature.plus.MapShelf)
    if (items.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    val fan = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(open) {
        fan.animateTo(if (open) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 420f))
    }
    val density = LocalDensity.current
    Box {
        RoundAction(R.drawable.line_icon_compass, R.string.map_explore, backdrop,
            tint = if (open) MoriColorPrimitives.deepWarm else MoriColorPrimitives.globalText) { open = !open }
        if (open || fan.value > 0.01f) {
            androidx.compose.ui.window.Popup(alignment = Alignment.TopEnd,
                offset = with(density) { androidx.compose.ui.unit.IntOffset(-(ActionSize + 10.dp).roundToPx(), 0) },
                onDismissRequest = { open = false }) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.forEachIndexed { i, item ->
                        val k = ((fan.value - i * 0.12f) / (1f - i * 0.12f)).coerceIn(0f, 1.2f)
                        Row(Modifier.graphicsLayer {
                            alpha = k.coerceAtMost(1f); translationX = (1 - k) * 40.dp.toPx(); scaleX = 0.8f + 0.2f * k; scaleY = 0.8f + 0.2f * k
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                        }.clip(CircleShape).background(MoriColorPrimitives.surface)
                            .border(1.dp, MoriColorPrimitives.hairline, CircleShape)
                            .clickable(role = Role.Button) { open = false; onPlus(item.destination) }
                            .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            com.mori.memorymap.designsystem.MoriIconTile(com.mori.memorymap.designsystem.MoriTileIcon(item.icon, item.hue))
                            Text(stringResource(item.title), color = MoriColorPrimitives.globalText, style = MoriTypography.caption,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** Action/search, Action/bell, Action/Import, Action/pin: 44 dp Soft glass circle, padding 10, icon 24. */
@Composable
private fun RoundAction(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    backdrop: CoreBackdropHandle,
    modifier: Modifier = Modifier,
    tint: Color = MoriColorPrimitives.globalText,
    onClick: () -> Unit,
) {
    val description = stringResource(label)
    // Owner request 2026-11-11: modern line icons (Lucide, `line_icon_*`) instead of Figma's filled glyphs, in the text
    // colour (follows light and dark); "Vị trí của tôi" keeps its warm accent.
    val content: @Composable BoxScope.() -> Unit = {
        Image(painterResource(icon), contentDescription = null, Modifier.align(Alignment.Center).size(22.dp),
            colorFilter = ColorFilter.tint(tint))
    }
    MoriCoreGlassPanel(CoreSurface.Soft, backdrop, MoriShapes.radius999, unavailable = { content() },
        modifier.size(ActionSize).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }, content = content)
}



/**
 * The one round button that holds the year summary, the streak and Hành trình (owner request 2026-12-04). Four small
 * tiles; open, they turn into a close mark. A green dot while Hành trình records, a warm one while the streak is at risk.
 */
@Composable
private fun MapTrayButton(open: Boolean, backdrop: CoreBackdropHandle, modifier: Modifier, recording: Boolean,
    streakAtRisk: Boolean, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (open) 1f else 0f, tween(220, easing = MoriMotion.EmphasizedDecelerate), label = "tray")
    val description = stringResource(if (open) R.string.map_tray_close else R.string.map_tray_open)
    val ink = MoriColorPrimitives.globalText
    val content: @Composable BoxScope.() -> Unit = {
        androidx.compose.foundation.Canvas(Modifier.align(Alignment.Center).size(20.dp)) {
            val stroke = 2.dp.toPx()
            val t = turn
            if (t < .5f) {
                // Four rounded tiles, drawing together as the tray opens.
                val gap = size.width * (.14f - .12f * t * 2f)
                val tile = (size.width - gap) / 2f
                for (x in 0..1) for (y in 0..1) drawRoundRect(ink, androidx.compose.ui.geometry.Offset(x * (tile + gap), y * (tile + gap)),
                    androidx.compose.ui.geometry.Size(tile, tile), androidx.compose.ui.geometry.CornerRadius(tile * .32f),
                    alpha = 1f - t * 2f, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
            } else {
                val a = (t - .5f) * 2f
                val inset = size.width * .2f
                drawLine(ink, androidx.compose.ui.geometry.Offset(inset, inset), androidx.compose.ui.geometry.Offset(size.width - inset, size.height - inset),
                    stroke, androidx.compose.ui.graphics.StrokeCap.Round, alpha = a)
                drawLine(ink, androidx.compose.ui.geometry.Offset(size.width - inset, inset), androidx.compose.ui.geometry.Offset(inset, size.height - inset),
                    stroke, androidx.compose.ui.graphics.StrokeCap.Round, alpha = a)
            }
        }
    }
    val dot = when { streakAtRisk -> MoriColorPrimitives.warm; recording -> Color(0xFF2EC46B); else -> null }
    val dotShown by animateFloatAsState(if (dot != null && !open) 1f else 0f, tween(180), label = "trayDot")
    Box(modifier.size(ActionSize)) {
        MoriCoreGlassPanel(CoreSurface.Soft, backdrop, MoriShapes.radius999, unavailable = { content() },
            Modifier.matchParentSize().clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description; stateDescription = if (open) "open" else "closed" }, content = content)
        // A small dot sitting on the button's rim at the top right (45°), with a hairline of white: there when Hành
        // trình records (green) or the streak is at risk (accent); it fades away while the tray is open.
        if (dot != null || dotShown > 0f) Box(Modifier.align(Alignment.TopStart).offset(x = 32.5.dp, y = 2.5.dp).size(9.dp)
            .graphicsLayer { alpha = dotShown; scaleX = .6f + .4f * dotShown; scaleY = scaleX }
            .background(dot ?: Color.Transparent, CircleShape).border(1.5.dp, Color.White, CircleShape))
    }
}

/** Three rings that grow and fade from the screen's centre after the map flies to my position (about 1.6 s), then nothing. */
@Composable
private fun LocateRipple(request: Int, allowed: Boolean, modifier: Modifier) {
    if (com.mori.memorymap.designsystem.animatorScale() == 0f) return
    val first = remember { request }
    val wave = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(request) {
        if (request == first || !allowed) return@LaunchedEffect
        kotlinx.coroutines.delay(650) // the camera's flight
        wave.snapTo(0f)
        wave.animateTo(1f, androidx.compose.animation.core.tween(1_600, easing = androidx.compose.animation.core.LinearEasing))
    }
    androidx.compose.foundation.Canvas(modifier.clearAndSetSemantics { }) {
        val t = wave.value
        if (t >= 1f) return@Canvas
        val c = center
        for (k in 0 until 3) {
            val p = ((t * 1.4f) - k * .2f).coerceIn(0f, 1f)
            if (p <= 0f || p >= 1f) continue
            drawCircle(androidx.compose.ui.graphics.Color(0xFFCF4E39).copy(alpha = (1f - p) * .45f), radius = (18f + 110f * p) * density,
                center = c, style = androidx.compose.ui.graphics.drawscope.Stroke((3f - 2f * p) * density))
        }
        drawCircle(androidx.compose.ui.graphics.Color(0xFFCF4E39).copy(alpha = (1f - t) * .18f), radius = 26f * density * (1f + t), center = c)
    }
}
