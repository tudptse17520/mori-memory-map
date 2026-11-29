package com.mori.memorymap.feature.gallery

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mori.memorymap.MainActivity
import com.mori.memorymap.R
import com.mori.memorymap.feature.control.scheduleDailyReminder
import com.mori.memorymap.feature.control.isDailyReminderTime
import com.mori.memorymap.feature.plus.MoriPlusStatus
import com.mori.memorymap.feature.memory.MemoryStores
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The days worth suggesting (owner 2026-11-16, "Tự động tìm ký ức": suggest, the person decides): days of the last
 * [lookBackDays] with at least [minPhotos] photos taken and no memory yet, newest first, never [alreadyNotified]. Pure.
 */
fun autoFindDays(photoDays: List<LocalDate>, memoryDays: Set<LocalDate>, today: LocalDate, alreadyNotified: Set<LocalDate>,
    minPhotos: Int = 3, lookBackDays: Long = 3): List<LocalDate> =
    photoDays.filter { !it.isBefore(today.minusDays(lookBackDays - 1)) && !it.isAfter(today) }
        .groupingBy { it }.eachCount().filter { (day, n) -> n >= minPhotos && day !in memoryDays && day !in alreadyNotified }
        .keys.sortedDescending()

/** On or off (off until the person turns it on), and the days already suggested. */
class AutoFindPrefs private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("mori-autofind", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(prefs.getBoolean("on", false))
    val on: StateFlow<Boolean> = state.asStateFlow()
    fun set(on: Boolean) { prefs.edit().putBoolean("on", on).apply(); state.value = on }
    fun notified(): Set<LocalDate> = prefs.getStringSet("notified", emptySet()).orEmpty().mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()
    fun markNotified(days: Collection<LocalDate>, today: LocalDate) {
        val keep = (notified() + days).filter { !it.isBefore(today.minusDays(7)) }.map { it.toString() }.toSet()
        prefs.edit().putStringSet("notified", keep).apply()
    }

    companion object {
        @Volatile private var instance: AutoFindPrefs? = null
        fun of(context: Context): AutoFindPrefs = instance ?: synchronized(this) {
            instance ?: AutoFindPrefs(context.applicationContext).also { instance = it }
        }
    }
}

/** A screen asked for from outside (a notification): the host opens it once. */
object AppOpenRequests {
    var pending: String? by mutableStateOf(null)
    const val EXTRA = "mori.open"
    const val IMPORT = "import"
}

object AutoFind {
    private const val REQUEST = 7321
    private const val CHANNEL = "auto-find"
    private const val NOTIFICATION = 7322

    private fun hasPhotos(context: Context): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_IMAGES
            else android.Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED ||
            (Build.VERSION.SDK_INT >= 34 && ContextCompat.checkSelfPermission(context,
                android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED)
    }

    /** The days of photos taken in the last few days, read from the phone's gallery only (nothing leaves the phone). */
    private fun recentPhotoDays(context: Context, zone: ZoneId): List<LocalDate> {
        val since = System.currentTimeMillis() - 4L * 24 * 3600 * 1000
        val out = ArrayList<LocalDate>()
        context.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media.DATE_TAKEN),
            "${MediaStore.Images.Media.DATE_TAKEN} >= ?", arrayOf(since.toString()), null)?.use { c ->
            while (c.moveToNext()) out += Instant.ofEpochMilli(c.getLong(0)).atZone(zone).toLocalDate()
        }
        return out
    }

    /** Looks once; posts "Mori tìm thấy ký ức" when there is a day to suggest. */
    suspend fun check(context: Context) {
        val app = context.applicationContext
        val prefs = AutoFindPrefs.of(app)
        if (!prefs.on.value || !hasPhotos(app) || !NotificationManagerCompat.from(app).areNotificationsEnabled()) return
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val memories = withTimeoutOrNull(5_000) { MemoryStores.of(app).memories.memories.filterNotNull().first() } ?: return
        val memoryDays = memories.map { Instant.ofEpochMilli(it.createdAtMillis).atZone(zone).toLocalDate() }.toSet()
        val days = autoFindDays(runCatching { recentPhotoDays(app, zone) }.getOrDefault(emptyList()), memoryDays, today, prefs.notified())
        if (days.isEmpty()) return
        prefs.markNotified(days, today)
        post(app, days.size)
    }

    private fun post(context: Context, count: Int) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.autofind_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, REQUEST, Intent(context, MainActivity::class.java).putExtra(AppOpenRequests.EXTRA, AppOpenRequests.IMPORT)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(NOTIFICATION, NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.autofind_title))
            .setContentText(context.resources.getQuantityString(R.plurals.autofind_body, count, count))
            .setAutoCancel(true).setContentIntent(open).build())
    }

    /** Every evening at 20:00 local time while on (inexact, no special permission); off cancels it. */
    fun schedule(context: Context, onlyIfMissing: Boolean = false) = scheduleDailyReminder(
        context, REQUEST, AutoFindReceiver::class.java, AutoFindPrefs.of(context).on.value, onlyIfMissing)

}

class AutoFindReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val armOnly = intent.action != null
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                AutoFind.schedule(app)
                if (!armOnly && isDailyReminderTime() && MoriPlusStatus.signedInUid(app) != null) withTimeoutOrNull(8_000) { AutoFind.check(app) }
            } finally {
                pending.finish()
            }
        }
    }
}
