package com.mori.memorymap.feature.qa

import androidx.compose.runtime.collectAsState
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mori.memorymap.designsystem.MoriFoundationTheme
import com.mori.memorymap.feature.map.MemoryMapCanvases
import com.mori.memorymap.feature.map.MemoryMapScreen
import com.mori.memorymap.feature.map.MemoryMapViewModel
import com.mori.memorymap.feature.memory.CaptureStore
import com.mori.memorymap.feature.memory.ImportDraft
import com.mori.memorymap.feature.memory.ImportResult
import com.mori.memorymap.feature.memory.ImportSource
import com.mori.memorymap.feature.memory.LocalMemoryRepository
import com.mori.memorymap.feature.memory.MemoryLocation
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The real Memory Map on the real map, over generated memories in the cache at public places (Đà Lạt landmarks):
 * none of the owner's memories, no account. For the memory route lines.
 */
class RouteHarnessActivity : ComponentActivity() {
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var map by mutableStateOf<MemoryMapViewModel?>(null)
    private lateinit var repository: LocalMemoryRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        work.launch { start() }
        setContent {
            // The look the app shows (sapphire, or Mori+ gold), as MainActivity sets it.
            val plusOn by com.mori.memorymap.feature.plus.MoriPlusStatus.of(this).active.collectAsState()
            androidx.compose.runtime.SideEffect { com.mori.memorymap.designsystem.MoriPalette.plus = plusOn }
            MoriFoundationTheme {
                val vm = map
                if (vm == null) Text("Preparing route test")
                else MemoryMapScreen(vm, onNavigate = {}, canvas = MemoryMapCanvases.forThisBuild { id: String ->
                    repository.memories.value?.firstOrNull { it.id == id }?.let(repository::photo)
                })
            }
        }
    }

    private suspend fun start() {
        val root = File(cacheDir, "shared/route-test").also { if (it.exists()) it.deleteRecursively(); it.mkdirs() }
        repository = LocalMemoryRepository(File(root, "memories"), CaptureStore(File(root, "captures")))
        repository.load()
        val day = LocalDate.now().minusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val stops = listOf(
            Triple("Ga Đà Lạt", 11.9418, 108.4552), Triple("Hồ Xuân Hương", 11.9416, 108.4419),
            Triple("Chợ Đà Lạt", 11.9429, 108.4371), Triple("Dinh Bảo Đại", 11.9306, 108.4294),
        )
        withContext(Dispatchers.IO) {
            stops.forEachIndexed { i, (title, lat, lon) ->
                val file = File(root, "seed-$i.jpg")
                val bitmap = Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(240 - i * 30, 150 + i * 20, 110 + i * 30)) }
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                // qaOnThisDay: two of the memories were made on this day 1 and 3 years ago ("Ngày này năm xưa").
                val at = if (intent.getBooleanExtra("qaOnThisDay", false) && i < 2) {
                    LocalDate.now().minusYears(if (i == 0) 1L else 3L).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() +
                        (10 + i) * 3_600_000L
                } else day + (9 + i * 2) * 3_600_000L
                val saved = repository.import(ImportDraft(listOf(ImportSource(file.name) { file.inputStream() }), at, title,
                    location = MemoryLocation(lat, lon, 5f)))
                check(saved is ImportResult.Saved)
            }
        }
        map = MemoryMapViewModel(repository, LocalDate.now().year, work, onThisDaySeen = object : com.mori.memorymap.feature.map.OnThisDaySeen {
            private var seen: LocalDate? = null
            override fun isSeen(day: LocalDate) = seen == day
            override fun markSeen(day: LocalDate) { seen = day }
        })
    }

    override fun onDestroy() {
        work.cancel()
        super.onDestroy()
    }
}
