package com.mori.memorymap.feature.plus.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.View
import android.widget.RemoteViews
import com.mori.memorymap.R
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryStores
import com.mori.memorymap.feature.memory.awake
import com.mori.memorymap.feature.streak.StreakData
import com.mori.memorymap.feature.streak.StreakDayStore
import com.mori.memorymap.feature.streak.photoStreakSummary
import com.mori.memorymap.feature.streak.streakDay
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the widget shows today: a memory, and why. */
sealed interface WidgetPick {
    val memory: Memory

    /** A memory made on this day [years] years ago. */
    data class OnThisDay(override val memory: Memory, val years: Int) : WidgetPick

    /** Today's memory, chosen by the day so it stays the same all day. */
    data class Daily(override val memory: Memory) : WidgetPick
}

/**
 * "Widget ký ức" (Mori+, owner request 2026-11-13): this day in an earlier year first (nearest year), else a memory
 * chosen by the date from the awake ones (sleeping capsules never show). Pure.
 */
fun widgetPick(memories: List<Memory>, today: LocalDate, zone: ZoneId): WidgetPick? {
    val pool = memories.awake()
    if (pool.isEmpty()) return null
    val earlier = pool.mapNotNull { m ->
        val day = Instant.ofEpochMilli(m.createdAtMillis).atZone(zone).toLocalDate()
        val years = today.year - day.year
        if (years >= 1 && day.monthValue == today.monthValue && day.dayOfMonth == today.dayOfMonth) m to years else null
    }.minWithOrNull(compareBy<Pair<Memory, Int>> { it.second }.thenByDescending { it.first.createdAtMillis })
    if (earlier != null) return WidgetPick.OnThisDay(earlier.first, earlier.second)
    // The same memory all day: the list in a fixed order, indexed by the day.
    val ordered = pool.sortedBy { it.id }
    val index = Math.floorMod(today.toEpochDay() * 2_654_435_761L, ordered.size.toLong()).toInt()
    return WidgetPick.Daily(ordered[index])
}

/**
 * The home-screen widget: today's memory as a photo filling the card, a soft shade below with why it was chosen, the
 * day and the place, and the photo streak's flame. Built on the platform's app-widget API (no library). Updates every
 * few hours and when the app goes to the background; touching it opens Mori.
 */
class MemoryWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        work.launch {
            try {
                val views = MemoryWidget.build(context.applicationContext)
                ids.forEach { manager.updateAppWidget(it, views) }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val work = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

object MemoryWidget {
    /** Refreshes every Mori widget on the home screen (nothing happens when there is none). */
    fun refresh(context: Context) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app) ?: return
        val ids = runCatching { manager.getAppWidgetIds(ComponentName(app, MemoryWidgetProvider::class.java)) }.getOrNull()
        if (ids == null || ids.isEmpty()) return
        app.sendBroadcast(Intent(app, MemoryWidgetProvider::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
    }

    /** The widget's views for today, read from the device's own memories and streak (call off the main thread). */
    suspend fun build(context: Context, zone: ZoneId = ZoneId.systemDefault()): RemoteViews {
        val stores = MemoryStores.of(context)
        if (stores.memories.memories.value == null) stores.memories.load()
        val memories = stores.memories.memories.value.orEmpty()
        val streak = StreakDayStore.of(context).let { store ->
            store.load()
            // The log is read on another thread: wait a moment for it, else show no flame.
            val data = kotlinx.coroutines.withTimeoutOrNull(1_500) { store.flow.first { it !is StreakData.Loading } }
            (data as? StreakData.Ready)?.let { photoStreakSummary(it.days.keys, streakDay(System.currentTimeMillis())).current } ?: 0
        }
        val pick = widgetPick(memories, LocalDate.now(zone), zone)
        return views(context, pick, pick?.let { stores.memories.photo(it.memory) }?.let { photoFor(it) }, streak)
    }

    /** The views for [pick] and its [photo]; also used by the debug probe to show the widget on made-up memories. */
    fun views(context: Context, pick: WidgetPick?, photo: Bitmap?, streak: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_memory)
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
            views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 0, launch,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        if (pick == null) {
            views.setViewVisibility(R.id.widget_photo, View.GONE)
            views.setViewVisibility(R.id.widget_shade, View.GONE)
            views.setTextViewText(R.id.widget_label, context.getString(R.string.widget_empty_title))
            views.setTextViewText(R.id.widget_line, context.getString(R.string.widget_empty_line))
        } else {
            if (photo != null) {
                views.setImageViewBitmap(R.id.widget_photo, photo)
                views.setViewVisibility(R.id.widget_photo, View.VISIBLE)
            }
            views.setViewVisibility(R.id.widget_shade, View.VISIBLE)
            views.setTextViewText(R.id.widget_label, when (pick) {
                is WidgetPick.OnThisDay -> context.resources.getQuantityString(R.plurals.widget_years_ago, pick.years, pick.years)
                is WidgetPick.Daily -> context.getString(R.string.widget_today)
            })
            val day = com.mori.memorymap.feature.memory.formatTimelineDay(pick.memory.createdAtMillis)
            val year = Instant.ofEpochMilli(pick.memory.createdAtMillis).atZone(ZoneId.systemDefault()).year
            val place = pick.memory.placeName?.split(',')?.firstOrNull()?.trim() ?: pick.memory.title
            views.setTextViewText(R.id.widget_line, listOfNotNull("$day, $year", place).joinToString(" · "))
        }
        if (streak > 0) {
            views.setViewVisibility(R.id.widget_streak, View.VISIBLE)
            views.setTextViewText(R.id.widget_streak_count, streak.toString())
        } else views.setViewVisibility(R.id.widget_streak, View.GONE)
        return views
    }

    /** The photo at most [px] on its longest side (widget bitmaps travel to the launcher, so they stay small). */
    fun photoFor(file: File, px: Int = 560): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val scale = px.toFloat() / max(bitmap.width, bitmap.height)
        return if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true) else bitmap
    }
}
