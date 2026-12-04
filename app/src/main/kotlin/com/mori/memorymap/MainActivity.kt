package com.mori.memorymap

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.ViewModelProvider
import com.mori.memorymap.designsystem.MoriFoundationTheme
import com.mori.memorymap.designsystem.MoriHolidayDecoration
import com.mori.memorymap.designsystem.LocalHolidayTheme
import com.mori.memorymap.feature.auth.AuthServices
import com.mori.memorymap.feature.auth.HostActivity
import com.mori.memorymap.feature.cloud.CloudServices
import com.mori.memorymap.feature.memory.MemoryStores
import com.mori.memorymap.feature.onboarding.SharedPreferencesOnboardingProgress
import com.mori.memorymap.feature.onboarding.OnboardingStart
import com.mori.memorymap.feature.onboarding.OnboardingViewModel
import com.mori.memorymap.feature.settings.AppearanceStore
import com.mori.memorymap.feature.settings.AppearanceWindow
import com.mori.memorymap.feature.settings.HolidayThemeScheduler
import com.mori.memorymap.feature.settings.AndroidHolidayLauncherIcons
import com.mori.memorymap.feature.settings.HolidayBackgroundRefresh
import com.mori.memorymap.feature.share.SharedPhotos
import com.mori.memorymap.navigation.AppNavViewModel
import com.mori.memorymap.navigation.AccountTraces
import com.mori.memorymap.navigation.MoriAppHost
import com.mori.memorymap.navigation.SignOutLock
import com.mori.memorymap.navigation.applyAccountAppearance
import com.mori.memorymap.navigation.signedOutToLogin

