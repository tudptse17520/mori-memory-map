package com.mori.memorymap.feature.map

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
import androidx.compose.ui.unit.dp
import com.mori.memorymap.designsystem.MoriFoundationTheme
import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.detail.MemoryDetailScreen
import com.mori.memorymap.feature.detail.MemoryDetailViewModel
import com.mori.memorymap.feature.memory.*
import com.mori.memorymap.feature.timeline.TimelineScreen
import com.mori.memorymap.feature.timeline.TimelineViewModel
import com.mori.memorymap.feature.timeline.MemoryCalendarViewModel
import com.mori.memorymap.feature.timeline.MemoryCalendarScreen
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.*

/** Debug-only UI host: production screens, isolated synthetic files, no account or network repositories. */
class MapFilterHarnessActivity : ComponentActivity() {
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var map by mutableStateOf<MemoryMapViewModel?>(null)
    private lateinit var repository: LocalMemoryRepository
    private lateinit var timeline: TimelineViewModel
    private var detail by mutableStateOf<MemoryDetailViewModel?>(null)
    private var showTimeline by mutableStateOf(false)
    private var showCalendar by mutableStateOf(false)
    private lateinit var calendar: MemoryCalendarViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Do not permit this host to run without both emulator switches. The script checks the process logs before
        // tapping Start; no synthetic files or repositories are opened before that tap.
        if (listOf("debug-auth-emulator", "debug-firestore-emulator").any {
            File(filesDir, it).takeIf(File::isFile)?.readText()?.trim() != "localhost"
        }) { finish(); return }
        enableEdgeToEdge()
        setContent {
            MoriFoundationTheme {
                val vm = map
                when {
                    vm == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        TextButton(onClick = { work.launch { startSynthetic() } }) { Text("Bắt đầu kiểm thử UI18") }
                    }
                    detail != null -> MemoryDetailScreen(detail!!, onBack = { detail = null }, onNavigate = {},
                        onShare = { _, _, _ -> false }) // the synthetic harness never hands photos to other apps
                    showCalendar -> MemoryCalendarScreen(calendar, onBack = { showCalendar = false },
                        onOpen = { detail = MemoryDetailViewModel(it.id, repository, work) },
                        onTab = { if (it == MainTab.Map || it == MainTab.Timeline) { showCalendar = false; showTimeline = it == MainTab.Timeline } })
                    showTimeline -> TimelineScreen(timeline, onSelect = { if (it == MainTab.Map) showTimeline = false },
                        onCalendar = { showCalendar = true },
                        onOpen = { detail = MemoryDetailViewModel(it.id, repository, work) })
                    else -> Box(Modifier.fillMaxSize()) {
                        MemoryMapScreen(vm, onNavigate = { if (it == MemoryMapDestination.Timeline) showTimeline = true },
                            onOpenMemory = { detail = MemoryDetailViewModel(it, repository, work) })
                        val state by vm.state.collectAsState()
                        Column(Modifier.align(Alignment.Center).padding(8.dp)) {
                            Text("UI18 · ${state.canvas.pins.size} ghim")
                            TextButton(onClick = { detail = MemoryDetailViewModel("ui18-meal", repository, work) }) {
                                Text("Mở ký ức mẫu UI18")
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun startSynthetic() {
        if (map != null) return
        val year = LocalDate.now().year
        val root = File(cacheDir, "ui18-filter-harness")
        val index = File(root, "memories/index.json")
        withContext(Dispatchers.IO) {
            if (!index.exists()) {
                index.parentFile!!.mkdirs()
                val at = LocalDate.of(year, 6, 1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val point = MemoryLocation(10.77, 106.7, null)
                val meal = Memory("ui18-meal", at, "synthetic-missing.jpg", title = "Ký ức mẫu UI18", location = point,
                    groups = setOf(MemoryGroup.Friends, MemoryGroup.Food))
                index.writeText(MemoryIndexCodec.encode(listOf(meal,
                    meal.copy(id = "ui18-trip", groups = setOf(MemoryGroup.Friends, MemoryGroup.Trips)),
                    meal.copy(id = "ui18-event", groups = setOf(MemoryGroup.Events)),
                    meal.copy(id = "ui18-ungrouped", groups = emptySet()))))
            }
        }
        repository = LocalMemoryRepository(File(root, "memories"), CaptureStore(File(root, "captures")))
        repository.load()
        val shared = SharedMemoryFilter()
        val drafts = object : DraftStore {
            private val values = mutableMapOf<String, String>()
            override fun get(field: String): String? = values[field]
            override fun set(field: String, value: String) { values[field] = value }
        }
        timeline = TimelineViewModel(repository, drafts, scope = work, shared = shared)
        calendar = MemoryCalendarViewModel(repository, drafts, shared, scope = work)
        map = MemoryMapViewModel(repository, year, work, shared = shared)
    }

    override fun onDestroy() { work.cancel(); super.onDestroy() }
}
