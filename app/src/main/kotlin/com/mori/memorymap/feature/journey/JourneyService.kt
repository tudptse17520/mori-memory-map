package com.mori.memorymap.feature.journey

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mori.memorymap.MainActivity
import com.mori.memorymap.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Records the road the user takes, all the time (owner decision 2026-12-03, "Tự ghi mọi lúc"): a foreground service of
 * type location with its ongoing notice, started from the app, after a reboot or an update (only with location "all
 * the time"). Battery: while moving it asks the GPS every [MOVING_MILLIS]; after [STILL_MILLIS] within
 * [STILL_METRES] it rests on the network position every [RESTING_MILLIS], and wakes the GPS once a fix shows a move.
 * Fixes go to [JourneyStore] on this device; [JourneyUploader] copies the day to the cloud now and then.
 */
class JourneyService : Service(), LocationListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mode: Mode? = null
    private var anchor: TrackPoint? = null
    private var ticker: Job? = null
    private var metresToday = 0.0
    private var noticeShown = -1L

    private enum class Mode { Moving, Resting }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val settings = JourneySettings.of(this)
        when (intent?.action) {
            ACTION_PAUSE -> settings.update { it.copy(pausedUntil = System.currentTimeMillis() + PAUSE_MILLIS) }
            ACTION_OFF -> settings.update { it.copy(recording = false) }
        }
        if (!settings.value.active(System.currentTimeMillis()) || !allowed(this, foreground = true)) {
            stop(); return START_NOT_STICKY
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(NOTICE_ID, notice(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            else startForeground(NOTICE_ID, notice())
        } catch (_: Exception) {
            stopSelf(); return START_NOT_STICKY
        }
        if (mode == null) {
            val store = JourneyStore.of(this)
            scope.launch(Dispatchers.IO) {
                metresToday = store.lines(store.dayOf(System.currentTimeMillis())).sumOf { it.metres }
            }
            listen(Mode.Moving)
        }
        if (ticker == null) ticker = scope.launch {
            while (true) {
                delay(TICK_MILLIS)
                if (!JourneySettings.of(this@JourneyService).value.active(System.currentTimeMillis())) { stop(); break }
                JourneyUploader.of(this@JourneyService).poke()
                refreshNotice()
            }
        }
        return START_STICKY
    }

    private fun listen(next: Mode) {
        if (mode == next) return
        val manager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return stop()
        manager.removeUpdates(this)
        try {
            when (next) {
                Mode.Moving -> {
                    if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER))
                        manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, MOVING_MILLIS, MOVING_METRES, this, Looper.getMainLooper())
                    if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                        manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, MOVING_MILLIS * 4, MOVING_METRES * 3, this, Looper.getMainLooper())
                }
                Mode.Resting -> {
                    if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                        manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, RESTING_MILLIS, RESTING_METRES, this, Looper.getMainLooper())
                    // Any position another app asks for comes too, at no cost.
                    manager.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, RESTING_MILLIS / 2, RESTING_METRES, this, Looper.getMainLooper())
                }
            }
            mode = next
        } catch (_: SecurityException) {
            stop()
        } catch (_: IllegalArgumentException) {
            mode = next
        }
    }

    override fun onLocationChanged(location: Location) {
        val point = TrackPoint(location.time.takeIf { it > 0 } ?: System.currentTimeMillis(), location.latitude, location.longitude,
            if (location.hasAccuracy()) location.accuracy else MAX_ACCURACY_METRES + 1, if (location.hasSpeed()) location.speed else -1f)
        val store = JourneyStore.of(this)
        val last = store.head
        if (point.accuracy <= MAX_ACCURACY_METRES && last != null && last.accuracy <= MAX_ACCURACY_METRES && point.at > last.at &&
            store.dayOf(point.at) == store.dayOf(last.at)) {
            val step = metresBetween(last, point)
            if (step / ((point.at - last.at) / 1000.0) < 70) metresToday += step
        } else if (last != null && store.dayOf(point.at) != store.dayOf(last.at)) metresToday = 0.0
        scope.launch(Dispatchers.IO) { store.append(point) }
        decide(point)
    }

    /** Moving or resting, from how far the traveller went from where they were [STILL_MILLIS] ago. */
    private fun decide(point: TrackPoint) {
        if (point.accuracy > MAX_ACCURACY_METRES * 2) return
        val start = anchor
        when {
            start == null || !near(start, point, STILL_METRES) -> {
                anchor = point
                listen(Mode.Moving)
            }
            point.at - start.at >= STILL_MILLIS -> listen(Mode.Resting)
        }
    }

    private fun refreshNotice() {
        val shown = (metresToday / 100).toLong()
        if (shown == noticeShown) return
        noticeShown = shown
        getSystemService(NotificationManager::class.java)?.notify(NOTICE_ID, notice())
    }

    private fun stop() {
        (getSystemService(Context.LOCATION_SERVICE) as? LocationManager)?.removeUpdates(this)
        mode = null
        JourneyUploader.of(this).poke()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        (getSystemService(Context.LOCATION_SERVICE) as? LocationManager)?.removeUpdates(this)
        scope.cancel()
        super.onDestroy()
    }

    private fun notice(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager?.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.journey_channel), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) })
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val pause = PendingIntent.getService(this, 1, Intent(this, JourneyService::class.java).setAction(ACTION_PAUSE), PendingIntent.FLAG_IMMUTABLE)
        val off = PendingIntent.getService(this, 2, Intent(this, JourneyService::class.java).setAction(ACTION_OFF), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.line_icon_locate_fixed)
            .setContentTitle(getString(R.string.journey_notice_title))
            .setContentText(getString(R.string.journey_notice_body, distanceLabel(metresToday)))
            .setOngoing(true).setSilent(true).setOnlyAlertOnce(true).setContentIntent(open)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, getString(R.string.journey_notice_pause), pause)
            .addAction(0, getString(R.string.journey_notice_off), off)
            .build()
    }

    companion object {
        private const val CHANNEL = "journey"
        private const val NOTICE_ID = 4311
        private const val ACTION_PAUSE = "com.mori.memorymap.journey.PAUSE"
        private const val ACTION_OFF = "com.mori.memorymap.journey.OFF"
        const val MOVING_MILLIS = 4_000L
        private const val MOVING_METRES = 8f
        private const val RESTING_MILLIS = 60_000L
        private const val RESTING_METRES = 60f
        private const val STILL_MILLIS = 3L * 60 * 1000
        private const val STILL_METRES = 60.0
        private const val TICK_MILLIS = 60_000L
        const val PAUSE_MILLIS = 60L * 60 * 1000

        fun fine(context: Context) =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

        fun always(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

        /** Started from the visible app the precise grant is enough; from the background it needs "all the time". */
        fun allowed(context: Context, foreground: Boolean) = fine(context) && (foreground || always(context))

        /** Start (or keep) recording when the user turned it on and the grants allow. */
        fun ensure(context: Context, fromBackground: Boolean = false) {
            val choice = JourneySettings.of(context).value
            if (!choice.active(System.currentTimeMillis()) || !allowed(context, !fromBackground)) return
            try { ContextCompat.startForegroundService(context, Intent(context, JourneyService::class.java)) } catch (_: Exception) { }
        }

        fun stopNow(context: Context) {
            context.stopService(Intent(context, JourneyService::class.java))
        }
    }
}

/** After a reboot or an update the recording continues by itself, only with location "all the time". */
class JourneyBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            JourneyService.ensure(context, fromBackground = true)
        }
    }
}
