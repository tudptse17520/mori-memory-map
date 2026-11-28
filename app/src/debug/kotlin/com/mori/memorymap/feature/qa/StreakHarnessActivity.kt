package com.mori.memorymap.feature.qa

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mori.memorymap.designsystem.MoriFoundationTheme
import com.mori.memorymap.feature.memory.CaptureStore
import com.mori.memorymap.feature.memory.ImportDraft
import com.mori.memorymap.feature.memory.ImportResult
import com.mori.memorymap.feature.memory.ImportSource
import com.mori.memorymap.feature.memory.LocalMemoryRepository
import com.mori.memorymap.feature.friends.ChatFeed
import com.mori.memorymap.feature.friends.ChatMessage
import com.mori.memorymap.feature.streak.ChatStreakRoute
import com.mori.memorymap.feature.streak.ChatStreakViewModel
import com.mori.memorymap.feature.streak.PhotoStreakRoute
import kotlinx.coroutines.flow.flowOf
import com.mori.memorymap.feature.streak.StreakDayStore
import com.mori.memorymap.feature.streak.PhotoStreakViewModel
import com.mori.memorymap.feature.streak.ReminderStore
import com.mori.memorymap.feature.streak.ReminderViewModel
import com.mori.memorymap.feature.streak.StreakExits
import com.mori.memorymap.feature.streak.StreakPage
import com.mori.memorymap.feature.streak.StreakServices
import com.mori.memorymap.feature.streak.streakDay
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The real streak pages over files in the cache: no account, no cloud, none of the owner's memories or streak. Extras:
 * qaDays = days back from today that count ("0,1,2"), qaRun = that many days in a row ending today, qaPage = a page's code (none: the home), qaReminder = reminder on.
 */
class StreakHarnessActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val run = intent.getIntExtra("qaRun", 0).toLong()
        val days = if (run > 0) (0 until run).toList() else intent.getStringExtra("qaDays").orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }
        val reminderOn = intent.getBooleanExtra("qaReminder", false)
        val session = ViewModelProvider(this, viewModelFactory { initializer {
            StreakHarnessData(application, days, reminderOn, intent.getBooleanExtra("qaCelebrate", false))
        } })[StreakHarnessData::class.java]
        val page = StreakPage.decode(intent.getStringExtra("qaPage"))
        setContent {
            val ready by session.ready.collectAsState()
            MoriFoundationTheme {
                val data = ready
                if (data == null) Text("Preparing streak test")
                else {
                    val streak = remember { ViewModelProvider(this, viewModelFactory { initializer {
                        PhotoStreakViewModel(data.services.photo, data.repository)
                    } })[PhotoStreakViewModel::class.java] }
                    if (intent.hasExtra("qaChat")) {
                        val chat = remember { ViewModelProvider(this, viewModelFactory { initializer {
                            ChatStreakViewModel(data.services.photo, flowOf(ChatFeed.Ready(chatMessages(days, intent.getBooleanExtra("qaOneWay", false)))), { "Minh" })
                        } })[ChatStreakViewModel::class.java] }
                        ChatStreakRoute(chat) { finish() }
                    } else PhotoStreakRoute(page, streak, StreakExits({ finish() }, {}, {}, {}, {}))
                }
            }
        }
    }
}

/** Test messages only: both sides on each listed day, and one side today with [oneWay]. */
private fun chatMessages(days: List<Long>, oneWay: Boolean): List<ChatMessage> {
    val now = System.currentTimeMillis()
    val both = days.flatMap { back ->
        val at = now - back * 86_400_000L
        listOf(ChatMessage("a$back", true, "x", at, false), ChatMessage("b$back", false, "x", at, false))
    }
    return if (oneWay) both + ChatMessage("today", true, "x", now, false) else both
}

class StreakHarnessReady(val services: StreakServices, val repository: LocalMemoryRepository)

class StreakHarnessData(application: Application, days: List<Long>, reminderOn: Boolean, celebrate: Boolean) : AndroidViewModel(application) {
    val ready = MutableStateFlow<StreakHarnessReady?>(null)

    init {
        viewModelScope.launch {
            ready.value = withContext(Dispatchers.IO) {
                val root = File(application.cacheDir, "shared/streak-test").also { it.deleteRecursively(); it.mkdirs() }
                val repository = LocalMemoryRepository(File(root, "memories"), CaptureStore(File(root, "capture")))
                repository.load()
                val photo = File(root, "seed.jpg")
                val bitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(233, 150, 112)) }
                photo.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
                bitmap.recycle()
                val today = streakDay(System.currentTimeMillis())
                val saved = repository.import(ImportDraft(listOf(ImportSource(photo.name) { photo.inputStream() }), System.currentTimeMillis(), "Ảnh kiểm"))
                val id = (saved as ImportResult.Saved).memory.id
                val store = StreakDayStore(File(root, "photo.log")).also { it.load() }
                for (back in days) store.record(today.minusDays(back), id)
                // A test of the screens behind the celebration marks it seen; qaCelebrate leaves it to show.
                if (!celebrate) store.markLit(com.mori.memorymap.feature.streak.FlameSurface.Celebration, today)
                val reminders = ReminderStore(File(root, "reminders"))
                if (reminderOn) reminders.update { it.copy(photoOn = true) }
                StreakHarnessReady(StreakServices(store, reminders, {}, { reminderOn }, { store }), repository)
            }
        }
    }
}
