package com.mori.memorymap.feature.control

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

internal val dailyReminderTime: LocalTime = LocalTime.of(20, 0)

internal fun nextDailyReminderAt(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
    val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
    val todayAtEight = now.toLocalDate().atTime(dailyReminderTime).atZone(zone)
    val target = if (todayAtEight.isAfter(now)) todayAtEight else
        now.toLocalDate().plusDays(1).atTime(dailyReminderTime).atZone(zone)
    return target.toInstant().toEpochMilli()
}

internal fun isDailyReminderTime(nowMillis: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Boolean =
    Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalTime() >= dailyReminderTime

/** Resume checks may fill a missing schedule without replacing an alarm Android is about to deliver. */
internal fun scheduleDailyReminder(context: Context, request: Int, receiver: Class<out BroadcastReceiver>,
    enabled: Boolean, onlyIfMissing: Boolean) {
    val app = context.applicationContext
    val alarms = app.getSystemService(AlarmManager::class.java) ?: return
    val intent = Intent(app, receiver)
    val existing = PendingIntent.getBroadcast(app, request, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
    if (!enabled) {
        if (existing != null) {
            alarms.cancel(existing)
            existing.cancel()
        }
        return
    }
    if (onlyIfMissing && existing != null) return
    val pending = existing ?: PendingIntent.getBroadcast(app, request, intent, PendingIntent.FLAG_IMMUTABLE)
    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextDailyReminderAt(System.currentTimeMillis()), pending)
}
