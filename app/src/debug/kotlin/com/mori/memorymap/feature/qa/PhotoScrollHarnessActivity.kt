package com.mori.memorymap.feature.qa

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mori.memorymap.designsystem.MoriFoundationTheme
import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.gallery.MemoryPhotoViewerScreen
import com.mori.memorymap.feature.gallery.MemoryPhotosViewModel
import com.mori.memorymap.feature.memory.*
import com.mori.memorymap.feature.timeline.*
import java.io.File
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

/** Real photo screens, isolated local files, no cloud/auth services, no launcher entry or second app package. */
class PhotoScrollHarnessActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val session = ViewModelProvider(this)[PhotoScrollData::class.java]
        setContent {
            val repository by session.ready.collectAsState()
            MoriFoundationTheme {
                val repo = repository
                if (repo == null) Text("Preparing scroll test")
                else {
                    var route by remember { mutableStateOf(intent.getStringExtra("qaRoute") ?: "Timeline") }
                    var origin by remember { mutableStateOf(route) }
                    var selected by remember { mutableStateOf(repo.memories.value!!.first { it.extraPhotos.isNotEmpty() }.id) }
                    val timeline = remember { ViewModelProvider(this, viewModelFactory { initializer {
                        TimelineViewModel(repo, ScrollDrafts())
                    } })[TimelineViewModel::class.java] }
                    val calendar = remember { ViewModelProvider(this, viewModelFactory { initializer {
                        MemoryCalendarViewModel(repo, ScrollDrafts())
                    } })[MemoryCalendarViewModel::class.java] }
                    val open: (Memory) -> Unit = { selected = it.id; origin = route; route = "Viewer" }
                    Box(Modifier.fillMaxSize()) {
                        when (route) {
                            "Calendar" -> MemoryCalendarScreen(calendar, { route = "Timeline" }, open, {})
                            "Viewer" -> {
                                val viewer = remember(selected) { ViewModelProvider(this@PhotoScrollHarnessActivity, viewModelFactory { initializer {
                                    MemoryPhotosViewModel(selected, repo, ScrollDrafts())
                                } }).get("photo-$selected", MemoryPhotosViewModel::class.java) }
                                MemoryPhotoViewerScreen(viewer, { route = origin }, { _, _ -> false })
                            }
                            else -> TimelineScreen(timeline, {}, open, { route = "Calendar" })
                        }
                    }
                }
            }
        }
    }
}

private class ScrollDrafts : DraftStore {
    private val values = mutableMapOf<String, String>()
    override fun get(field: String) = values[field]
    override fun set(field: String, value: String) { values[field] = value }
}

class PhotoScrollData(application: Application) : AndroidViewModel(application) {
    val ready = MutableStateFlow<LocalMemoryRepository?>(null)
    init {
        viewModelScope.launch {
            ready.value = withContext(Dispatchers.IO) {
                val root = File(application.cacheDir, "shared/photo-scroll-test")
                val repo = LocalMemoryRepository(File(root, "memories"), CaptureStore(File(root, "capture")))
                repo.load()
                if (repo.memories.value.orEmpty().isEmpty()) {
                    val sources = File(root, "sources").also { it.mkdirs() }
                    val files = (0..7).map { index -> File(sources, "source-$index.jpg").also { file ->
                        val bitmap = Bitmap.createBitmap(2160, 2880, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bitmap)
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                        canvas.drawColor(Color.rgb(80 + index * 18, 125, 185 - index * 12))
                        repeat(1600) { n ->
                            paint.color = Color.rgb((n * 37 + index * 29) % 256, n * 71 % 256, n * 113 % 256)
                            canvas.drawCircle((n * 127 % 2160).toFloat(), (n * 193 % 2880).toFloat(), (30 + n % 60).toFloat(), paint)
                        }
                        paint.color = Color.WHITE; paint.textSize = 180f
                        canvas.drawText("Mori ${index + 1}", 100f, 400f, paint)
                        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)) }
                        bitmap.recycle()
                    } }
                    val month = YearMonth.now()
                    repeat(72) { i ->
                        val period = when (i) {
                            70 -> month.minusMonths(1)
                            71 -> month.minusYears(1)
                            else -> month
                        }
                        val time = period.atDay(period.lengthOfMonth() - i % period.lengthOfMonth()).atTime(12, i % 60)
                            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        val photos = if (i < 6) (0..4).map { files[(i + it) % files.size] } else listOf(files[i % files.size])
                        check(repo.import(ImportDraft(photos.map { file -> ImportSource(file.name) { file.inputStream() } },
                            time, "Ảnh kiểm ${i + 1}")) is ImportResult.Saved)
                    }
                }
                repo
            }
        }
    }
}
