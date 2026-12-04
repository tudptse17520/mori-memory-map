package com.mori.memorymap.feature.qa

import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider
import com.mori.memorymap.designsystem.*
import com.mori.memorymap.feature.onboarding.OnboardingViewModel
import com.mori.memorymap.feature.settings.*
import com.mori.memorymap.navigation.*
import java.io.File
import kotlinx.coroutines.*

/** Production navigation/screens, explicit isolated dependencies. Driver verifies both PID log gates before Start. */
class Ui20HarnessActivity : ComponentActivity() {
    private lateinit var session: Ui20QaSession
    private var navigation: AppNavViewModel? = null
    private var requestedScene by mutableStateOf<String?>(null)
    /** UI20 6: a device condition simulated inside this host only (no system setting is changed). */
    private var condition by mutableStateOf(QaCondition())
    private var appearance: AppearanceWindow? = null
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!QaFirebaseApps.isolated(this) || !switches(this)) { finish(); return }
        enableEdgeToEdge()
        requestedScene = intent.getStringExtra("qaRoute")
        condition = QaCondition.of(intent)
        session = ViewModelProvider(this)[Ui20QaSession::class.java]
        setContent {
            val s by session.state.collectAsState()
            MoriFoundationTheme {
                if (!s.ready) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TextButton(onClick = session::start, enabled = !s.starting) { Text(if (s.starting) "UI20 đang chuẩn bị" else "Bắt đầu UI20 cô lập") }
                        s.failureClass?.let { Text("UI20 dừng: $it") }
                    }
                } else {
                    // ActivityResultRegistryOwner is found through ContextWrapper.baseContext. Keep the Activity
                    // available to Compose launchers while files, permissions and external intents remain scoped.
                    val uiContext = remember { QaFileContext(this@Ui20HarnessActivity, session.root) }
                    val nav = remember { ViewModelProvider(this, AppNavViewModel.factory(session.auth::hasActiveSession))[AppNavViewModel::class.java] }
                    val onboarding = remember { ViewModelProvider(this, OnboardingViewModel.factory(object : com.mori.memorymap.feature.onboarding.OnboardingProgress {
                        override suspend fun hasSeenOnboarding() = true
                        override suspend fun markSeen() = Unit
                    }))[OnboardingViewModel::class.java] }
                    val holidays = remember { HolidayThemeScheduler().also { it.refresh() } }
                    val theme by holidays.theme.collectAsState()
                    LaunchedEffect(nav) {
                        navigation = nav
                        if (nav.state.value.top.route == AppRoute.Onboarding && savedInstanceState == null)
                            nav.navigate(AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
                        appearance = AppearanceWindow(this@Ui20HarnessActivity, session.appearance).also { it.attach() }
                    }
                    LaunchedEffect(requestedScene) { requestedScene?.let { scene(it, nav) } }
                    val base = androidx.compose.ui.platform.LocalDensity.current
                    val c = condition
                    CompositionLocalProvider(LocalContext provides uiContext,
                        LocalMoriHostEnvironment provides session.environment, LocalHolidayTheme provides theme,
                        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density,
                            if (c.fontScale > 0f) c.fontScale else base.fontScale),
                        androidx.compose.ui.platform.LocalLayoutDirection provides
                            if (c.rtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            Box(if (c.widthDp > 0) Modifier.width(androidx.compose.ui.unit.Dp(c.widthDp.toFloat())).fillMaxHeight()
                                else Modifier.fillMaxSize()) {
                                MoriAppHost(nav, onboarding, session.auth, session.local.memories, session.local.captures, session.local.placeNames)
                                MoriHolidayDecoration(theme, Modifier.matchParentSize())
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        condition = QaCondition.of(intent)
        val next = intent.getStringExtra("qaRoute")
        if (next == requestedScene) {
            if (intent.getBooleanExtra("qaRefreshScene", false)) navigation?.let { nav -> next?.let { work.launch { scene(it, nav) } } }
        } else requestedScene = next
    }

    private suspend fun scene(name: String, nav: AppNavViewModel) {
        val route = AppRoute.entries.firstOrNull { it.name == name && it.implemented } ?: return
        val argument = when (route.argument) {
            RouteArgument.MemoryId -> session.firstMemoryId
            RouteArgument.FriendPair -> session.pairId
            RouteArgument.ShareId -> session.sharedId
            RouteArgument.PublishedMemory -> "latest"
            RouteArgument.GroupChatId -> return
            RouteArgument.Email -> "Đã ẩn trong kiểm thử"
            RouteArgument.CaptureFile -> withContext(Dispatchers.IO) {
                val file = session.local.captures.newFile()
                File(session.context.cacheDir, "synthetic/test-0.jpg").copyTo(file, overwrite = true)
                file.name
            }
            null -> null
        }
        // Re-opening the screen on top: leave it first, as a user would (Back, then open), so it loads afresh.
        if (nav.state.value.top.route == route) nav.back(route)
        nav.navigate(nav.state.value.top.route, route, argument = argument)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig); appearance?.onConfigurationChanged(newConfig)
    }
    override fun onDestroy() { work.cancel(); super.onDestroy() }
}

private fun switches(context: Context) = listOf("debug-auth-emulator", "debug-firestore-emulator").all {
    runCatching { File(context.filesDir, it).readText().trim() == "localhost" }.getOrDefault(false)
}

/** Only restores the owner's per-app night/icon state. The driver cleans owned local data after backend cleanup. */
class Ui20RestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!QaFirebaseApps.isolated(context) || !switches(context)) return
        val original = File(context.cacheDir, "shared/ui20-runtime/owner-appearance")
        if (!original.isFile) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val saved = appearanceOf(original.readText())
                if (android.os.Build.VERSION.SDK_INT >= 31)
                    context.getSystemService(UiModeManager::class.java).setApplicationNightMode(saved.nightMode())
                if (HolidayBackgroundRefresh.refresh(context)) pending.resultCode = 1
            } finally { pending.finish() }
        }
    }
}

/** Font scale, layout direction and window width simulated by the QA host (bounded: 0.85–2.0, 320–600 dp). */
data class QaCondition(val fontScale: Float = 0f, val rtl: Boolean = false, val widthDp: Int = 0) {
    companion object {
        fun of(intent: Intent) = QaCondition(
            fontScale = intent.getFloatExtra("qaFontScale", 0f).takeIf { it in 0.85f..2f } ?: 0f,
            rtl = intent.getBooleanExtra("qaRtl", false),
            widthDp = intent.getIntExtra("qaWidthDp", 0).takeIf { it in 320..600 } ?: 0,
        )
    }
}
