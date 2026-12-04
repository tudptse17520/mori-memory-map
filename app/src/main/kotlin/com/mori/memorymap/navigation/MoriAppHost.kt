package com.mori.memorymap.navigation

import com.mori.memorymap.feature.settings.PrivacyExtrasViewModel
import com.mori.memorymap.feature.capture.LocalCameraOpening
import com.mori.memorymap.feature.map.BottomNavTouchHost
import androidx.compose.animation.EnterTransition
import androidx.activity.compose.BackHandler
import com.mori.memorymap.designsystem.LocalSharedScope
import com.mori.memorymap.designsystem.LocalRouteScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.CompositionLocalProvider
import com.mori.memorymap.feature.control.NavBadgeActivity
import com.mori.memorymap.feature.map.NavBadges
import com.mori.memorymap.feature.map.LocalNavBadges
import com.mori.memorymap.feature.map.LocalFriendMemoryPins
import com.mori.memorymap.feature.map.FriendMemoryPin
import com.mori.memorymap.feature.map.LocalMapActivity
import com.mori.memorymap.feature.map.MapActivity
import com.mori.memorymap.feature.map.MapReactionBanner
import com.mori.memorymap.feature.map.MapReactionFeed
import androidx.compose.animation.SharedTransitionLayout
import android.os.SystemClock
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.mutableIntStateOf
import com.mori.memorymap.designsystem.MoriConfirmDialog
import com.mori.memorymap.feature.map.ProvideBottomNavMotion
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import com.mori.memorymap.designsystem.RouteMotion
import com.mori.memorymap.designsystem.routeMotion
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mori.memorymap.BuildConfig
import com.mori.memorymap.R
import com.mori.memorymap.feature.settings.AndroidPermissionStatusSource
import com.mori.memorymap.feature.settings.AppearanceScreen
import com.mori.memorymap.feature.profile.AndroidAvatarImages
import com.mori.memorymap.feature.profile.AvatarRoute
import com.mori.memorymap.feature.profile.AvatarViewModel
import com.mori.memorymap.feature.profile.BirthdayRoute
import com.mori.memorymap.feature.profile.BirthdayViewModel
import com.mori.memorymap.feature.settings.HelpScreen
import com.mori.memorymap.feature.friends.ChatFeed
import com.mori.memorymap.feature.friends.FriendsResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.mori.memorymap.feature.streak.ChatStreakBadge
import com.mori.memorymap.feature.streak.ChatStreakRoute
import com.mori.memorymap.feature.streak.ChatStreakViewModel
import com.mori.memorymap.feature.streak.FlameSurface
import com.mori.memorymap.feature.streak.PhotoStreakRoute
import com.mori.memorymap.feature.streak.PhotoStreakViewModel
import com.mori.memorymap.feature.streak.ReminderViewModel
import com.mori.memorymap.feature.streak.ChatReminderViewModel
import com.mori.memorymap.feature.control.NotificationOptionsStore
import com.mori.memorymap.feature.control.SocialNoticeKind
import com.mori.memorymap.feature.control.SocialNoticeOpen
import com.mori.memorymap.feature.control.SocialNoticeTarget
import com.mori.memorymap.feature.settings.NotificationSettingsScreen
import com.mori.memorymap.feature.streak.StreakExits
import com.mori.memorymap.feature.streak.streakBadge
import com.mori.memorymap.feature.streak.streakDay
import com.mori.memorymap.feature.settings.OpenSourceLicensesScreen
import com.mori.memorymap.feature.settings.AppearanceStore
import com.mori.memorymap.feature.settings.AppearanceViewModel
import com.mori.memorymap.feature.settings.PermissionSettingsScreen
import com.mori.memorymap.feature.settings.PermissionSettingsViewModel
import com.mori.memorymap.feature.settings.PrivacyScreen
import com.mori.memorymap.feature.settings.SettingsScreen
import com.mori.memorymap.feature.settings.SettingsTarget
import com.mori.memorymap.feature.settings.SyncSettingsScreen
import com.mori.memorymap.feature.cloud.CloudServices
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.memory.MemoryStores
import com.mori.memorymap.feature.memory.PublishedMemoriesScreen
import com.mori.memorymap.feature.memory.PublishedMemoryActionsViewModel
import com.mori.memorymap.feature.friends.FriendManageScreen
import com.mori.memorymap.feature.friends.SafetyScreen
import com.mori.memorymap.feature.friends.SafetyViewModel
import com.mori.memorymap.feature.friends.SafetyPage
import com.mori.memorymap.feature.friends.ChatScreen
import com.mori.memorymap.feature.friends.ChatViewModel
import com.mori.memorymap.feature.friends.FriendManageViewModel
import com.mori.memorymap.feature.friends.FriendsScreen
import com.mori.memorymap.feature.friends.FriendsViewModel
import com.mori.memorymap.feature.friends.InviteScreen
import com.mori.memorymap.feature.friends.InviteViewModel
import com.mori.memorymap.feature.friends.RequestsScreen
import com.mori.memorymap.feature.friends.RequestsViewModel
import com.mori.memorymap.feature.friends.ShareToFriendScreen
import com.mori.memorymap.feature.friends.ShareToFriendViewModel
import com.mori.memorymap.feature.friends.SharedMemoryScreen
import com.mori.memorymap.feature.friends.SharedMemoryViewModel
import com.mori.memorymap.feature.friends.thumbnailOf
import com.mori.memorymap.feature.cloud.SyncSettingsViewModel
import com.mori.memorymap.feature.settings.SettingsViewModel
import com.mori.memorymap.designsystem.MORI_NOTICE_MILLIS
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriGlassQuality
import com.mori.memorymap.designsystem.GlassTier
import com.mori.memorymap.designsystem.MoriNotice
import com.mori.memorymap.feature.auth.AuthRepository
import com.mori.memorymap.feature.auth.ForgotPasswordScreen
import com.mori.memorymap.feature.auth.ForgotPasswordViewModel
import com.mori.memorymap.feature.auth.LoginScreen
import com.mori.memorymap.feature.auth.LoginViewModel
import com.mori.memorymap.feature.auth.RegisterScreen
import com.mori.memorymap.feature.auth.RegisterViewModel
import com.mori.memorymap.feature.auth.ResetLinkSentScreen
import com.mori.memorymap.feature.auth.ResetLinkSentViewModel
import com.mori.memorymap.feature.map.MainTab
import com.mori.memorymap.feature.map.MemoryMapDestination
import com.mori.memorymap.feature.map.MemoryMapCanvases
import com.mori.memorymap.feature.map.MemoryMapScreen
import com.mori.memorymap.feature.map.MemoryMapViewModel
import com.mori.memorymap.feature.capture.CaptureDestination
import com.mori.memorymap.feature.capture.CaptureScreen
import com.mori.memorymap.feature.capture.CaptureViewModel
import com.mori.memorymap.feature.capture.PhotoRatioStore
import com.mori.memorymap.feature.capture.HistorySeen
import com.mori.memorymap.feature.more.AddToMemoryScreen
import com.mori.memorymap.feature.more.EditProfileScreen
import com.mori.memorymap.feature.more.EditProfileViewModel
import com.mori.memorymap.feature.more.LifeStatisticsScreen
import com.mori.memorymap.feature.more.YearRecapScreen
import com.mori.memorymap.feature.more.YearRecapViewModel
import com.mori.memorymap.feature.friends.ConversationOptionsStore
import com.mori.memorymap.feature.friends.chatPeer
import com.mori.memorymap.feature.more.NotificationsScreen
import com.mori.memorymap.feature.more.SavedMemoriesScreen
import com.mori.memorymap.feature.capture.PhotoPreviewScreen
import com.mori.memorymap.feature.capture.clipMillis
import com.mori.memorymap.feature.capture.PreviewDestination
import com.mori.memorymap.feature.memory.CaptureStore
import com.mori.memorymap.feature.memory.CreateMemoryDestination
import com.mori.memorymap.feature.memory.CreateMemoryScreen
import com.mori.memorymap.feature.memory.MemoryComposerViewModel
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.PlaceNameRequester
import com.mori.memorymap.feature.map.memoryMapNoticeLift
import com.mori.memorymap.feature.permission.PermissionImageScreen
import com.mori.memorymap.feature.permission.PermissionLocationScreen
import com.mori.memorymap.feature.permission.PermissionNotificationsScreen
import com.mori.memorymap.feature.onboarding.OnboardingExit
import com.mori.memorymap.feature.onboarding.OnboardingRoute
import com.mori.memorymap.feature.onboarding.OnboardingViewModel
import com.mori.memorymap.feature.onboarding.FeatureTour
import com.mori.memorymap.feature.onboarding.FeatureTourProgress
import com.mori.memorymap.feature.onboarding.LocalTourTargets
import com.mori.memorymap.feature.onboarding.GuidedScreen
import com.mori.memorymap.feature.onboarding.LocalScreenGuideProgress
import com.mori.memorymap.feature.onboarding.ScreenGuideProgress
import com.mori.memorymap.feature.onboarding.TourTarget
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Rect
import com.mori.memorymap.feature.onboarding.onboardingBackground
import com.mori.memorymap.feature.detail.MemoryDetailDestination
import com.mori.memorymap.feature.gallery.ImportScreen
import com.mori.memorymap.feature.gallery.ImportViewModel
import com.mori.memorymap.feature.gallery.MediaStorePhotoLibrary
import com.mori.memorymap.feature.detail.MemoryDetailScreen
import com.mori.memorymap.feature.detail.MemoryDetailViewModel
import com.mori.memorymap.feature.search.SearchScreen
import com.mori.memorymap.feature.search.SearchHistory
import com.mori.memorymap.feature.search.SearchViewModel
import com.mori.memorymap.feature.profile.ProfileDestination
import com.mori.memorymap.feature.profile.ProfileScreen
import com.mori.memorymap.feature.profile.ProfileViewModel
import com.mori.memorymap.feature.share.shareMemory
import com.mori.memorymap.feature.timeline.TimelineScreen
import com.mori.memorymap.feature.timeline.TimelineViewModel
import kotlinx.coroutines.delay
import java.time.Year

