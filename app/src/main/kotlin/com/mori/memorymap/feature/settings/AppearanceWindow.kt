package com.mori.memorymap.feature.settings

import android.app.UiModeManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.mori.memorymap.designsystem.MoriPalette
import kotlinx.coroutines.launch

/** The platform night mode for [this] appearance (UiModeManager.MODE_NIGHT_*). Pure. */
internal fun Appearance.nightMode(): Int = when (this) {
    Appearance.System -> UiModeManager.MODE_NIGHT_AUTO
    Appearance.Light -> UiModeManager.MODE_NIGHT_NO
    Appearance.Dark -> UiModeManager.MODE_NIGHT_YES
}

/**
 * Applies the saved appearance to [activity] (UI20 4a): the palette every Mori token reads, the system bar icons, and
 * on API 31+ the app's own night mode, which the system keeps for the next cold start, so the starting window and
 * `values-night` follow the choice too (API 26–30 have no per-app night mode: their starting window follows the
 * system). The Activity declares `configChanges="uiMode"`, so neither a change here nor a system switch recreates it.
 */
internal class AppearanceWindow(private val activity: ComponentActivity, private val store: AppearanceStore) {
    /** The night mode last handed to the system: setting it again would only send another configuration change. */
    private var nightModeSet: Int? = null

    /** Before `setContent`: the first frame already has the right palette. */
    fun attach() {
        apply(activity.resources.configuration)
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.CREATED) { store.appearance.collect { apply() } }
        }
    }

    /** The system light/dark setting changed (or the night mode set here arrived). */
    fun onConfigurationChanged(configuration: Configuration) = apply(configuration)

    private fun apply(configuration: Configuration = activity.resources.configuration) {
        val appearance = store.appearance.value
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && nightModeSet != appearance.nightMode()) {
            activity.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(appearance.nightMode())
            nightModeSet = appearance.nightMode()
        }
        val systemDark = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val dark = appearance.isDark(systemDark)
        MoriPalette.dark = dark
        // No drawn bars (edge to edge); only the icon colour follows the palette. Set again after the current frame
        // too: on a uiMode change the window re-applies the theme's light-bar attributes after this callback.
        val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
            else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        activity.enableEdgeToEdge(bars, bars)
        activity.window.decorView.post { if (MoriPalette.dark == dark) activity.enableEdgeToEdge(bars, bars) }
    }
}