class MainActivity : ComponentActivity() {
    private lateinit var appearance: AppearanceWindow
    private lateinit var navigation: AppNavViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BuildConfig.DEBUG && com.mori.memorymap.navigation.BackendIsolationGuard.ownerEntryBlocked) {
            finish(); return
        }
        // UI20 4a: the saved appearance (palette, bar icons, night mode) is applied before the first frame.
        // UI20 6: a weak device draws the calm glass fallback instead of the refraction shader.
        com.mori.memorymap.designsystem.MoriGlassQuality.measure(this)
        appearance = AppearanceWindow(this, AppearanceStore.of(this)).also { it.attach() }
        // Firebase Authentication (owner decision UI06). Its session is restored from the provider's own store before
        // this point, so restoration below asks the real source; a saved route never counts as a sign-in.
        HostActivity.attach(this) // Credential Manager (Google) shows its picker over this Activity
        val repository = AuthServices.repository
        navigation = ViewModelProvider(this, AppNavViewModel.factory(repository::hasActiveSession))[
            AppNavViewModel::class.java]
        if (savedInstanceState == null) receiveInvite(intent)
        MemoryStores.initialize(this)
        // UI16: opt-in memory sync follows the memories in the background; while it is off (the default) or signed
        // out it does nothing and Firestore is never created.
        CloudServices.of(this)
        // A cold start: the copy of a photo shared earlier is no longer needed by the app that received it (UI12 G).
        if (savedInstanceState == null) SharedPhotos.clear(cacheDir)
        val progress = SharedPreferencesOnboardingProgress(
            getSharedPreferences(SharedPreferencesOnboardingProgress.FILE, MODE_PRIVATE))
        val onboardingStart = if (navigation.state.value.top.route == com.mori.memorymap.navigation.AppRoute.NewAccountIntroduction) {
            OnboardingStart.NewAccount
        } else OnboardingStart.SplashOnly
        val onboarding = ViewModelProvider(this, OnboardingViewModel.factory(progress, onboardingStart))[OnboardingViewModel::class.java]
        val holidays = HolidayThemeScheduler()
        val launcherIcons = AndroidHolidayLauncherIcons(this)
        val plus = com.mori.memorymap.feature.plus.MoriPlusStatus.of(this)
        val signOutLock = SignOutLock.of(this)
        applyAccountAppearance(this, repository.sessionUid().takeUnless { signOutLock.locked })
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { HolidayBackgroundRefresh.schedule(applicationContext) }
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    holidays.refresh()
                    withContext(Dispatchers.IO) { launcherIcons.apply(holidays.theme.value, plus.active.value) }
                    delay(60_000)
                }
            }
        }
        // For Mori Admin, on this signed-in person's own profile: the day they opened Mori (owner decision 2026-11-14;
        // see ActiveDays), then device, memory counts and how often Mori opened, crashed or froze (2026-11-15; see
        // ProfileSignals). Sessions count while the app is in front; nothing runs in the background.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                com.mori.memorymap.feature.stats.ProfileSignals.onForeground(applicationContext)
                com.mori.memorymap.feature.control.MoriPush.foreground = true
                try {
                    // At every start and at every sign-in while open (UI21: a new account signs in after the start,
                    // and Mori Admin did not see it until the app was opened again).
                    signedInAccount().collectLatest { uid ->
                        if (uid != repository.sessionUid()) return@collectLatest
                        applyAccountAppearance(applicationContext, uid.takeUnless { signOutLock.locked })
                        if (uid == null && navigation.state.value.stack.any { it.route.requiresSession }) {
                            signedOutToLogin(navigation, navigation.state.value.top.route,
                                signOutLock, AccountTraces.of(applicationContext))
                        }
                        com.mori.memorymap.feature.control.ActivityNotifications.schedule(applicationContext, uid.takeUnless { signOutLock.locked })
                        if (uid != null && !signOutLock.locked) withContext(Dispatchers.IO) {
                            launch { com.mori.memorymap.feature.control.ChatNotifications.listen(applicationContext, uid) }
                            com.mori.memorymap.feature.friends.ActiveDays.sync(applicationContext)
                            com.mori.memorymap.feature.stats.ProfileSignals.sync(applicationContext)
                            kotlinx.coroutines.coroutineScope {
                                // Who sees each memory (owner 2026-11-16): shared or taken back whenever an audience changes.
                                launch {
                                    MemoryStores.of(applicationContext, uid).memories.memories
                                        .map { list -> list?.associate { it.id to it.audience } }
                                        .distinctUntilChanged()
                                        .collectLatest { audiences ->
                                            if (audiences == null) return@collectLatest
                                            delay(800)
                                            if (plus.accountUid.value != uid) return@collectLatest
                                            com.mori.memorymap.feature.friends.AudienceSync.reconcile(applicationContext)
                                        }
                                }
                                // My photo and shared birthday for friends, then every change while signed in and open.
                                com.mori.memorymap.feature.profile.ProfileCloudSync.run(applicationContext, uid)
                            }
                        }
                    }
                } finally {
                    com.mori.memorymap.feature.control.MoriPush.foreground = false
                    com.mori.memorymap.feature.stats.ProfileSignals.onBackground(applicationContext)
                }
            }
        }
        // What Mori Admin set (maintenance, minimum version, Mori+ switches, announcement), live while the app is open.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                com.mori.memorymap.feature.control.AppControlStore.start(applicationContext)
                try { kotlinx.coroutines.awaitCancellation() } finally { com.mori.memorymap.feature.control.AppControlStore.stop() }
            }
        }
        // The person's own look (Mori+, owner 2026-11-16): palette, background and font, on every screen at once; the
        // approved look whenever Mori+ is off.
        lifecycleScope.launch {
            val looks = com.mori.memorymap.feature.settings.MoriLookStore.of(applicationContext)
            // Available now, like every Mori+ feature while Mori+ is not sold; Mori Admin's "look" switch pauses it.
            // Plain Mori (owner 2026-11-17): the approved look until Mori+ is on.
            kotlinx.coroutines.flow.combine(looks.choice, com.mori.memorymap.feature.control.AppControlStore.state, plus.active) { choice, control, on ->
                choice to (on && control.enabled(com.mori.memorymap.feature.plus.PlusDestination.Look))
            }.collect { (choice, on) -> com.mori.memorymap.feature.settings.MoriLookStore.apply(choice, on) }
        }
        // Mori+ turning on or off changes the icon now, not at the next minute (owner request 2026-11-13).
        lifecycleScope.launch {
            plus.active.collect { on ->
                // The app's look turns Mori+ at once on every open screen (palette tokens are snapshot state).
                com.mori.memorymap.designsystem.MoriPalette.plus = on
                withContext(Dispatchers.IO) { launcherIcons.apply(holidays.theme.value, on) }
                // Push topics follow Mori+: "all" always, "plus" while it is on.
                com.mori.memorymap.feature.control.MoriPush.syncTopics(applicationContext, on)
                // The memory widget is Mori+ (owner 2026-11-18): offered in the widget picker only while Mori+ is on.
                withContext(Dispatchers.IO) {
                    runCatching {
                        packageManager.setComponentEnabledSetting(
                            android.content.ComponentName(applicationContext, com.mori.memorymap.feature.plus.widget.MemoryWidgetProvider::class.java),
                            if (on) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                            else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            android.content.pm.PackageManager.DONT_KILL_APP)
                    }
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                kotlinx.coroutines.flow.combine(plus.accountUid, plus.active, plus.showToFriends) { uid, active, show ->
                    uid to (active && show)
                }.collect {
                    com.mori.memorymap.feature.plus.PlusBadgeSync.sync(applicationContext)
                }
            }
        }
        intent?.let(com.mori.memorymap.feature.control.SocialNoticeOpen::receive)
        // A notification asked for a screen (Tự động tìm ký ức → Nhập ảnh); the host opens it.
        intent?.getStringExtra(com.mori.memorymap.feature.gallery.AppOpenRequests.EXTRA)?.let {
            com.mori.memorymap.feature.gallery.AppOpenRequests.pending = it
        }
        // Keep the next daily reminders armed for installed and newly enrolled devices.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                withContext(Dispatchers.IO) {
                    com.mori.memorymap.feature.gallery.AutoFind.schedule(applicationContext, onlyIfMissing = true)
                    val photo = com.mori.memorymap.feature.streak.ReminderStore.of(applicationContext).read()
                    com.mori.memorymap.feature.streak.AlarmReminderScheduler(applicationContext).ensure(photo)
                    val chat = com.mori.memorymap.feature.streak.ChatReminderStore.of(applicationContext).read()
                    com.mori.memorymap.feature.streak.ChatReminderScheduler.sync(applicationContext, chat, onlyIfMissing = true)
                }
            }
        }
        setContent {
            val holiday by holidays.theme.collectAsState()
            CompositionLocalProvider(LocalHolidayTheme provides holiday) {
                MoriFoundationTheme {
                    Box(Modifier.fillMaxSize()) {
                        val account by plus.accountUid.collectAsState()
                        val stores = remember(account) { MemoryStores.of(applicationContext, account) }
                        key(account) {
                            MoriAppHost(navigation, onboarding, repository, stores.memories, stores.captures,
                                placeNames = stores.placeNames)
                        }
                        MoriHolidayDecoration(holiday, Modifier.matchParentSize())
                        com.mori.memorymap.feature.control.AppControlLayer(Modifier.matchParentSize()) {
                            com.mori.memorymap.feature.control.UpdateDialog()
                            val plusOn by plus.active.collectAsState()
                            val welcomed by plus.welcomed.collectAsState()
                            if (plusOn && !welcomed) key(account) {
                                com.mori.memorymap.feature.plus.MoriPlusWelcome(onDone = {
                                    val route = navigation.state.value.top.route
                                    val destination = com.mori.memorymap.navigation.AppRoute.MoriPlus
                                    com.mori.memorymap.feature.onboarding.ScreenGuideProgress(applicationContext, account)
                                        .replay(com.mori.memorymap.navigation.guideSurface(destination, plus = true))
                                    plus.markWelcomed()
                                    if (route != destination) navigation.navigate(route, destination)
                                }, onSkip = plus::markWelcomed)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        appearance.onConfigurationChanged(newConfig)
    }

    // Live location (Mori+): positions go out while the app is in front and a few minutes after, only when the user
    // shares with someone (the service checks; nothing starts otherwise).
    override fun onStart() {
        super.onStart()
        val updates = com.mori.memorymap.feature.control.DirectUpdates
        lifecycleScope.launch(Dispatchers.IO) {
            updates.schedule(applicationContext)
            updates.check(applicationContext)
        }
        com.mori.memorymap.feature.live.LiveLocationService.onAppVisible(this)
        // Journey recording (owner 2026-12-03): opening the app (re)starts it when it is on; nothing otherwise.
        com.mori.memorymap.feature.journey.JourneyService.ensure(this)
    }

    override fun onStop() {
        com.mori.memorymap.feature.live.LiveLocationService.onAppHidden(this)
        // "Widget ký ức": new memories or a longer streak show on the home screen once the app is left.
        com.mori.memorymap.feature.plus.widget.MemoryWidget.refresh(this)
        super.onStop()
    }

    override fun onDestroy() {
        HostActivity.detach(this)
        super.onDestroy()
    }

    /** The signed-in account's uid (null when signed out or anonymous), each change once. */
    private fun signedInAccount(): kotlinx.coroutines.flow.Flow<String?> = kotlinx.coroutines.flow.callbackFlow {
        val auth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance() }.getOrNull()
        if (auth == null) { trySend(null); awaitClose { }; return@callbackFlow }
        val listener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { a ->
            trySend(a.currentUser?.takeUnless { it.isAnonymous }?.uid)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    private fun receiveInvite(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) {
            com.mori.memorymap.feature.friends.InviteCodes.fromAppLink(intent.dataString)?.let(navigation::queueInvite)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        com.mori.memorymap.feature.control.SocialNoticeOpen.receive(intent)
        receiveInvite(intent)
        intent.getStringExtra(com.mori.memorymap.feature.gallery.AppOpenRequests.EXTRA)?.let {
            com.mori.memorymap.feature.gallery.AppOpenRequests.pending = it
        }
    }
}
