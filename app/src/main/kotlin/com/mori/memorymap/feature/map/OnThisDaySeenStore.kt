package com.mori.memorymap.feature.map

import android.content.Context
import java.time.LocalDate

/** "Ngày này năm xưa" shown once a day: the last day it was seen, on this device only. */
class PreferencesOnThisDaySeen(context: Context) : OnThisDaySeen {
    private val prefs = context.applicationContext.getSharedPreferences("mori_on_this_day", Context.MODE_PRIVATE)

    override fun isSeen(day: LocalDate): Boolean = prefs.getString(KEY, null) == day.toString()

    override fun markSeen(day: LocalDate) {
        prefs.edit().putString(KEY, day.toString()).apply()
    }

    private companion object {
        const val KEY = "seen"
    }
}