/**
 * Root host of the onboarding/auth graph and Memory Map. Shows the top entry with the shared SMART_ANIMATE dissolve;
 * the outgoing screen leaves the semantics tree at once and its late actions are dropped by [AppNavigator] (origin
 * check). Back pops the stack; on a root (Onboarding, or Memory Map, which replaces the stack) Back belongs to the
 * root screen, then to the system (the app closes). [onUnavailable] observes requests for destinations that are not
 * built yet (debug harness logging). [memoryRepository] keeps memories on this device; [captures] holds pending
 * captures (cleaned at start, except those a restored screen still shows).
 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun MoriAppHost(
    navigation: AppNavViewModel,
    onboarding: OnboardingViewModel,
    authRepository: AuthRepository,
    memoryRepository: MemoryRepository,
    captures: CaptureStore,
    placeNames: PlaceNameRequester? = null,
    onUnavailable: (AppRoute) -> Unit = {},
) {
    val state by navigation.state.collectAsState()
    LaunchedEffect(captures) {
        captures.cleanup(keep = navigation.state.value.stack.mapNotNullTo(HashSet()) { entry ->
            entry.argument.takeIf { entry.route.argument == RouteArgument.CaptureFile }
        })
    }
    BackHandler(enabled = state.stack.size > 1) { navigation.back(state.top.route) }
    // Owner request 2026-11-04: signed out → only the sign-in screens, even for a restored stack.
    val context = LocalContext.current
    val providedEnvironment = LocalMoriHostEnvironment.current
    val environment = remember(context, providedEnvironment) { providedEnvironment ?: MoriHostEnvironment.of(context) }
    val options by remember(context) { NotificationOptionsStore.of(context) }.state.collectAsState()
    val session = authRepository.hasActiveSession()
    val badgeActivity by NavBadgeActivity.state.collectAsState()
    val account = badgeActivity.uid.takeIf { session }
    val selectedChat = state.top.argument.takeIf { state.top.route == AppRoute.Chat }
    LaunchedEffect(selectedChat) { NavBadgeActivity.showChat(selectedChat) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val lock = remember(context) { SignOutLock.of(context) }
    val tourUid = authRepository.sessionUid().takeUnless { lock.locked }
    val publications = entryViewModel(navigation, state.stack.first()) {
        com.mori.memorymap.feature.memory.PublishedMemoriesViewModel(context) { environment.cloud().mapAlbum }
    }
    val published by publications.state.collectAsState()
    val feed = published.takeIf { it.account == tourUid } ?: com.mori.memorymap.feature.memory.PublishedFeed()
    LaunchedEffect(tourUid, lifecycle, publications) {
        if (tourUid != null) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            publications.observe(tourUid)
        }
    }
    val friendPins = remember(feed.memories) { feed.memories.mapNotNull { it.asPin() } }
    val reactionFeed by key(tourUid) {
        androidx.compose.runtime.produceState(MapReactionFeed(), tourUid, lifecycle) {
            if (tourUid != null) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                try { environment.cloud().mapAlbum.reactions(tourUid).collect { value = it } }
                finally { value = MapReactionFeed() }
            }
        }
    }
    var foregroundAt by remember(tourUid) { mutableStateOf(Long.MAX_VALUE) }
    LaunchedEffect(tourUid, lifecycle) {
        if (tourUid != null) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            foregroundAt = System.currentTimeMillis()
            try { kotlinx.coroutines.awaitCancellation() }
            finally { foregroundAt = Long.MAX_VALUE }
        }
    }
    val unreadPins = remember(feed.memories, feed.seen) {
        feed.memories.mapNotNullTo(hashSetOf()) { post -> post.key.takeUnless { it in feed.seen } }
    }
    val pendingNotice by SocialNoticeOpen.pending.collectAsState()
    val openPin = pendingNotice.takeIf { state.top.route == AppRoute.MemoryMap && it?.kind == SocialNoticeKind.MapPhoto }
    val pinActivity = remember(tourUid, environment, publications, reactionFeed, unreadPins, openPin, feed) {
        MapActivity(tourUid, reactionFeed, unreadPins, openPin, markPinSeen = publications::opened,
            react = tourUid?.let { uid -> { pin, emoji -> environment.cloud().mapAlbum.react(uid, pin, emoji) } },
            reply = tourUid?.let { uid -> { pin, id, body ->
                val cloud = environment.cloud()
                cloud.mapAlbum.reply(uid, pin, id, body, cloud.chat)
            } }, feed = feed, viewers = tourUid?.let { uid -> { id -> environment.cloud().mapAlbum.peopleWhoViewed(uid, id) } })
    }
    val memories by memoryRepository.memories.collectAsState()
    val history = remember(context) { HistorySeen.of(context) }
    val seenHistory by history.seen.collectAsState()
    LaunchedEffect(session, memories) { if (session) history.baseline(memories) }
    val timelineUnread = remember(memories, seenHistory) {
        com.mori.memorymap.feature.capture.unseenMemoryCount(memories, seenHistory)
    }
    val cameraUnread = remember(memories, seenHistory) {
        seenHistory?.let { seen -> memories.orEmpty().any { it.videoFile == null && it.id !in seen } } == true
    }
    val update by com.mori.memorymap.feature.control.DirectUpdates.prompt.collectAsState()
    val badges = if (session) NavBadges(
        newPins = friendPins.any { it.shareId in unreadPins } && state.top.route != AppRoute.MemoryMap,
        memories = timelineUnread,
        newCameraPhotos = cameraUnread || feed.memories.any { it.photo != null && it.key in unreadPins },
        friends = badgeActivity.messages + badgeActivity.requests,
        update = update != null,
    ) else NavBadges()
    val screenGuides = remember(context, tourUid) { ScreenGuideProgress(context, tourUid) }
    val plusGuideStatus = remember(context) { com.mori.memorymap.feature.plus.MoriPlusStatus.of(context) }
    val guidePlus by plusGuideStatus.active.collectAsState()
    val guideWelcomed by plusGuideStatus.welcomed.collectAsState()
    val tourIndex by navigation.featureTourStep.collectAsState()
    val tourStep = if (session && !lock.locked && state.top.route == AppRoute.MemoryMap) {
        tourIndex?.let { TourTarget.entries.getOrNull(it) }
    } else null
    val routeGuidesEnabled = tourStep == null && (!guidePlus || guideWelcomed) &&
        !(state.top.route == AppRoute.MemoryMap && tourUid?.let { FeatureTourProgress(context).isPending(it) } == true)
    val tourTargets = remember(tourStep != null) { mutableStateMapOf<TourTarget, Rect>() }
    val reportTourTarget: (TourTarget, Rect) -> Unit = remember(tourTargets) {
        { target, bounds -> tourTargets[target] = bounds }
    }
    val finishTour = {
        tourUid?.let { FeatureTourProgress(context).finish(it) }
        screenGuides.finish(guideSurface(AppRoute.MemoryMap, guidePlus))
        navigation.featureTourStep(null)
    }
    LaunchedEffect(tourUid, state.top.route) {
        if (tourUid != null && state.top.route == AppRoute.MemoryMap &&
            navigation.featureTourStep.value == null && FeatureTourProgress(context).isPending(tourUid)) {
            navigation.featureTourStep(0)
        }
    }
    LaunchedEffect(state.top.route) {
        if (lock.locked && state.top.route !in SIGNED_OUT_ROUTES) {
            navigation.navigate(state.top.route, AppRoute.Login, clearStack = true)
        }
    }
    val invite by navigation.pendingInvite.collectAsState()
    LaunchedEffect(invite, state.top.route) {
        val route = state.top.route
        if (invite != null && route !in SIGNED_OUT_ROUTES && route !in AUTH_PERMISSION_ROUTES) {
            if (lock.locked || !authRepository.hasActiveSession()) navigation.navigate(route, AppRoute.Login)
            else if (route != AppRoute.FriendInvite) navigation.navigate(route, AppRoute.FriendInvite)
        }
    }
    // A screen asked for by a notification (Tự động tìm ký ức → Nhập ảnh), opened once, never while signed out.
    val openNotice: (SocialNoticeTarget) -> Unit = { target ->
        val current = navigation.state.value.top
        if (!lock.locked && tourUid == target.uid && current.route !in SIGNED_OUT_ROUTES &&
            current.route !in AUTH_PERMISSION_ROUTES) {
            when (target.kind) {
                SocialNoticeKind.Chat -> navigation.navigate(current.route, AppRoute.Chat, argument = target.key)
                SocialNoticeKind.SharedMemory -> navigation.navigate(current.route, AppRoute.SharedMemoryView, argument = target.key)
                SocialNoticeKind.Reaction -> navigation.navigate(current.route, AppRoute.MemoryDetail, argument = target.key)
                SocialNoticeKind.MapPhoto -> {
                    val post = feed.memories.firstOrNull { it.key == target.key }
                    if (post?.location != null) navigation.navigate(current.route, AppRoute.MemoryMap)
                    else if (post != null) {
                        SocialNoticeOpen.clear(target)
                        navigation.navigate(current.route, AppRoute.FriendMemories, argument = target.key)
                    }
                }
                SocialNoticeKind.FriendRequest -> navigation.navigate(current.route, AppRoute.FriendRequests)
                SocialNoticeKind.FriendAccepted -> navigation.navigate(current.route, AppRoute.Friends)
            }
        }
    }
    LaunchedEffect(pendingNotice, tourUid, state.top.route, feed.memories) {
        val target = pendingNotice ?: return@LaunchedEffect
        if (tourUid != target.uid) {
            if (tourUid != null || lock.locked) SocialNoticeOpen.clear(target)
            return@LaunchedEffect
        }
        if (state.top.route in SIGNED_OUT_ROUTES || state.top.route in AUTH_PERMISSION_ROUTES) return@LaunchedEffect
        if (target.kind != SocialNoticeKind.MapPhoto) SocialNoticeOpen.clear(target)
        openNotice(target)
    }
    LaunchedEffect(pendingNotice) {
        pendingNotice?.let { target -> delay(15_000); SocialNoticeOpen.clear(target) }
    }
    val opening = com.mori.memorymap.feature.gallery.AppOpenRequests.pending
    LaunchedEffect(opening, state.top.route) {
        if (opening == com.mori.memorymap.feature.gallery.AppOpenRequests.IMPORT && !lock.locked && state.top.route !in SIGNED_OUT_ROUTES) {
            com.mori.memorymap.feature.gallery.AppOpenRequests.pending = null
            if (state.top.route != AppRoute.Import) navigation.navigate(state.top.route, AppRoute.Import)
        }
    }
    // Back on the last screen: the Memory Map hints once, then asks; Login asks at once (RootBack.kt).
    val activity = LocalActivity.current
    var hintAt by remember { mutableStateOf<Long?>(null) }
    var hintSerial by remember { mutableIntStateOf(0) }
    var askExit by remember { mutableStateOf(false) }
    BackHandler(enabled = state.stack.size == 1 && state.top.route in setOf(AppRoute.MemoryMap, AppRoute.Login)) {
        val now = SystemClock.uptimeMillis()
        when (rootBackAction(state.top.route, state.stack.size, hintAt, now)) {
            RootBackAction.Hint -> { hintAt = now; hintSerial++ }
            RootBackAction.AskExit -> { hintAt = null; askExit = true }
            RootBackAction.None -> Unit
        }
    }
    CompositionLocalProvider(LocalScreenGuideProgress provides screenGuides, LocalMapActivity provides pinActivity) {
    ProvideBottomNavMotion {
    ProvideFlameLegend {
    BottomNavTouchHost(state.top.id, state.top.route in TAB_ROUTES || state.top.route == AppRoute.Calendar, tourStep != null) {
    Box(Modifier.fillMaxSize().onboardingBackground()) {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        // Owner request 2026-11-04: shared elements (a memory photo moves from its card into Detail and back).
        SharedTransitionLayout {
        val sharedScope = this
        // The route shown before the current one (the camera skips its opening when coming back from its own preview).
        val routes = remember { arrayOf<AppRoute?>(null, null) }
        if (routes[1] != state.top.route) { routes[0] = routes[1]; routes[1] = state.top.route }
        // The main tabs of one Memory Map are one page here: switching between them is not a route transition but
        // KeptTabs' own, which keeps them alive (owner decision 2026-11-12); a deeper screen or the camera still comes
        // and goes as its own page.
        val pageKey = routePageKey(state.top)
        val routePage = remember(pageKey) { RoutePage(state.top) }
        AnimatedContent(routePage, transitionSpec = {
            // UI17 I: a deeper screen slides in from the trailing side over a slightly receding one; Back reverses;
            // tabs cross-fade (siblings). Durations follow the system animation scale (0: instant).
            val sign = if (rtl) -1 else 1
            val page = tween<IntOffset>(MoriMotion.PAGE_MILLIS, easing = MoriMotion.EmphasizedDecelerate)
            val fade = tween<Float>(MoriMotion.PAGE_MILLIS, easing = MoriMotion.EmphasizedDecelerate)
            // Camera ↔ its photo preview cross-fade: the photo card appears where the viewfinder was (owner request).
            val cameraPair = setOf(initialState.entry.route, targetState.entry.route) == setOf(AppRoute.Capture, AppRoute.CapturePreview)
            // CameraOpening draws over the opaque Camera screen so glass or map pixels from the old tab cannot show through.
            val openingCamera = targetState.entry.route == AppRoute.Capture && !cameraPair
            if (openingCamera) {
                (EnterTransition.None togetherWith fadeOut(tween(65))).apply {
                    targetContentZIndex = 1f
                }
            } else if (cameraPair) fadeIn(fade) togetherWith fadeOut(fade)
            else when (routeMotion(initialState.entry.id, targetState.entry.id, initialState.entry.route in TAB_ROUTES, targetState.entry.route in TAB_ROUTES)) {
                RouteMotion.Push -> (slideInHorizontally(page) { sign * it / 3 } + fadeIn(fade)) togetherWith
                    (slideOutHorizontally(page) { -sign * it / 8 } + fadeOut(fade))
                RouteMotion.Pop -> (slideInHorizontally(page) { -sign * it / 8 } + fadeIn(fade)) togetherWith
                    (slideOutHorizontally(page) { sign * it / 3 } + fadeOut(fade))
                RouteMotion.Fade -> fadeIn(MoriMotion.smartAnimate()) togetherWith fadeOut(MoriMotion.smartAnimate())
            }
        }, modifier = Modifier.fillMaxSize().clipToBounds(), contentKey = { it.key }, label = "appRoute") { shownPage ->
            val entry = shownPage.entry
            val outgoing = transition.targetState != EnterExitState.Visible
            val input = if (outgoing) Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            } else Modifier
            Box(input.then(if (outgoing || tourStep != null) Modifier.clearAndSetSemantics {} else Modifier)) {
                // The camera plays its opening only when it is entered from another screen (not back from its preview).
                // Read from [routes], not captured: a captured value changing on every tab switch would rebuild this
                // content lambda and recompose every page shown.
                val cameraOpening = entry.route == AppRoute.Capture && transition.currentState != EnterExitState.Visible &&
                    routes[0] != AppRoute.CapturePreview
                CompositionLocalProvider(LocalSharedScope provides sharedScope, LocalRouteScope provides this@AnimatedContent,
                    LocalCameraOpening provides cameraOpening, LocalNavBadges provides badges,
                    LocalFriendMemoryPins provides friendPins) {
                    if (entry.tabGroup != null) {
                        // The tab of this group last on top: the shown one, or the one a deeper page slides over.
                        val tab = remember { arrayOf(entry) }
                        state.top.takeIf { it.tabGroup == entry.tabGroup }?.let { tab[0] = it }
                        // Built in advance while the user leaves the screen alone: the tabs this account can open.
                        val prewarm = remember(authRepository.hasActiveSession()) {
                            val routes = listOf(MainTab.Timeline, MainTab.Friends, MainTab.Profile)
                                .map { mainTabRoute(it, authRepository) }.filter { it in MAIN_TABS }
                            if (MoriGlassQuality.tier == GlassTier.Fallback) routes.take(1) else routes
                        }
                        KeptTabs(tab[0], prewarm) { kept ->
                            CompositionLocalProvider(LocalTourTargets provides
                                reportTourTarget.takeIf { kept.route == AppRoute.MemoryMap && tourStep != null }) {
                                GuidedScreen(guideSurface(kept.route, guidePlus),
                                    routeGuidesEnabled && !outgoing && kept.route == state.top.route,
                                    replayOnly = kept.route == AppRoute.MemoryMap) {
                                    RouteContent(kept, navigation, onboarding, authRepository, memoryRepository, captures, placeNames)
                                }
                            }
                        }
                    } else {
                        val camera = entry.route == AppRoute.Capture
                        val routeSurface = guideSurface(entry.route, guidePlus)
                        val homeOnly = remember(entry.id, screenGuides) { camera && screenGuides.seen(routeSurface) }
                        val homeSurface = "$routeSurface/home"
                        GuidedScreen(if (homeOnly) homeSurface else routeSurface,
                            routeGuidesEnabled && !outgoing && entry.id == state.top.id &&
                                entry.route !in SIGNED_OUT_ROUTES && entry.route !in AUTH_PERMISSION_ROUTES &&
                                (guidePlus || entry.route !in plusGuideRoutes),
                            onlyLesson = "camera_home".takeIf { homeOnly },
                            onFinished = { if (camera && !homeOnly) screenGuides.finish(homeSurface) }) {
                            androidx.compose.runtime.CompositionLocalProvider(com.mori.memorymap.feature.memory.LocalPlaceNameControl
                                provides (placeNames as? com.mori.memorymap.feature.memory.PlaceNameControl)) {
                                RouteContent(entry, navigation, onboarding, authRepository, memoryRepository, captures, placeNames)
                            }
                        }
                    }
                }
                // UI17 D: the one-time question before any place-name lookup, over whatever screen asked.
                (placeNames as? com.mori.memorymap.feature.memory.PlaceNameControl)?.let {
                    com.mori.memorymap.feature.memory.PlaceNameConsentHost(it)
                }
            }
        }
        }
        // Owner request 2026-11-12: on the user's birthday, a celebration with their name when the app opens (once a year).
        val birthdayContext = androidx.compose.ui.platform.LocalContext.current
        val extras = remember(birthdayContext) { com.mori.memorymap.feature.profile.ProfileExtrasStore.of(birthdayContext) }
        com.mori.memorymap.feature.profile.BirthdayCelebrationHost(extras,
            active = tourStep == null && state.top.route in TAB_ROUTES && state.top.route != AppRoute.Capture && authRepository.hasActiveSession(),
            account = { authRepository.account() },
            onCamera = { navigation.navigate(state.top.route, AppRoute.Capture) })
        state.unavailable?.let { notice ->
            LaunchedEffect(notice) {
                onUnavailable(notice.route)
                delay(MORI_NOTICE_MILLIS)
                navigation.noticeShown(notice.serial)
            }
            // Above the Memory Map bottom navigation when it is showing, so the notice never covers its tabs.
            val lift = if (state.top.route in setOf(AppRoute.MemoryMap, AppRoute.Timeline, AppRoute.Profile)) {
                memoryMapNoticeLift()
            } else 0.dp
            MoriNotice(stringResource(unavailableText(notice.route)), Modifier.align(Alignment.BottomCenter), lift)
        }
        if (hintSerial != 0 && hintAt != null) {
            LaunchedEffect(hintSerial) { delay(EXIT_HINT_MILLIS); hintAt = null }
            MoriNotice(stringResource(R.string.exit_hint), Modifier.align(Alignment.BottomCenter), memoryMapNoticeLift())
        }
        com.mori.memorymap.feature.control.PushBanner(Modifier.matchParentSize()) { target ->
            if (target.kind == SocialNoticeKind.MapPhoto) SocialNoticeOpen.enqueue(target)
            else openNotice(target)
        }
        MapReactionBanner(pinActivity, memories.orEmpty(), foregroundAt,
            enabled = tourUid != null && !lock.locked && tourStep == null && options.banners && options.reactions) { id ->
            val current = navigation.state.value.top
            if (!lock.locked && authRepository.sessionUid() == tourUid && current.route !in SIGNED_OUT_ROUTES &&
                current.route !in AUTH_PERMISSION_ROUTES && (current.route != AppRoute.MemoryDetail || current.argument != id)) {
                navigation.navigate(current.route, AppRoute.MemoryDetail, argument = id)
            }
        }
        if (tourStep != null) FeatureTour(tourStep, tourTargets[tourStep], onNext = {
            if (tourStep == TourTarget.entries.last()) finishTour() else navigation.featureTourStep(tourStep.ordinal + 1)
        }, onSkip = finishTour)
        if (askExit) {
            MoriConfirmDialog(stringResource(R.string.exit_title), stringResource(R.string.exit_body),
                stringResource(R.string.exit_confirm), stringResource(R.string.exit_stay),
                onConfirm = { askExit = false; activity?.finish() }, onDismiss = { askExit = false })
        }
    }
    }
    }
    }
    }
}

private val plusGuideRoutes = setOf(AppRoute.CameraStudio, AppRoute.FlameLegends, AppRoute.Capsules,
    AppRoute.Constellation, AppRoute.Jar, AppRoute.World3D, AppRoute.Trips, AppRoute.Crossings, AppRoute.Duo, AppRoute.Passport)

internal fun guideSurface(route: AppRoute, plus: Boolean): String =
    if (route == AppRoute.MoriPlus && plus) "route/MoriPlus/plus" else "route/${route.name}"

/**
 * What account deletion removes before the account goes, the same from Profile and from Privacy (UI21 B14: Profile left
 * the chat-streak days on the device). The cloud goes first; the local days only once it is gone, so a failed attempt
 * leaves everything as it was and can be retried.
 */
