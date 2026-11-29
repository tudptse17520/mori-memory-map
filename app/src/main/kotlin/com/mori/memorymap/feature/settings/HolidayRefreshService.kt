package com.mori.memorymap.feature.settings

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.*

/** Best effort while closed (Doze/OEM policy can delay jobs); foreground refresh is immediate. No network constraint. */
object HolidayBackgroundRefresh {
    const val JOB_ID = 2004
    fun schedule(context: Context): Boolean = try {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (scheduler.getPendingJob(JOB_ID) != null) true else scheduler.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(context, HolidayRefreshService::class.java))
                .setPersisted(true).setPeriodic(60 * 60_000L, 15 * 60_000L).build()) == JobScheduler.RESULT_SUCCESS
    } catch (_: SecurityException) { false
    } catch (_: IllegalArgumentException) { false }

    fun refresh(context: Context): Boolean = AndroidHolidayLauncherIcons(context).apply(
        HolidayThemeResolver(IcuLunarCalendarSource()).current(java.time.ZoneId.systemDefault(), java.util.Locale.getDefault()),
        com.mori.memorymap.feature.plus.MoriPlusStatus.of(context).active.value)
}

class HolidayRefreshService : JobService() {
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        job = work.launch {
            val success = HolidayBackgroundRefresh.refresh(applicationContext)
            withContext(Dispatchers.Main) { jobFinished(params, !success) }
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { job?.cancel(); return true }
    override fun onDestroy() { work.cancel(); super.onDestroy() }
}

class HolidayClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED)) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try { HolidayBackgroundRefresh.refresh(context.applicationContext); HolidayBackgroundRefresh.schedule(context) }
            finally { pending.finish() }
        }
    }
}
