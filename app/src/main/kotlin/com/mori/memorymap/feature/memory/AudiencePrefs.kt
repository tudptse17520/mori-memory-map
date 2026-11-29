package com.mori.memorymap.feature.memory

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** "Ký ức mặc định" (Quyền riêng tư): who sees a new memory unless changed when creating it. "Chỉ mình tôi" by default. */
class AudiencePrefs private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("mori-audience", Context.MODE_PRIVATE)
    /**
     * "Nơi chụp với bạn bè" (owner 2026-11-17): memories shared by audience carry their exact point, so they show on
     * friends' main maps. Off by default: friends then get the place's name only.
     */
    private val place = MutableStateFlow(prefs.getBoolean("showPlace", false))
    val showPlace: StateFlow<Boolean> = place.asStateFlow()

    fun setShowPlace(on: Boolean) {
        prefs.edit().putBoolean("showPlace", on).apply()
        place.value = on
    }

    companion object {
        @Volatile private var instance: AudiencePrefs? = null
        fun of(context: Context): AudiencePrefs = instance ?: synchronized(this) {
            instance ?: AudiencePrefs(context.applicationContext).also { instance = it }
        }
    }
}
