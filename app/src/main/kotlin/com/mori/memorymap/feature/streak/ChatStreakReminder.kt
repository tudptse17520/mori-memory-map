package com.mori.memorymap.feature.streak

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.mori.memorymap.MainActivity
import com.mori.memorymap.R
import com.mori.memorymap.feature.control.scheduleDailyReminder
import com.mori.memorymap.feature.control.isDailyReminderTime
import com.mori.memorymap.feature.cloud.CloudServices
import com.mori.memorymap.feature.cloud.MoriFirestore
import com.mori.memorymap.feature.friends.FriendsResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.time.LocalDate

/** Retains the existing opt-in. Older saved time values are ignored. */
@Immutable
data class ChatReminderPrefs(val on: Boolean = false)

internal object ChatReminderCodec {
    fun encode(p: ChatReminderPrefs) = "${p.on}\n"
    fun decode(text: String?): ChatReminderPrefs = ChatReminderPrefs(text?.lineSequence()?.firstOrNull()?.trim() == "true")
}

internal fun shouldRemindChat(days: Set<LocalDate>, today: LocalDate, mineToday: Boolean, theirsToday: Boolean): Boolean =
    today !in days && today.minusDays(1) in days && !(mineToday && theirsToday)

class ChatReminderStore private constructor(private val file: File) {
    private val state = MutableStateFlow(read())
    val prefs: StateFlow<ChatReminderPrefs> = state.asStateFlow()

    fun read(): ChatReminderPrefs = try { ChatReminderCodec.decode(if (file.isFile) file.readText() else null) } catch (_: IOException) { ChatReminderPrefs() }

    fun set(prefs: ChatReminderPrefs) {
        state.value = prefs
        try { file.parentFile?.mkdirs(); file.writeText(ChatReminderCodec.encode(prefs)) } catch (_: IOException) { }
    }

    companion object {
        @Volatile private var instance: ChatReminderStore? = null
        fun of(context: Context): ChatReminderStore = instance ?: synchronized(this) {
            instance ?: ChatReminderStore(File(context.applicationContext.filesDir, "streak/chat-reminder")).also { instance = it }
        }
    }
}

/** One inexact while-idle alarm at 20:00 local time (no exact-alarm permission); firing arms the next day's. */
object ChatReminderScheduler {
    private const val REQUEST = 7311
    fun sync(context: Context, prefs: ChatReminderPrefs, onlyIfMissing: Boolean = false) =
        scheduleDailyReminder(context, REQUEST, ChatStreakReminderReceiver::class.java, prefs.on, onlyIfMissing)
}

/**
 * At the daily reminder: for each friend whose chat streak is running and whose day is not complete, a notification
 * "Chuỗi với … sắp tắt" (works with the app closed: it reads today's messages of that conversation, nothing else).
 */
class ChatStreakReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val armOnly = intent.action != null
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefs = ChatReminderStore.of(app).read()
                ChatReminderScheduler.sync(app, prefs)
                if (!armOnly && isDailyReminderTime() && prefs.on && NotificationManagerCompat.from(app).areNotificationsEnabled()) {
                    withTimeoutOrNull(8_000) { remind(app) }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun remind(app: Context) {
        val me = com.mori.memorymap.feature.plus.MoriPlusStatus.signedInUid(app) ?: return
        val friends = (CloudServices.of(app).friends.overview() as? FriendsResult.Ok)?.value?.friends ?: return
        val today = streakDay(System.currentTimeMillis())
        val start = today.atStartOfDay(StreakZone).toInstant()
        for (friend in friends) {
            val log = StreakDayStore(File(app.filesDir, "streak/chat/" + friend.pairId.filter { it.isLetterOrDigit() || it == '_' } + ".log"))
                .also { it.load() }
            val days = (log.data as? StreakData.Ready)?.days?.keys ?: continue
            if (today.minusDays(1) !in days) continue
            val todays = runCatching {
                MoriFirestore.get().collection("conversations").document(friend.pairId).collection("messages")
                    .whereGreaterThanOrEqualTo("createdAt", com.google.firebase.Timestamp(java.util.Date.from(start)))
                    .orderBy("createdAt", Query.Direction.ASCENDING).get(Source.SERVER).await().documents
            }.getOrNull() ?: continue
            val mine = todays.any { it.getString("fromUid") == me }
            val theirs = todays.any { it.getString("fromUid") != me }
            if (shouldRemindChat(days, today, mine, theirs)) {
                val body = when {
                    mine -> R.string.chat_reminder_waiting
                    theirs -> R.string.chat_reminder_reply
                    else -> R.string.chat_reminder_body
                }
                post(app, friend.name, friend.pairId.hashCode(), body)
            }
        }
    }

    private fun post(context: Context, name: String, id: Int, body: Int) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.chat_reminder_channel),
            NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(BASE + (id and 0xFFF), NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.chat_reminder_title, name))
            .setContentText(context.getString(body))
            .setAutoCancel(true).setContentIntent(open).build())
    }

    private companion object {
        const val CHANNEL = "chat-streak-reminder"
        const val BASE = 74000
    }
}

/** The chat reminder choice displayed in Notification Settings. */
class ChatReminderViewModel(activityContext: Context,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) : ViewModel(scope) {
    // Only the application context outlives the screen (audit B8, lint StaticFieldLeak: an Activity was kept).
    private val context: Context = activityContext.applicationContext
    private val store = ChatReminderStore.of(context)
    val prefs: StateFlow<ChatReminderPrefs> = store.prefs
    fun set(prefs: ChatReminderPrefs) {
        viewModelScope.launch(Dispatchers.IO) {
            store.set(prefs)
            ChatReminderScheduler.sync(context, prefs)
        }
    }
}