private suspend fun cleanBeforeAccountDeletion(environment: MoriHostEnvironment): Boolean =
    environment.cloud().cleanBeforeAccountDeletion().also { cleaned -> if (cleaned) environment.streak().forgetChats() }

private fun chatStreakViewModel(environment: MoriHostEnvironment, pair: String,
    feed: Flow<ChatFeed> = ChatStreakViewModel.feed(environment.cloud().chat, pair)) = ChatStreakViewModel(
    environment.streak().chatLog(pair), feed,
    friend = { ChatStreakViewModel.friendName(environment.cloud().friends, pair) },
    recovered = environment.cloud().chatStyle.style(pair).map { it.recovered },
    restore = { day -> environment.cloud().chatStyle.addRecovered(pair, day.toString()) is com.mori.memorymap.feature.friends.FriendsResult.Ok })

@Composable
private fun RouteContent(
    entry: BackStackEntry,
    navigation: AppNavViewModel,
    onboarding: OnboardingViewModel,
    repository: AuthRepository,
    memories: MemoryRepository,
    captures: CaptureStore,
    placeNames: PlaceNameRequester?,
) {
    val route = entry.route
    val context = LocalContext.current
    // Plain Mori (owner 2026-11-17): Mori+ screens are introduced, not opened, until Mori+ is on.
    val plusOn = com.mori.memorymap.feature.plus.rememberPlusOn()
    val provided = LocalMoriHostEnvironment.current
    val environment = remember(context, provided) { provided ?: MoriHostEnvironment.of(context) }
    @Composable fun memoryRecipients() = entryViewModel(navigation, entry) {
        com.mori.memorymap.feature.memory.MemoryRecipients(environment.cloud().friends, memories, environment.cloud().mapAlbum)
    }
    // Read before the capture is consumed: only "Thêm vào ký ức" needs it, and it is one stat of a private file.
    val capturedAt = remember(entry.id) {
        if (route == AppRoute.AddToMemory) entry.argument?.let(captures::existing)?.lastModified() else null
    }
    val afterSignIn: (Boolean) -> Unit = { newAccount ->
        if (repository.hasActiveSession() && navigation.state.value.top.id == entry.id) {
            SignOutLock.of(context).unlock()
            val uid = repository.sessionUid()
            val created = newAccount && uid != null
            uid?.let { ScreenGuideProgress(context, it).authenticated(created) }
            if (created) {
                FeatureTourProgress(context).inviteNewAccount(checkNotNull(uid))
                onboarding.startNewAccount()
            } else {
                navigation.featureTourStep(null)
                uid?.let {
                    com.mori.memorymap.feature.plus.MoriPlusStatus.of(context).skipRestoredWelcome(it)
                    val tour = FeatureTourProgress(context)
                    if (tour.isPending(it)) tour.finish(it)
                }
            }
            applyAccountAppearance(context, uid)
            navigation.navigate(route, AppNavigator.afterAuthentication(created), clearStack = true)
        }
    }
    when (route) {
        AppRoute.Onboarding -> OnboardingRoute(onboarding) { exit ->
            when (exit) {
                OnboardingExit.Skip, OnboardingExit.Returning -> {
                    val signedIn = repository.hasActiveSession() && !SignOutLock.of(context).locked
                    navigation.navigate(route, if (signedIn) AppRoute.MemoryMap else AppRoute.Login, clearStack = true)
                }
                OnboardingExit.Login -> navigation.navigate(route, AppRoute.Login, clearStack = true)
                OnboardingExit.Register -> {
                    navigation.navigate(route, AppRoute.Login, clearStack = true)
                    navigation.navigate(AppRoute.Login, AppRoute.Register)
                }
                OnboardingExit.AccountSetup -> Unit
            }
        }
        AppRoute.NewAccountIntroduction -> {
            val uid = repository.sessionUid()
            val eligible = uid != null && !SignOutLock.of(context).locked && FeatureTourProgress(context).isPending(uid)
            if (eligible) OnboardingRoute(onboarding) { exit ->
                if (exit == OnboardingExit.AccountSetup) navigation.navigate(route, AppRoute.Permission, clearStack = true)
            } else LaunchedEffect(uid) {
                val target = if (uid != null && !SignOutLock.of(context).locked) AppRoute.MemoryMap else AppRoute.Login
                navigation.navigate(route, target, clearStack = true)
            }
        }
        AppRoute.Register -> RegisterScreen(
            entryViewModel(navigation, entry) { RegisterViewModel(repository, navigation.drafts(route)) },
            // Successful registration continues to Permission / image 32:194 and replaces the auth stack.
            onRegistered = { afterSignIn(true) },
        )
        AppRoute.Login -> LoginScreen(
            entryViewModel(navigation, entry) { LoginViewModel(repository, navigation.drafts(route)) },
            onForgotPassword = { navigation.navigate(route, AppRoute.ForgotPassword) },
            onRegister = { navigation.navigate(route, AppRoute.Register) },
            onPhone = { navigation.navigate(route, AppRoute.PhoneLogin) },
            onSignedIn = afterSignIn,
        )
        AppRoute.PhoneLogin -> com.mori.memorymap.feature.auth.PhoneLoginScreen(
            entryViewModel(navigation, entry) { com.mori.memorymap.feature.auth.PhoneSignInViewModel() },
            onBack = { navigation.back(route) }, onSignedIn = afterSignIn)
        AppRoute.ForgotPassword -> ForgotPasswordScreen(
            entryViewModel(navigation, entry) { ForgotPasswordViewModel(repository, navigation.drafts(route)) },
            onBack = { navigation.back(route) },
            // Only after a confirmed request; the entry carries the confirmed address.
            onRequested = { email -> navigation.navigate(route, AppRoute.ResetLinkSent, argument = email) },
        )
        AppRoute.ResetLinkSent -> ResetLinkSentScreen(
            entryViewModel(navigation, entry) { ResetLinkSentViewModel(repository, checkNotNull(entry.argument)) },
            // Action/back and "Trở về đăng nhập" → Login 42:1241 (AppRoute.backTo).
            onBackToLogin = { navigation.back(route) },
        )
        AppRoute.Permission -> PermissionImageScreen(
            onContinue = { navigation.navigate(route, AppRoute.PermissionLocation, clearStack = true) },
            onLater = { navigation.navigate(route, AppRoute.PermissionLocation, clearStack = true) },
        )
        AppRoute.PermissionLocation -> PermissionLocationScreen(
            onContinue = { navigation.navigate(route, AppRoute.PermissionNotifications, clearStack = true) },
            onLater = { navigation.navigate(route, AppRoute.PermissionNotifications, clearStack = true) },
        )
        AppRoute.PermissionNotifications -> PermissionNotificationsScreen(
            onContinue = { navigation.navigate(route, AppRoute.PermissionCamera, clearStack = true) },
            onLater = { navigation.navigate(route, AppRoute.PermissionCamera, clearStack = true) },
        )
        AppRoute.PermissionCamera, AppRoute.PermissionMicrophone -> {
            val next = if (route == AppRoute.PermissionCamera) AppRoute.PermissionMicrophone else AppRoute.MemoryMap
            com.mori.memorymap.feature.permission.CapturePermissionSetup(
                camera = route == AppRoute.PermissionCamera,
                onNext = {
                    navigation.navigate(route, next, clearStack = true)
                })
        }
        AppRoute.MemoryMap -> MemoryMapScreen(
            entryViewModel(navigation, entry) {
                MemoryMapViewModel(memories, Year.now().value, drafts = navigation.drafts(route),
                    shared = environment.local().filter,
                    onThisDaySeen = com.mori.memorymap.feature.map.PreferencesOnThisDaySeen(context))
            },
            streak = streakBadge(environment.streak().photo.flow.collectAsState().value, streakDay(System.currentTimeMillis())),
            onStreakLit = { environment.streak().photo.markLit(FlameSurface.Badge, streakDay(System.currentTimeMillis())) },
            onStreakCelebrated = { environment.streak().photo.markLit(FlameSurface.Celebration, streakDay(System.currentTimeMillis())) },
            onNavigate = { destination ->
                // The session is read at the tap from the real source (production: none, so Login).
                val target = when (destination) {
                    MemoryMapDestination.Profile -> AppNavigator.profileEntry(repository.hasActiveSession())
                    // UI16 E: Friends live on the cloud; a guest gets Login.
                    MemoryMapDestination.Friends ->
                        if (repository.hasActiveSession()) AppRoute.Friends else AppRoute.Login
                    else -> destination.route
                }
                navigation.navigate(route, target)
            },
            // A real map's marker (not drawn by the illustration) opens that memory.
            onOpenMemory = { id -> navigation.navigate(route, AppRoute.MemoryDetail, argument = id) },
            onRequestPlace = { placeNames?.request(it) },
            friendMemories = LocalFriendMemoryPins.current,
            onPlus = { destination -> openPlus(context, navigation, route, destination) },
            // UI09: MapLibre on the Vietmap style when this build has a map key, else the labelled illustration.
            canvas = remember(memories) {
                MemoryMapCanvases.forThisBuild { id -> memories.memories.value?.firstOrNull { it.id == id }?.let(memories::photo) }
            },
            // Live location with friends (Mori+): only with an account.
            live = if (!repository.hasActiveSession()) null else entryViewModel(navigation, entry) {
                com.mori.memorymap.feature.live.LiveLocationViewModel(environment.cloud().live, environment.cloud().friends,
                    onSharingChanged = { com.mori.memorymap.feature.live.LiveLocationService.setSharing(context, it) })
            },
            // The road really taken (owner request 2026-12-03): recorded on this device, with or without an account.
            journey = entryViewModel(navigation, entry) { com.mori.memorymap.feature.journey.JourneyViewModel(context) },
        )
        AppRoute.Import -> {
            val library = remember(context, environment) { environment.photoLibrary ?: MediaStorePhotoLibrary(context.contentResolver) }
            ImportScreen(
                entryViewModel(navigation, entry) { ImportViewModel(library, memories, navigation.drafts(route),
                    placeNames = placeNames as? com.mori.memorymap.feature.memory.PlaceNamer) },
                recipients = memoryRecipients(),
                thumbnail = library::thumbnail,
                onLeave = { navigation.back(route) },
                // C.6 Saving → B.7: the Memory Map, which shows "Đã lưu ký ức".
                onSaved = { navigation.navigate(route, AppRoute.MemoryMap) },
            )
        }
        AppRoute.Settings -> SettingsScreen(
            entryViewModel(navigation, entry) {
                SettingsViewModel(repository, environment.local().memories.storageDirectory, BuildConfig.VERSION_NAME, cacheDir = context.cacheDir,
                    syncStatus = environment.cloud().sync.status,
                    placeNames = placeNames as? com.mori.memorymap.feature.memory.PlaceNameControl,
                    appearance = environment.appearance().appearance)
            },
            // Figma Action/back → B.1 Memory Map (already on the stack below Profile).
            onBack = { navigation.navigate(route, AppRoute.MemoryMap) },
            onOpen = { target -> settingsRoute(target)?.let { navigation.navigate(route, it) } },
            // UI06 behaviour kept (Figma goes to Login; owner to decide): the guest Memory Map replaces the stack.
            onSignedOut = { signedOutToLogin(navigation, route, SignOutLock.of(context), AccountTraces.of(context)) },
        )
        // UI15 C: the three Settings targets. Back (Figma → 42:1781) returns to the screen below: Settings, or Profile
        // for Privacy opened from its own row.
        AppRoute.About -> com.mori.memorymap.feature.settings.AboutMoriScreen(
            onBack = { navigation.back(route) },
            onHelp = { navigation.navigate(route, AppRoute.Help) },
            onLicenses = { navigation.navigate(route, AppRoute.Licenses) })
        AppRoute.PermissionSettings -> PermissionSettingsScreen(
            entryViewModel(navigation, entry) { PermissionSettingsViewModel(AndroidPermissionStatusSource(context)) },
            onBack = { navigation.back(route) },
        )
        AppRoute.PrivacySettings -> PrivacyScreen(
            entryViewModel(navigation, entry) {
                ProfileViewModel(repository, cloudCleanup = { cleanBeforeAccountDeletion(environment) })
            },
            onBack = { navigation.back(route) },
            // Account deleted: as a sign-out, the guest Memory Map replaces the stack.
            onSignedOut = { signedOutToLogin(navigation, route, SignOutLock.of(context), AccountTraces.of(context)) },
            onCloseFriends = { navigation.navigate(route, AppRoute.CloseFriends) },
            onBlocked = { navigation.navigate(route, AppRoute.BlockedUsers) },
            onExport = { navigation.navigate(route, AppRoute.DataExport) },
            extras = entryViewModel(navigation, entry) {
                PrivacyExtrasViewModel(environment.cloud().friends, environment.cloud().live)
            },
            onLive = { openPlus(context, navigation, route, com.mori.memorymap.feature.plus.PlusDestination.Live) },
            onOpenShare = { id -> navigation.navigate(route, AppRoute.SharedMemoryView, argument = id) },
            onPermissions = { navigation.navigate(route, AppRoute.PermissionSettings) },
        )
        AppRoute.DataExport -> com.mori.memorymap.feature.more.MemoryExportScreen(
            entryViewModel(navigation, entry) { com.mori.memorymap.feature.more.MemoryExportViewModel(
                com.mori.memorymap.feature.more.MemoryExportRepository(memories, java.io.File(context.cacheDir, "exports"))) },
            onBack = { navigation.back(route) },
        )
        AppRoute.NotificationPreferences -> {
            val streak = remember(environment) { environment.streak() }
            NotificationSettingsScreen(entryViewModel(navigation, entry) {
                ReminderViewModel(streak.reminders, streak.scheduler, streak.deviceAllows)
            }, entryViewModel(navigation, entry) { ChatReminderViewModel(context.applicationContext) }, onBack = { navigation.back(route) })
        }
        AppRoute.PhotoStreak -> {
            val streak = remember(environment) { environment.streak() }
            PhotoStreakRoute(null, entryViewModel(navigation, entry) { PhotoStreakViewModel(streak.photo, memories) },
                StreakExits(back = { navigation.back(route) }, capture = { navigation.navigate(route, AppRoute.Capture) },
                    memory = { memory -> navigation.navigate(route, AppRoute.MemoryDetail, argument = memory.id) },
                    map = { navigation.navigate(route, AppRoute.MemoryMap) },
                    permissions = { navigation.navigate(route, AppRoute.PermissionSettings) }))
        }
        AppRoute.Help -> HelpScreen(onBack = { navigation.back(route) },
            support = entryViewModel(navigation, entry) {
                com.mori.memorymap.feature.settings.SupportViewModel(com.mori.memorymap.feature.settings.FirestoreSupportRepository(
                    onCloudUse = com.mori.memorymap.feature.cloud.CloudServices.of(context).local::markUsed))
            }, onTour = if (repository.hasActiveSession()) ({
                navigation.featureTourStep(0)
                navigation.navigate(route, AppRoute.MemoryMap)
            }) else null, onScreenGuides = LocalScreenGuideProgress.current?.let { progress ->
                { progress.replayAll(guideSurface(AppRoute.MemoryMap, plusOn)); navigation.navigate(route, AppRoute.MemoryMap) }
            })
        AppRoute.Licenses -> OpenSourceLicensesScreen(onBack = { navigation.back(route) })
        AppRoute.CameraStudio -> {
            val destination = com.mori.memorymap.feature.plus.PlusDestination.CameraStudio
            val controls by com.mori.memorymap.feature.control.AppControlStore.state.collectAsState()
            if (plusOn && controls.enabled(destination)) {
                com.mori.memorymap.feature.capture.CameraStudioScreen(entryViewModel(navigation, entry) {
                    com.mori.memorymap.feature.capture.CameraStudioViewModel(com.mori.memorymap.feature.capture.CameraStudioStore.of(context))
                }, onBack = { navigation.back(route) })
            } else com.mori.memorymap.feature.passport.MoriPlusScreen(onBack = { navigation.back(route) },
                onOpen = { openPlus(context, navigation, route, it) })
        }
        AppRoute.Appearance -> AppearanceScreen(
            entryViewModel(navigation, entry) { AppearanceViewModel(environment.appearance()) },
            onBack = { navigation.back(route) },
            onPlus = { navigation.navigate(route, AppRoute.MoriPlus) },
        )
        AppRoute.SyncSettings -> SyncSettingsScreen(
            entryViewModel(navigation, entry) { SyncSettingsViewModel(environment.cloud().sync) },
            onBack = { navigation.back(route) },
        )
        AppRoute.Search -> SearchScreen(
            entryViewModel(navigation, entry) {
                SearchViewModel(memories, history = SearchHistory(java.io.File(context.filesDir, SearchHistory.FILE_NAME)),
                    shared = environment.local().filter)
            },
            onBack = { navigation.back(route) },
            onOpen = { memory -> navigation.navigate(route, AppRoute.MemoryDetail, argument = memory.id) },
        )
        AppRoute.MemoryDetail -> MemoryDetailScreen(
            entryViewModel(navigation, entry) {
                MemoryDetailViewModel(checkNotNull(entry.argument), memories, placeNames = placeNames,
                    afterDelete = { id -> environment.cloud().afterMemoryDeleted(id) })
            },
            recipients = memoryRecipients(),
            onBack = { navigation.back(route) },
            onNavigate = { destination ->
                when (destination) {
                    MemoryDetailDestination.Gallery -> navigation.navigate(route, AppRoute.MemoryGallery, argument = entry.argument)
                    MemoryDetailDestination.MoriPlus -> navigation.navigate(route, AppRoute.MoriPlus)
                }
            },
            // UI12 G: the system share sheet (one photo + title), not the unbuilt in-app ShareMemory route.
            onShare = { memory, photo, withPlace -> shareMemory(context, memory, photo, withPlace) },
        )
        AppRoute.MemoryGallery -> com.mori.memorymap.feature.gallery.MemoryGalleryScreen(
            entryViewModel(navigation, entry) { com.mori.memorymap.feature.gallery.MemoryPhotosViewModel(
                checkNotNull(entry.argument), memories, navigation.drafts(route)) },
            onBack = { navigation.back(route) },
            onOpen = { file ->
                if (navigation.state.value.top.route == route) {
                    navigation.drafts(AppRoute.PhotoViewer).set("photo", file)
                    navigation.navigate(route, AppRoute.PhotoViewer, argument = entry.argument)
                }
            },
        )
        AppRoute.PhotoViewer -> com.mori.memorymap.feature.gallery.MemoryPhotoViewerScreen(
            entryViewModel(navigation, entry) { com.mori.memorymap.feature.gallery.MemoryPhotosViewModel(
                checkNotNull(entry.argument), memories, navigation.drafts(route), placeNames = placeNames) },
            onBack = { navigation.back(route) },
            onShare = { memory, file -> shareMemory(context, memory, file, false) },
            friends = if (repository.hasActiveSession()) environment.cloud().friends else null,
        )
        AppRoute.Friends -> FriendsScreen(
            entryViewModel(navigation, entry) {
                val cloud = environment.cloud()
                FriendsViewModel(cloud.friends, cloud.chat, options = cloud.uid()?.let { ConversationOptionsStore(context, it) })
            },
            onSelect = { tab -> navigation.navigate(route, mainTabRoute(tab, repository)) },
            onInvite = { navigation.navigate(route, AppRoute.FriendInvite) },
            onRequests = { navigation.navigate(route, AppRoute.FriendRequests) },
            onGroups = { navigation.navigate(route, AppRoute.GroupChats) },
            // Owner 2026-11-16: a friend opens the conversation at once; the rest is in the chat's header.
            onFriend = { friend -> navigation.navigate(route, AppRoute.Chat, argument = friend.pairId) },
            onBlockFriend = { pair -> navigation.navigate(route, AppRoute.BlockFriend, argument = pair) },
            onManageBlocked = { navigation.navigate(route, AppRoute.BlockedUsers) },
            onOpenMemoryFeed = { id -> navigation.navigate(route, AppRoute.FriendMemories, argument = id) },
            onPlus = { destination -> openPlus(context, navigation, route, destination) },
            // Owner 2026-12-03: groups sit in the same chat list; a new group opens right away.
            groups = entryViewModel(navigation, entry) {
                val cloud = environment.cloud()
                com.mori.memorymap.feature.friends.GroupChatViewModel(null, cloud.groupChat, cloud.friends, navigation.drafts(route),
                    cloud.uid()?.let { com.mori.memorymap.feature.friends.GroupLocalStore(context, it) })
            },
            onOpenGroup = { id -> navigation.navigate(route, AppRoute.GroupChat, argument = id) },
            onManageFriend = { pair -> navigation.navigate(route, AppRoute.FriendManage, argument = pair) },
            onReportFriend = { pair -> navigation.navigate(route, AppRoute.ReportFriend, argument = pair) },
        )
        AppRoute.GroupChats, AppRoute.GroupChat -> {
            val vm = entryViewModel(navigation, entry) {
                val cloud = environment.cloud()
                com.mori.memorymap.feature.friends.GroupChatViewModel(entry.argument, cloud.groupChat, cloud.friends, navigation.drafts(route),
                    cloud.uid()?.let { com.mori.memorymap.feature.friends.GroupLocalStore(context, it) })
            }
            // Mori Admin can pause group chats (Bật/tắt tính năng); the app follows within seconds.
            com.mori.memorymap.feature.control.PausableFeature(com.mori.memorymap.feature.control.CoreFeatureFlags.GROUP_CHATS,
                stringResource(R.string.groups_title), onBack = { navigation.back(route) }) {
            if (route == AppRoute.GroupChats) com.mori.memorymap.feature.friends.GroupInboxScreen(
                vm, onBack = { navigation.back(route) },
                onOpen = { id -> navigation.navigate(route, AppRoute.GroupChat, argument = id) },
            ) else com.mori.memorymap.feature.friends.GroupThreadScreen(vm) { navigation.back(route) }
            }
        }
        AppRoute.FriendInvite -> {
            val vm = entryViewModel(navigation, entry) {
                InviteViewModel(environment.cloud().friends, drafts = navigation.drafts(route))
            }
            val pending by navigation.pendingInvite.collectAsState()
            val busy by vm.state.collectAsState()
            LaunchedEffect(pending, busy.redeeming) {
                pending?.takeIf { !busy.redeeming && navigation.state.value.top.id == entry.id }?.let {
                    vm.prefill(it)
                    navigation.inviteOpened(it)
                }
            }
            InviteScreen(vm, onBack = { navigation.back(route) },
                onMoriTap = { navigation.navigate(route, AppRoute.MoriTap) },
                onInviteMethod = { navigation.navigate(route, friendInviteRoute(it)) })
        }
        AppRoute.FriendInviteQr, AppRoute.FriendInviteCode, AppRoute.FriendInviteLink -> {
            val method = when (route) {
                AppRoute.FriendInviteQr -> com.mori.memorymap.feature.friends.InviteMethod.Qr
                AppRoute.FriendInviteCode -> com.mori.memorymap.feature.friends.InviteMethod.Code
                else -> com.mori.memorymap.feature.friends.InviteMethod.Link
            }
            val vm = entryViewModel(navigation, entry) {
                InviteViewModel(environment.cloud().friends, drafts = navigation.drafts(route))
            }
            InviteScreen(vm, onBack = { navigation.back(route) }, method = method)
        }
        AppRoute.MoriTap -> {
            val model = entryViewModel(navigation, entry) {
                val cloud = environment.cloud()
                com.mori.memorymap.feature.friends.tap.MoriTapViewModel(cloud.moriTap, { cloud.uid() != null })
            }
            val stack by navigation.state.collectAsState()
            // Mori Admin can pause Mori Tap (NFC) like any other feature.
            com.mori.memorymap.feature.control.PausableFeature(com.mori.memorymap.feature.control.CoreFeatureFlags.MORI_TAP,
                stringResource(R.string.mori_tap_name), onBack = { navigation.back(route) }) {
            com.mori.memorymap.feature.friends.tap.MoriTapScreen(
                model, current = stack.top.id == entry.id,
                onBack = { navigation.back(route) },
                onChat = { pair -> navigation.navigate(route, AppRoute.Chat, argument = pair) },
                onProfile = { pair -> navigation.navigate(route, AppRoute.FriendManage, argument = pair) },
                onRequests = { navigation.navigate(route, AppRoute.FriendRequests) },
                onInviteMethod = { navigation.navigate(route, friendInviteRoute(it)) },
            )
            }
        }
        AppRoute.FriendRequests -> RequestsScreen(
            entryViewModel(navigation, entry) { RequestsViewModel(environment.cloud().friends) },
            onBack = { navigation.back(route) },
            onInvite = { navigation.navigate(route, AppRoute.FriendInvite) },
        )
        AppRoute.FriendManage -> FriendManageScreen(
            entryViewModel(navigation, entry) {
                FriendManageViewModel(environment.cloud().friends, checkNotNull(entry.argument))
            },
            live = { friend ->
                // Live location is Mori+ (owner 2026-11-18: plain Mori shows no Mori+ feature on its screens).
                if (!plusOn) return@FriendManageScreen
                val liveModel = entryViewModel(navigation, entry) {
                    com.mori.memorymap.feature.live.LiveLocationViewModel(environment.cloud().live, environment.cloud().friends,
                        onSharingChanged = { com.mori.memorymap.feature.live.LiveLocationService.setSharing(context, it) })
                }
                val liveNow by liveModel.state.collectAsState()
                com.mori.memorymap.feature.live.LiveConsentCard(friend, liveNow.consentWith(friend), System.currentTimeMillis()) { span ->
                    liveModel.share(friend, span)
                }
                if (liveNow.shareFailed) androidx.compose.material3.Text(stringResource(R.string.live_share_failed),
                    color = com.mori.memorymap.designsystem.MoriColorPrimitives.error, style = com.mori.memorymap.designsystem.MoriTypography.caption)
            },
            onBack = { navigation.back(route) },
            onShare = { navigation.navigate(route, AppRoute.ShareToFriend, argument = entry.argument) },
            onStreak = { navigation.navigate(route, AppRoute.ChatStreak, argument = entry.argument) },
            customize = { backdrop ->
                val style = entryViewModel(navigation, entry) {
                    com.mori.memorymap.feature.friends.ChatStyleViewModel(environment.cloud().chatStyle, checkNotNull(entry.argument))
                }
                com.mori.memorymap.feature.friends.ChatCustomizeSection(style, backdrop)
            },
            onCloseFriends = { navigation.navigate(route, AppRoute.CloseFriends) },
            onBlock = { navigation.navigate(route, AppRoute.BlockFriend, argument = entry.argument) },
            onReport = { navigation.navigate(route, AppRoute.ReportFriend, argument = entry.argument) },
        )
        AppRoute.CloseFriends, AppRoute.BlockedUsers, AppRoute.BlockFriend, AppRoute.ReportFriend, AppRoute.ReportContent -> SafetyScreen(
            entryViewModel(navigation, entry) {
                val services = environment.cloud()
                SafetyViewModel(when (route) {
                    AppRoute.CloseFriends -> SafetyPage.CloseFriends
                    AppRoute.BlockedUsers -> SafetyPage.BlockedUsers
                    AppRoute.BlockFriend -> SafetyPage.Block
                    AppRoute.ReportContent -> SafetyPage.ReportContent
                    else -> SafetyPage.Report
                }, services.safety, services.friends, entry.argument)
            }, onBack = { navigation.back(route) },
        )
        AppRoute.Chat -> {
            val pair = checkNotNull(entry.argument)
            val chat = entryViewModel(navigation, entry) {
                val cloud = environment.cloud()
                val deletedBefore = cloud.uid()?.let { ConversationOptionsStore(context, it).read(pair).deletedAt } ?: 0L
                ChatViewModel(cloud.chat, cloud.friends, pair, cloud.chatStyle, drafts = navigation.drafts(route),
                    deletedBefore = deletedBefore)
            }
            val chatState by chat.state.collectAsState()
            val top = navigation.state.collectAsState().value.top
            val latest = (chatState.feed as? com.mori.memorymap.feature.friends.ChatFeed.Ready)?.messages
                ?.asSequence()?.filterNot { it.fromMe }?.mapNotNull { it.sentAtMillis }?.maxOrNull()
            LaunchedEffect(top.id, latest, pair) {
                if (top.id == entry.id) environment.cloud().uid()?.let { uid ->
                    ConversationOptionsStore(context, uid).markRead(pair, latest)
                }
            }
            val streak = entryViewModel(navigation, entry) {
                chatStreakViewModel(environment, pair, chat.state.map { it.feed })
            }
            ChatScreen(
                chat,
                onBack = { navigation.back(route) },
                // Owner 2026-11-16: everything about the friend is reached from the chat's header.
                onInfo = { navigation.navigate(route, AppRoute.FriendManage, argument = pair) },
                onSendMemory = { navigation.navigate(route, AppRoute.ShareToFriend, argument = pair) },
                onOpenShare = { id -> navigation.navigate(route, AppRoute.SharedMemoryView, argument = id) },
                onManageBlocked = { navigation.navigate(route, AppRoute.BlockedUsers) },
                onOpenMapQuote = { memory, fromMe ->
                    val me = environment.cloud().uid()
                    val other = me?.let { chatPeer(pair, it) }
                    if (me != null && !fromMe) navigation.navigate(route, AppRoute.MemoryDetail, argument = memory)
                    else if (me != null && other != null) SocialNoticeTarget.read(me, SocialNoticeKind.MapPhoto.wire, "$other/$memory")?.let {
                        SocialNoticeOpen.enqueue(it)
                    }
                },
                streakBadge = { ChatStreakBadge(streak) { navigation.navigate(route, AppRoute.ChatStreak, argument = pair) } },
                // Owner 2026-12-03: seen, typing, edit, forward, search, photos, nicknames, active status.
                extras = entryViewModel(navigation, entry) {
                    val cloud = environment.cloud()
                    com.mori.memorymap.feature.friends.ChatExtrasViewModel(pair, cloud.uid(),
                        com.mori.memorymap.feature.friends.ChatExtrasRepository(cloud.uid), cloud.chat, cloud.friends, cloud.groupChat, context)
                },
                myUid = environment.cloud().uid(),
            )
        }
        AppRoute.ChatStreak -> ChatStreakRoute(
            entryViewModel(navigation, entry) { chatStreakViewModel(environment, checkNotNull(entry.argument)) },
            onBack = { navigation.back(route) },
        )
        AppRoute.ShareToFriend -> ShareToFriendScreen(
            entryViewModel(navigation, entry) {
                ShareToFriendViewModel(environment.cloud().friends, memories, checkNotNull(entry.argument),
                    thumbnail = { memory -> thumbnailOf(memories.photo(memory)) })
            },
            onBack = { navigation.back(route) },
        )
        AppRoute.SharedMemoryView -> SharedMemoryScreen(
            entryViewModel(navigation, entry) {
                SharedMemoryViewModel(environment.cloud().friends, checkNotNull(entry.argument), chat = environment.cloud().chat)
            },
            onBack = { navigation.back(route) },
            onReport = { navigation.navigate(route, AppRoute.ReportContent, argument = entry.argument) },
        )
        AppRoute.Calendar -> com.mori.memorymap.feature.timeline.MemoryCalendarScreen(
            entryViewModel(navigation, entry) { com.mori.memorymap.feature.timeline.MemoryCalendarViewModel(
                memories, navigation.drafts(route), environment.local().filter) },
            onBack = { navigation.back(route) },
            onOpen = { memory -> navigation.navigate(route, AppRoute.MemoryDetail, argument = memory.id) },
            onTab = { tab -> navigation.navigate(route, mainTabRoute(tab, repository)) },
        )
        AppRoute.Timeline -> {
            // Owner request 2026-11-04: opening the Timeline marks its memories as seen (the camera's badge clears).
            val seenList by memories.memories.collectAsState()
            // Only while the Timeline is shown: it stays alive behind the other tabs (KeptTabs).
            val shown = com.mori.memorymap.designsystem.tabShown()
            LaunchedEffect(seenList, shown) { if (shown) HistorySeen.of(context).seeAll(seenList) }
            TimelineScreen(
                entryViewModel(navigation, entry) {
                    TimelineViewModel(memories, navigation.drafts(route), shared = environment.local().filter)
                },
                onSelect = { tab -> navigation.navigate(route, mainTabRoute(tab, repository)) },
                onOpen = { memory -> navigation.navigate(route, AppRoute.MemoryDetail, argument = memory.id) },
                // UI12 D: the list position lives as long as this entry, not this composition (Camera → Back keeps it).
                listState = remember(entry.id) { navigation.entryState(entry, "timeline.list") { LazyListState() } },
                onCalendar = { navigation.navigate(route, AppRoute.Calendar) },
            )
        }
        AppRoute.Profile -> ProfileScreen(extras = environment.profile(),
            qr = entryViewModel(navigation, entry) { InviteViewModel(environment.cloud().friends) }, viewModel =
            entryViewModel(navigation, entry) {
                ProfileViewModel(repository, cloudCleanup = { cleanBeforeAccountDeletion(environment) })
            },
            onSelect = { tab -> navigation.navigate(route, mainTabRoute(tab, repository)) },
            onNavigate = { destination -> navigation.navigate(route, destination.route) },
            onPlus = { destination -> openPlus(context, navigation, route, destination) },
            // Signed out (here or elsewhere): the guest Memory Map replaces the stack, so no route that needs a session
            // and none of its drafts remain. Memories on this device are untouched.
            onSignedOut = { signedOutToLogin(navigation, route, SignOutLock.of(context), AccountTraces.of(context)) },
        )
        AppRoute.FriendMemories -> {
            val activity = LocalMapActivity.current
            val react = activity.react
            val reply = activity.reply
            val model = entryViewModel(navigation, entry) {
                PublishedMemoryActionsViewModel(
                    writeReaction = { memory, emoji ->
                        react?.invoke(memory, emoji)
                            ?: FriendsResult.Failed(CloudFailure.PermissionDenied)
                    },
                    sendReply = { memory, id, body ->
                        reply?.invoke(memory, id, body)
                            ?: FriendsResult.Failed(CloudFailure.PermissionDenied)
                    },
                )
            }
            PublishedMemoriesScreen(entry.argument, model,
                onBack = { navigation.back(route) }, onMap = { key ->
                    repository.sessionUid()?.let { uid -> SocialNoticeTarget.read(uid, SocialNoticeKind.MapPhoto.wire, key) }
                        ?.let(SocialNoticeOpen::enqueue)
                })
        }
        AppRoute.Capture -> CaptureScreen(
            entryViewModel(navigation, entry) {
                CaptureViewModel(memories, captures, auth = repository, friends = environment.cloud().friends,
                    history = HistorySeen.of(context), ratios = PhotoRatioStore.of(context))
            },
            onClose = { navigation.back(route) },
            onCaptured = { file -> navigation.navigate(route, AppRoute.CapturePreview, argument = file) },
            onNavigate = { destination ->
                navigation.navigate(route, when (destination) {
                    CaptureDestination.Gallery -> AppRoute.Import
                    CaptureDestination.Friends -> mainTabRoute(MainTab.Friends, repository)
                    CaptureDestination.Profile -> mainTabRoute(MainTab.Profile, repository)
                    CaptureDestination.Invite -> AppRoute.FriendInvite
                    CaptureDestination.Studio -> AppRoute.CameraStudio
                    CaptureDestination.FriendMemories -> AppRoute.FriendMemories
                }, argument = "latest".takeIf { destination == CaptureDestination.FriendMemories })
            },
            onOpenFriend = { friend -> navigation.navigate(route, AppRoute.FriendManage, argument = friend.pairId) },
            onSelectTab = { tab -> if (tab != MainTab.Capture) navigation.navigate(route, mainTabRoute(tab, repository)) },
        )
        AppRoute.CapturePreview -> PhotoPreviewScreen(
            entryViewModel(navigation, entry) {
                MemoryComposerViewModel(checkNotNull(entry.argument), captures, memories, navigation.drafts(route),
                    onCaptureSaved = { saved ->
                        environment.streak().photo.recordCapture(saved.id, saved.createdAtMillis, System.currentTimeMillis())
                    }, clipLength = ::clipMillis, capturePlace = { at -> com.mori.memorymap.feature.capture.capturePlace(context, at) },
                    capturePlaceUpdates = { at -> com.mori.memorymap.feature.capture.capturePlaceUpdates(context, at) })
            },
            recipients = memoryRecipients(),
            onRetake = { navigation.back(route) },
            // B.7: back on Memory Map, which shows "Đã lưu ký ức" (MemoryMapViewModel observes the save).
            onSaved = { navigation.navigate(route, AppRoute.MemoryMap) },
            onMissing = { navigation.back(route) },
            onNavigate = { destination ->
                when (destination) {
                    PreviewDestination.CreateMemory ->
                        navigation.navigate(route, AppRoute.CreateMemory, argument = entry.argument)
                    PreviewDestination.AddToMemory ->
                        navigation.navigate(route, AppRoute.AddToMemory, argument = entry.argument)
                }
            },
        )
        AppRoute.CreateMemory -> CreateMemoryScreen(
            entryViewModel(navigation, entry) {
                MemoryComposerViewModel(checkNotNull(entry.argument), captures, memories, navigation.drafts(route),
                    onCaptureSaved = { saved ->
                        environment.streak().photo.recordCapture(saved.id, saved.createdAtMillis, System.currentTimeMillis())
                    }, clipLength = ::clipMillis, capturePlace = { at -> com.mori.memorymap.feature.capture.capturePlace(context, at) },
                    capturePlaceUpdates = { at -> com.mori.memorymap.feature.capture.capturePlaceUpdates(context, at) },
                    placeNames = placeNames as? com.mori.memorymap.feature.memory.PlaceNamer)
            },
            recipients = memoryRecipients(),
            onBack = { navigation.back(route) },
            onSaved = { navigation.navigate(route, AppRoute.MemoryMap) },
            onMissing = { navigation.navigate(route, AppRoute.Capture) },
            onNavigate = { destination ->
                when (destination) {
                    CreateMemoryDestination.Audience -> navigation.navigate(route, AppRoute.Audience)
                }
            },
        )
        // Owner request 2026-11-04: the screens behind buttons that did nothing yet (feature/more).
        AppRoute.Notifications -> NotificationsScreen(memories, onBack = { navigation.back(route) },
            onOpen = { memory -> navigation.navigate(route, AppRoute.MemoryDetail, argument = memory.id) })
        AppRoute.SavedMemories -> SavedMemoriesScreen(memories, onBack = { navigation.back(route) },
            onOpen = { memory -> navigation.navigate(route, AppRoute.MemoryDetail, argument = memory.id) })
        AppRoute.MoriPlus -> com.mori.memorymap.feature.passport.MoriPlusScreen(onBack = { navigation.back(route) },
            onOpen = { destination -> openPlus(context, navigation, route, destination) })
        // A Mori+ screen reached without Mori+ (a restored stack, the switch turned off): the Mori+ page instead.
        AppRoute.FlameLegends, AppRoute.Capsules, AppRoute.Constellation, AppRoute.Jar, AppRoute.World3D,
        AppRoute.Trips -> if (!plusOn) com.mori.memorymap.feature.passport.MoriPlusScreen(onBack = { navigation.back(route) },
                onOpen = { destination -> openPlus(context, navigation, route, destination) })
            else PlusRouteContent(route, navigation, memories)
        AppRoute.Crossings, AppRoute.Duo -> if (!plusOn) com.mori.memorymap.feature.passport.MoriPlusScreen(
                onBack = { navigation.back(route) }, onOpen = { destination -> openPlus(context, navigation, route, destination) })
            else {
            val social = entryViewModel(navigation, entry) { com.mori.memorymap.feature.plus.SocialPlusViewModel(environment.cloud().friends) }
            PlusRouteContent(route, navigation, memories) { social }
        }
        AppRoute.Passport -> if (!plusOn) com.mori.memorymap.feature.passport.MoriPlusScreen(onBack = { navigation.back(route) },
                onOpen = { destination -> openPlus(context, navigation, route, destination) })
            else com.mori.memorymap.feature.passport.PassportScreen(
            entryViewModel(navigation, entry) { com.mori.memorymap.feature.passport.PassportViewModel(memories, world = com.mori.memorymap.feature.passport.WorldPlaces(context)) },
            onBack = { navigation.back(route) })
        AppRoute.LifeStatistics -> LifeStatisticsScreen(memories, java.time.Year.now().value,
            onBack = { navigation.back(route) }, onRecap = { navigation.navigate(route, AppRoute.YearRecap) })
        AppRoute.YearRecap -> YearRecapScreen(
            entryViewModel(navigation, entry) { YearRecapViewModel(memories, java.time.Year.now().value) },
            onClose = { navigation.back(route) },
            onOpen = { memory -> navigation.navigate(route, AppRoute.MemoryDetail, argument = memory.id) })
        AppRoute.EditProfile -> EditProfileScreen(entryViewModel(navigation, entry) { EditProfileViewModel(repository) },
            onBack = { navigation.back(route) }, onSaved = { navigation.back(route) }, extras = environment.profile(),
            onAvatar = { navigation.navigate(route, AppRoute.AvatarEdit) }, onBirthday = { navigation.navigate(route, AppRoute.Birthday) })
        AppRoute.AvatarEdit -> AvatarRoute(
            entryViewModel(navigation, entry) { AvatarViewModel(environment.profile(), AndroidAvatarImages) },
            onBack = { navigation.back(route) }, onPermissions = { navigation.navigate(route, AppRoute.PermissionSettings) })
        AppRoute.Birthday -> BirthdayRoute(
            entryViewModel(navigation, entry) { BirthdayViewModel(environment.profile()) },
            onBack = { navigation.back(route) }, onPrivacy = { navigation.navigate(route, AppRoute.PrivacySettings) })
        AppRoute.AddToMemory -> AddToMemoryScreen(memories, checkNotNull(entry.argument),
            onBack = { navigation.back(route) },
            onAdded = { memory ->
                capturedAt?.let { environment.streak().photo.recordCapture(memory.id, it, System.currentTimeMillis()) }
                navigation.navigate(route, AppRoute.MemoryMap) // returns to the map at the bottom of the stack
                navigation.navigate(AppRoute.MemoryMap, AppRoute.MemoryDetail, argument = memory.id)
            })
        // Never on the stack: AppNavigator only reports it.
        AppRoute.Audience -> Unit
    }
}

