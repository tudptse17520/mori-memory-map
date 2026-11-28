package com.mori.memorymap.feature.live

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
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
import com.mori.memorymap.feature.cloud.CloudServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Sends the user's position to the friends they share live location with both ways. Owner decision 2026-11-17 (it was
 * "while the app is open and 5 minutes after" since 2026-11-12): it keeps going while the phone is carried, after the
 * app is left or the screen locked, until every consent of the user's has run out or "Dừng" on the ongoing notice. A
 * foreground service of type location, started only from the visible app (Android lets it continue then), using the
 * location grant the user already gave; no background location permission. A minute's timer stops it when the chosen
 * time (an hour, today) has run out.
 */
class LiveLocationService : Service(), LocationListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var linger: Job? = null
    private var last: LivePosition? = null
    private var mutual: Set<String> = emptySet()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ALL -> { stopAll(); return START_NOT_STICKY }
            // Leaving the app no longer stops sending (owner 2026-11-17): the consents and the timer below decide.
            ACTION_LINGER -> return START_NOT_STICKY
        }
        linger?.cancel()
        val notice = notice()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTICE_ID, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else startForeground(NOTICE_ID, notice)
        } catch (_: Exception) {
            stopSelf(); return START_NOT_STICKY
        }
        if (!listening) startUpdates()
        // Follow the consents: who to send to, and stop when nobody shares both ways.
        if (watch == null) watch = scope.launch {
            CloudServices.of(this@LiveLocationService).live.consents().collect { list ->
                latest = list
                loaded = true
                check()
            }
        }
        // A consent for an hour or for today ends by the clock, with no change in the cloud to tell: look every minute.
        if (clock == null) clock = scope.launch {
            while (true) {
                delay(CHECK_MILLIS)
                // Only once the consents have come: offline, sending simply waits.
                if (loaded) check()
            }
        }
        return START_NOT_STICKY
    }

    private var listening = false
    private var watch: Job? = null
    private var clock: Job? = null
    private var latest: List<LiveConsent> = emptyList()
    private var loaded = false

    /** Who to send to now; stops when none of the user's consents runs anymore. */
    private fun check() {
        val now = System.currentTimeMillis()
        mutual = latest.filter { it.mutual(now) }.map { it.pairId }.toSet()
        if (latest.none { it.mine(now) }) { setSharing(this, false); stopSelf() }
    }

    private fun startUpdates() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val manager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (!granted || manager == null) { stopSelf(); return }
        try {
            for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                if (manager.isProviderEnabled(provider)) manager.requestLocationUpdates(provider, 5_000L, 10f, this, Looper.getMainLooper())
            }
            listening = true
        } catch (_: SecurityException) {
            stopSelf()
        }
    }

    override fun onLocationChanged(location: Location) {
        val next = LivePosition("", location.latitude, location.longitude, location.accuracy,
            if (location.hasSpeed()) location.speed else null, if (location.hasBearing()) location.bearing else null, System.currentTimeMillis())
        if (mutual.isEmpty() || !worthSending(last, next)) return
        last = next
        val pairs = mutual
        scope.launch { CloudServices.of(this@LiveLocationService).live.publish(pairs, next) }
    }

    /** "Dừng" from the notice: withdraw every consent of mine (and my positions), then stop. */
    private fun stopAll() {
        scope.launch {
            val live = CloudServices.of(this@LiveLocationService).live
            val now = System.currentTimeMillis()
            live.consents().first().filter { it.mine(now) }.forEach { live.setConsent(it.pairId, it.friendUid, null) }
            stopSelf()
        }
    }

    override fun onDestroy() {
        (getSystemService(Context.LOCATION_SERVICE) as? LocationManager)?.removeUpdates(this)
        scope.cancel()
        super.onDestroy()
    }

    private fun notice(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager?.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.live_channel), NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, LiveLocationService::class.java).setAction(ACTION_STOP_ALL),
            PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.line_icon_locate_fixed)
            .setContentTitle(getString(R.string.live_notice_title))
            .setContentText(getString(R.string.live_notice_body))
            .setOngoing(true).setContentIntent(open)
            .addAction(0, getString(R.string.live_notice_stop), stop)
            .build()
    }

    companion object {
        /** How often the service looks whether the chosen time has run out. */
        private const val CHECK_MILLIS = 60_000L
        private const val CHANNEL = "live-location"
        private const val NOTICE_ID = 4207
        private const val ACTION_LINGER = "com.mori.memorymap.live.LINGER"
        private const val ACTION_STOP_ALL = "com.mori.memorymap.live.STOP_ALL"

        private fun prefs(context: Context) = context.getSharedPreferences("live-location", Context.MODE_PRIVATE)

        /** Remembers whether the user shares with anyone (so opening the app starts nothing otherwise). */
        fun setSharing(context: Context, on: Boolean) {
            prefs(context).edit().putBoolean("sharing", on).apply()
            if (on) onAppVisible(context)
        }

        /** The app came to the front and the user shares with someone: (re)start sending. */
        fun onAppVisible(context: Context) {
            if (!prefs(context).getBoolean("sharing", false)) return
            try { ContextCompat.startForegroundService(context, Intent(context, LiveLocationService::class.java)) } catch (_: Exception) { }
        }

        /** The app left the front: keep sending a little longer, then stop. */
        fun onAppHidden(context: Context) {
            if (!prefs(context).getBoolean("sharing", false)) return
            try { context.startService(Intent(context, LiveLocationService::class.java).setAction(ACTION_LINGER)) } catch (_: Exception) { }
        }
    }
}
