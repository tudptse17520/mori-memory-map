package com.mori.memorymap.feature.settings

import androidx.compose.runtime.collectAsState
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.mori.memorymap.designsystem.MoriFoundationTheme
import com.mori.memorymap.designsystem.MoriHolidayDecoration
import com.mori.memorymap.designsystem.MoriBrandLogo
import com.mori.memorymap.designsystem.LocalHolidayTheme
import androidx.compose.ui.unit.dp
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.*

/** Only isolated test preferences; never starts the real navigation/auth/cloud repositories or opens owner memories. */
class AppearanceHarnessActivity : ComponentActivity() {
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowAppearance: AppearanceWindow? = null
    private var choice by mutableStateOf<AppearanceViewModel?>(null)
    private lateinit var holidays: HolidayThemeScheduler
    private lateinit var preferences: AppearanceStore
    private var result by mutableStateOf(false)
    private var starting by mutableStateOf(false)
    private var iconResult by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!emulatorFilesPresent(this)) { finish(); return }
        setContent {
            val holiday = if (choice == null) HolidayTheme.None else holidays.theme.collectAsState().value
            CompositionLocalProvider(LocalHolidayTheme provides holiday) {
            MoriFoundationTheme {
                val vm = choice
                if (vm == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = {
                        starting = true
                        work.launch {
                        // The driver checks both emulator log lines before this first data operation.
                        val root = File(cacheDir, TEST_DIR).also { it.mkdirs() }
                        File(root, "original-appearance").writeText(AppearanceStore.of(this@AppearanceHarnessActivity).appearance.value.name)
                        preferences = AppearanceStore(File(root, "appearance"))
                        val date = intent.getStringExtra("qaDate")?.takeIf {
                            it in setOf("2026-11-04", "2026-12-20", "2026-02-17", "2026-01-01", "2028-02-14", "2026-09-02",
                                "2026-09-25")
                        }
                        val clock = if (date == null) Clock.systemUTC() else Clock.fixed(
                            LocalDate.parse(date).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(), ZoneId.of("UTC"))
                        holidays = HolidayThemeScheduler(HolidayThemeResolver(IcuLunarCalendarSource(), clock))
                        holidays.refresh()
                        if (intent.getBooleanExtra("qaIcon", false)) {
                            iconResult = withContext(Dispatchers.IO) {
                                val icons = AndroidHolidayLauncherIcons(this@AppearanceHarnessActivity)
                                check(icons.apply(holidays.theme.value))
                                HolidayBackgroundRefresh.schedule(this@AppearanceHarnessActivity)
                                icons.activeAliases().joinToString(",")
                            }
                        }
                        windowAppearance = AppearanceWindow(this@AppearanceHarnessActivity, preferences).also { it.attach() }
                        choice = AppearanceViewModel(preferences, work)
                        starting = false
                        }
                    }, enabled = !starting) { Text("Bắt đầu kiểm giao diện UI20") }
                } else Box(Modifier.fillMaxSize()) {
                    if (result) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("UI20 đã lưu: ${preferences.appearance.collectAsState().value.name}")
                        Text("UI20 chủ đề: ${holidays.theme.collectAsState().value.name}")
                        if (iconResult.isNotEmpty()) Text("UI20 icon: $iconResult")
                        MoriBrandLogo(Modifier.size(80.dp))
                        TextButton(onClick = { choice = AppearanceViewModel(preferences, work); result = false }) {
                            Text("Mở lại Giao diện UI20")
                        }
                    } else AppearanceScreen(vm, onBack = { result = true })
                    val theme by holidays.theme.collectAsState()
                    MoriHolidayDecoration(theme, Modifier.matchParentSize())
                }
            }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        windowAppearance?.onConfigurationChanged(newConfig)
    }
    override fun onDestroy() { work.cancel(); super.onDestroy() }
    companion object { const val TEST_DIR = "ui20-appearance-harness" }
}

private fun emulatorFilesPresent(context: Context): Boolean =
    listOf("debug-auth-emulator", "debug-firestore-emulator").all {
        runCatching { File(context.filesDir, it).readText().trim() == "localhost" }.getOrDefault(false)
    }

/** Restore the owner's per-app platform setting before stopping the test process; do not alter preference files. */
class RestoreAppearanceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!emulatorFilesPresent(context)) return
        val file = File(context.cacheDir, AppearanceHarnessActivity.TEST_DIR + "/original-appearance")
        if (!file.isFile) return
        val original = appearanceOf(file.readText())
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(original.nightMode())
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try { if (HolidayBackgroundRefresh.refresh(context)) pending.resultCode = 1 }
            finally { pending.finish() }
        }
    }
}
