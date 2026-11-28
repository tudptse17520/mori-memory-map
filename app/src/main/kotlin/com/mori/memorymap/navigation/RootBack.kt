package com.mori.memorymap.navigation

import android.content.Context
import java.io.File
import java.io.IOException

/**
 * After the user signs out (owner request 2026-11-04): only the sign-in screens are reachable until they sign in or
 * register again, also after the app is closed and reopened. A file flag in the app's private storage (no account
 * data in it). Memories saved on this device are not touched. A guest who never signed in is never locked.
 */
class SignOutLock(private val file: File) {
    @Volatile
    var locked: Boolean = file.exists()
        private set

    fun lock() {
        locked = true
        try {
            file.parentFile?.mkdirs()
            file.writeText("1")
        } catch (_: IOException) {
            // Kept in memory for this run; the next start falls back to the normal entry.
        }
    }

    fun unlock() {
        locked = false
        file.delete()
    }

    companion object {
        @Volatile
        private var instance: SignOutLock? = null

        fun of(context: Context): SignOutLock = instance ?: synchronized(this) {
            instance ?: SignOutLock(File(context.applicationContext.filesDir, "signed-out-lock")).also { instance = it }
        }
    }
}

/** The routes a signed-out (locked) user may see: sign in, register, password reset, and the splash that leads there. */
internal val SIGNED_OUT_ROUTES = AppRoute.entries.filterNot { it.requiresSession }.toSet()

/** What Back does on the only screen left on the stack. */
enum class RootBackAction { None, Hint, AskExit }

/** Second Back within this time after the hint on the Memory Map asks to leave. */
const val EXIT_HINT_MILLIS = 2_000L

/**
 * Owner request 2026-11-04: inside the app Back goes back screen by screen; on the Memory Map the first Back shows a hint
 * and a second one within [EXIT_HINT_MILLIS] asks "Thoát Mori?"; on Login (where sign-out leads) one Back asks at once.
 * Deeper screens ([stackSize] > 1) pop as before; other roots keep the system behaviour. Pure.
 */
fun rootBackAction(route: AppRoute, stackSize: Int, hintAtMillis: Long?, nowMillis: Long): RootBackAction = when {
    stackSize > 1 -> RootBackAction.None
    route == AppRoute.Login -> RootBackAction.AskExit
    route == AppRoute.MemoryMap ->
        if (hintAtMillis != null && nowMillis - hintAtMillis in 0..EXIT_HINT_MILLIS) RootBackAction.AskExit
        else RootBackAction.Hint
    else -> RootBackAction.None
}
