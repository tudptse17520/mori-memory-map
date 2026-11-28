package com.mori.memorymap.feature.streak

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.MainActivity
import com.mori.memorymap.R
import com.mori.memorymap.feature.control.scheduleDailyReminder
import com.mori.memorymap.feature.control.isDailyReminderTime
import com.mori.memorymap.feature.plus.MoriPlusStatus
import java.io.File
import java.io.IOException
import java.util.concurrent.Executor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ReminderPrefs(val photoOn: Boolean = true)

internal object ReminderCodec {
    fun encode(prefs: ReminderPrefs) = "${prefs.photoOn}\n"

    // An absent setting gets the new default. Keep explicit choices from previous versions.
    fun decode(text: String?): ReminderPrefs = if (text == null) ReminderPrefs()
        else ReminderPrefs(text.lineSequence().firstOrNull()?.trim() == "true")
}

/** Figma 472:105: "Chỉ nhắc khi hôm nay chưa đủ điều kiện, bạn đã bật nhắc và thiết bị cho phép". Pure. */
fun shouldRemind(prefs: ReminderPrefs, data: StreakData, today: java.time.LocalDate, deviceAllows: Boolean): Boolean {
    val ready = data as? StreakData.Ready ?: return false // never nag on data that cannot be read
    return prefs.photoOn && deviceAllows && today !in ready.days
}

/** The words of the reminder: 472:201. A running streak is told there is time; otherwise a plain invitation. */
@StringRes
fun reminderTitle(phase: StreakPhase): Int = if (phase == StreakPhase.AtRisk) R.string.reminder_push_running else R.string.reminder_push_start

@StringRes
fun reminderBody(phase: StreakPhase): Int = if (phase == StreakPhase.AtRisk) R.string.reminder_push_running_body else R.string.reminder_push_start_body

/** One small private file; written off the main thread. */
class ReminderStore(private val file: File, private val background: Executor = Executor { it.run() }) {
    private val state = MutableStateFlow(ReminderPrefs())
    val prefs: StateFlow<ReminderPrefs> = state.asStateFlow()

    fun load() = background.execute { state.value = read() }

    fun read(): ReminderPrefs = try {
        ReminderCodec.decode(if (file.isFile) file.readText() else null)
    } catch (_: IOException) {
        ReminderPrefs()
    }

    fun update(edit: (ReminderPrefs) -> ReminderPrefs) {
        state.update(edit)
        val snapshot = state.value
        background.execute {
            try {
                file.parentFile?.mkdirs()
                file.writeText(ReminderCodec.encode(snapshot))
            } catch (_: IOException) {
                // Kept for this run.
            }
        }
    }

    companion object {
        @Volatile
        private var instance: ReminderStore? = null

        fun of(context: Context): ReminderStore = instance ?: synchronized(this) {
            instance ?: ReminderStore(File(context.applicationContext.filesDir, "streak/reminders"), Dispatchers.IO.asExecutor())
                .also { instance = it; it.load() }
        }
    }
}

/** Arms or cancels the one pending reminder. */
fun interface ReminderScheduler {
    fun sync(prefs: ReminderPrefs)
}

/**
 * Inexact while-idle alarm: no exact-alarm permission, no background service. One alarm at a time; firing arms the next.
 * Android is asked to deliver at 20:00 local time and may delay it for battery management.
 */
class AlarmReminderScheduler(context: Context) : ReminderScheduler {
    private val app = context.applicationContext

    fun ensure(prefs: ReminderPrefs) = scheduleDailyReminder(app, REQUEST, StreakReminderReceiver::class.java, prefs.photoOn, true)

    override fun sync(prefs: ReminderPrefs) =
        scheduleDailyReminder(app, REQUEST, StreakReminderReceiver::class.java, prefs.photoOn, false)

    private companion object {
        const val REQUEST = 7301
    }
}

/** Fires at the chosen time, posts the reminder only if it should, and arms tomorrow's. */
class StreakReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        // After a reboot or an update the alarm is only armed again: the reminder has its own time.
        val armOnly = intent.action != null
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefs = ReminderStore.of(app).read()
                AlarmReminderScheduler(app).sync(prefs)
                if (armOnly || !isDailyReminderTime() || MoriPlusStatus.signedInUid(app) == null || !prefs.photoOn) return@launch
                val store = StreakDayStore(File(app.filesDir, "streak/photo.log")).also { it.load() }
                val today = streakDay(System.currentTimeMillis())
                if (shouldRemind(prefs, store.data, today, NotificationManagerCompat.from(app).areNotificationsEnabled())) {
                    post(app, photoStreakSummary((store.data as StreakData.Ready).days.keys, today).phase)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun post(context: Context, phase: StreakPhase) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel),
            NotificationManager.IMPORTANCE_DEFAULT).apply { description = context.getString(R.string.reminder_channel_body) })
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(NOTIFICATION, NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(reminderTitle(phase)))
            .setContentText(context.getString(reminderBody(phase)))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build())
    }

    private companion object {
        const val CHANNEL = "photo-streak-reminder"
        const val NOTIFICATION = 7302
    }
}

@Immutable
data class ReminderUiState(val prefs: ReminderPrefs, val deviceAllows: Boolean)

/** Reminder pages (449:4717, 449:4744, 472:75, 472:105). A choice is the user's own: granting a permission changes none. */
class ReminderViewModel(
    private val store: ReminderStore,
    private val scheduler: ReminderScheduler,
    private val deviceAllows: () -> Boolean,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val mutable = MutableStateFlow(ReminderUiState(store.prefs.value, deviceAllows()))
    val state: StateFlow<ReminderUiState> = mutable.asStateFlow()

    init {
        viewModelScope.launch { store.prefs.collect { prefs -> mutable.update { it.copy(prefs = prefs) } } }
    }

    /** The user may have changed the system setting while away. */
    fun refresh() = mutable.update { it.copy(deviceAllows = deviceAllows()) }

    fun setOn(on: Boolean) = apply { it.copy(photoOn = on) }

    private fun apply(edit: (ReminderPrefs) -> ReminderPrefs) {
        store.update(edit)
        scheduler.sync(store.prefs.value)
    }
}