/** The bottom-navigation tabs (the camera shows the bar too since UI17 G): moving between them is sideways (UI17 I). */
internal val TAB_ROUTES = setOf(AppRoute.MemoryMap, AppRoute.Timeline, AppRoute.Capture, AppRoute.Friends, AppRoute.Profile)
private val AUTH_PERMISSION_ROUTES = setOf(AppRoute.NewAccountIntroduction, AppRoute.Permission, AppRoute.PermissionLocation, AppRoute.PermissionNotifications,
    AppRoute.PermissionCamera, AppRoute.PermissionMicrophone)

/** Clear the old account's routes before showing Login. */
internal fun signedOutToLogin(navigation: AppNavViewModel, from: AppRoute,
    lock: SignOutLock, traces: AccountTraces) {
    if (navigation.state.value.top.route != from) return
    lock.lock()
    navigation.pendingInvite.value?.let(navigation::inviteOpened)
    navigation.featureTourStep(null)
    traces.clear()
    navigation.navigate(from, AppRoute.Login, clearStack = true)
}

/** Route of a Settings row's Figma reaction; null for a row that is not a button. */
internal fun settingsRoute(target: SettingsTarget): AppRoute? = when (target) {
    SettingsTarget.None -> null
    SettingsTarget.Import -> AppRoute.Import
    SettingsTarget.Appearance -> AppRoute.Appearance
    SettingsTarget.Permissions -> AppRoute.PermissionSettings
    SettingsTarget.Privacy -> AppRoute.PrivacySettings
    SettingsTarget.Sync -> AppRoute.SyncSettings
    SettingsTarget.Help -> AppRoute.Help
    SettingsTarget.About -> AppRoute.About
    SettingsTarget.Reminders -> AppRoute.NotificationPreferences
}

