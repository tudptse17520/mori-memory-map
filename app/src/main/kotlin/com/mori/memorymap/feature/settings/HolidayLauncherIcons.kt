package com.mori.memorymap.feature.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** Stable aliases only; old explicit MainActivity shortcuts remain valid. Never disables the target activity. */
fun HolidayTheme.launcherAlias(): String = if (this == HolidayTheme.None) "MoriLauncher" else "MoriLauncher$name"

/** The Mori+ icon (owner request 2026-11-13). */
const val PLUS_LAUNCHER_ALIAS = "MoriLauncherPlus"

/** Every launcher alias in the manifest. */
val LAUNCHER_ALIASES: List<String> = HolidayTheme.entries.map { it.launcherAlias() } + PLUS_LAUNCHER_ALIAS

/** The icon to show: a holiday's on its day, else Mori+'s while it is on, else the ordinary one. Pure. */
fun launcherAliasFor(theme: HolidayTheme, plus: Boolean): String =
    if (theme == HolidayTheme.None && plus) PLUS_LAUNCHER_ALIAS else theme.launcherAlias()

interface LauncherAliasAccess {
    fun enabled(alias: String): Boolean
    fun enable(alias: String)
    fun disable(alias: String)
}

/** Enable first so even an interrupted update never leaves the app without a launchable icon. */
fun updateLauncherIcon(theme: HolidayTheme, access: LauncherAliasAccess, plus: Boolean = false): Boolean = try {
    val selected = launcherAliasFor(theme, plus)
    if (!access.enabled(selected)) access.enable(selected)
    for (alias in LAUNCHER_ALIASES) {
        if (alias != selected && access.enabled(alias)) access.disable(alias)
    }
    true
} catch (_: SecurityException) { false
} catch (_: IllegalArgumentException) { false }

class AndroidHolidayLauncherIcons(context: Context) {
    private val app = context.applicationContext
    private val pm = app.packageManager
    private fun component(alias: String): ComponentName {
        require(alias in LAUNCHER_ALIASES)
        return ComponentName(app.packageName, "com.mori.memorymap.$alias")
    }
    private fun enabled(alias: String): Boolean = when (pm.getComponentEnabledSetting(component(alias))) {
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> alias == HolidayTheme.None.launcherAlias()
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        else -> false
    }

    fun activeAliases(): List<String> = LAUNCHER_ALIASES.filter(::enabled)

    /** Shows the icon of [theme], or the Mori+ icon on an ordinary day while [plus] is on. */
    fun apply(theme: HolidayTheme, plus: Boolean = false): Boolean = try {
        val selected = launcherAliasFor(theme, plus)
        val aliases = LAUNCHER_ALIASES
        if (aliases.all { enabled(it) == (it == selected) }) true
        else if (Build.VERSION.SDK_INT >= 33) {
            // Atomic batch on newer Android. All components use the same DONT_KILL_APP flag as required by PM.
            pm.setComponentEnabledSettings(aliases.map {
                PackageManager.ComponentEnabledSetting(component(it), if (it == selected)
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP)
            })
            true
        } else updateLauncherIcon(theme, object : LauncherAliasAccess {
            override fun enabled(alias: String) = this@AndroidHolidayLauncherIcons.enabled(alias)
            override fun enable(alias: String) = pm.setComponentEnabledSetting(component(alias),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            override fun disable(alias: String) = pm.setComponentEnabledSetting(component(alias),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }, plus)
    } catch (_: SecurityException) { false
    } catch (_: IllegalArgumentException) { false }
}
