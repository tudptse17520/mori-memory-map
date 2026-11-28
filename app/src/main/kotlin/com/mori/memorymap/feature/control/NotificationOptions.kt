package com.mori.memorymap.feature.control

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class NotificationOptions(
    val banners: Boolean = true,
    val chat: Boolean = true,
    val reactions: Boolean = true,
    val photos: Boolean = true,
    val friends: Boolean = true,
    val news: Boolean = true,
    val previewOnLockScreen: Boolean = false,
)

internal class NotificationOptionsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("notification-options", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(NotificationOptions(
        banners = prefs.getBoolean("banners", true),
        chat = prefs.getBoolean("chat", true),
        reactions = prefs.getBoolean("reactions", true),
        photos = prefs.getBoolean("photos", true),
        friends = prefs.getBoolean("friends", true),
        news = prefs.getBoolean("news", true),
        previewOnLockScreen = prefs.getBoolean("lock-preview", false),
    ))
    val state = mutable.asStateFlow()

    @Synchronized
    fun change(edit: (NotificationOptions) -> NotificationOptions) {
        val options = edit(mutable.value)
        prefs.edit().putBoolean("banners", options.banners).putBoolean("chat", options.chat)
            .putBoolean("reactions", options.reactions).putBoolean("photos", options.photos)
            .putBoolean("friends", options.friends).putBoolean("news", options.news)
            .putBoolean("lock-preview", options.previewOnLockScreen).apply()
        mutable.value = options
        MoriPush.shown.value?.let {
            if (!options.banners || !options.allows(it.target?.kind)) MoriPush.dismiss(it.id)
        }
    }

    companion object {
        @Volatile private var instance: NotificationOptionsStore? = null
        fun of(context: Context): NotificationOptionsStore = instance ?: synchronized(this) {
            instance ?: NotificationOptionsStore(context.applicationContext).also { instance = it }
        }
    }
}