private val ProfileDestination.route: AppRoute
    get() = when (this) {
        ProfileDestination.YearStatistics -> AppRoute.LifeStatistics
        ProfileDestination.MoriPlus -> AppRoute.MoriPlus
        ProfileDestination.Passport -> AppRoute.Passport
        ProfileDestination.EditProfile -> AppRoute.EditProfile
        ProfileDestination.SavedMemories -> AppRoute.SavedMemories
        ProfileDestination.Settings -> AppRoute.Settings
    }

private val MemoryMapDestination.route: AppRoute
    get() = when (this) {
        MemoryMapDestination.Search -> AppRoute.Search
        MemoryMapDestination.Notifications -> AppRoute.Notifications
        MemoryMapDestination.Streak -> AppRoute.PhotoStreak
        MemoryMapDestination.YearStats -> AppRoute.LifeStatistics
        MemoryMapDestination.Import -> AppRoute.Import
        MemoryMapDestination.Timeline -> AppRoute.Timeline
        MemoryMapDestination.Capture -> AppRoute.Capture
        MemoryMapDestination.Friends -> AppRoute.Friends
        MemoryMapDestination.Profile -> AppRoute.Profile
    }

/**
 * Route of a bottom-navigation tab. "Cá nhân" needs the session from the real source at the tap: Profile with one,
 * Login without ([AppNavigator.profileEntry]). Map returns to the Memory Map already on the stack.
 */
private fun mainTabRoute(tab: MainTab, auth: AuthRepository): AppRoute = when (tab) {
    MainTab.Map -> AppRoute.MemoryMap
    MainTab.Timeline -> AppRoute.Timeline
    MainTab.Capture -> AppRoute.Capture
    MainTab.Friends -> if (auth.hasActiveSession()) AppRoute.Friends else AppRoute.Login
    MainTab.Profile -> AppNavigator.profileEntry(auth.hasActiveSession())
}

/** ViewModel owned by one back-stack entry (cleared when the entry is popped). */
@Composable
private inline fun <reified VM : ViewModel> entryViewModel(
    navigation: AppNavViewModel,
    entry: BackStackEntry,
    crossinline create: () -> VM,
): VM = remember(entry.id) {
    ViewModelProvider.create(navigation.storeFor(entry), viewModelFactory { initializer { create() } })[VM::class]
}

/** Honest notice text for a contract destination that is not built yet (no fake screen, no silent tap). */
private fun friendInviteRoute(method: com.mori.memorymap.feature.friends.InviteMethod): AppRoute = when (method) {
    com.mori.memorymap.feature.friends.InviteMethod.Qr -> AppRoute.FriendInviteQr
    com.mori.memorymap.feature.friends.InviteMethod.Code -> AppRoute.FriendInviteCode
    com.mori.memorymap.feature.friends.InviteMethod.Link -> AppRoute.FriendInviteLink
}

private fun unavailableText(route: AppRoute): Int = when (route) {
    // UI20 5: the only route still reported — other audiences need shared photo storage (BLOCKED in the Figma table).
    AppRoute.Audience -> R.string.unavailable_audience
    else -> R.string.status_service_unavailable // built routes are never reported
}

/**
 * Opens a Mori+ feature from anywhere it is offered (the Mori+ page, Profile, Friends, the map; owner 2026-11-17): the art
 * styles open their picker on the map, live location its panel on the map; the rest their own screen.
 */
private fun openPlus(context: android.content.Context, navigation: AppNavViewModel, from: AppRoute,
    destination: com.mori.memorymap.feature.plus.PlusDestination) {
    // Plain Mori (owner 2026-11-17): a Mori+ feature opens the Mori+ page, which introduces it and offers the upgrade.
    if (!com.mori.memorymap.feature.plus.MoriPlusStatus.of(context).active.value) {
        if (from != AppRoute.MoriPlus) navigation.navigate(from, AppRoute.MoriPlus)
        return
    }
    if (destination == com.mori.memorymap.feature.plus.PlusDestination.ArtMap) {
        com.mori.memorymap.feature.map.MapArtStore.of(context).requestPicker()
    }
    if (destination == com.mori.memorymap.feature.plus.PlusDestination.Live) {
        com.mori.memorymap.feature.live.LivePanelRequest.request()
    }
    navigation.navigate(from, destination.route())
}
