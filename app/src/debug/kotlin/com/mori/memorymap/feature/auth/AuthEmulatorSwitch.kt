package com.mori.memorymap.feature.auth

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import java.io.File

/**
 * Debug-only (UI08 B1): points Firebase Authentication at the local Auth Emulator, so sign-in flows can be tested with
 * synthetic accounts that live only in the emulator's memory, never in the owner's Firebase project.
 *
 * Off by default. On only while the AVD has the system property `debug.mori.auth_emulator=1`
 * (`adb shell setprop debug.mori.auth_emulator 1`); a property survives process death and restoration, unlike an
 * Intent extra, and is gone after the emulator reboots. A ContentProvider runs once per process after Firebase's own
 * provider (initOrder 100 > 50) and before any Activity, i.e. before the app first uses FirebaseAuth.
 * 10.0.2.2 is the AVD's address of the host computer; cleartext to it only is allowed by the debug network config.
 *
 * On a phone (UI14 C1; owner rule: tests run on the Samsung, no AVD): a file `files/debug-auth-emulator` in Mori's own
 * storage containing `localhost` points it at 127.0.0.1:9099, which `adb reverse tcp:9099 tcp:9099` forwards to the
 * computer. Only Mori or `adb shell run-as` on this debuggable build can write that file; no system setting changes.
 * Switching between emulator and real project keeps Firebase's stored user: clear the app data when switching.
 */
class AuthEmulatorSwitch : ContentProvider() {
    override fun onCreate(): Boolean {
        val onPhone = context?.let { File(it.filesDir, FILE) }
            ?.let { file -> try { file.isFile && file.readText().trim() == "localhost" } catch (_: Exception) { false } } == true
        val host = when {
            onPhone -> LOOPBACK
            systemProperty(PROPERTY) == "1" -> HOST
            else -> null
        }
        val isolated = context?.let(com.mori.memorymap.feature.qa.QaFirebaseApps::isolated) == true
        if (isolated) {
            com.mori.memorymap.navigation.BackendIsolationGuard.ownerEntryBlocked = true
            if (host != null) com.mori.memorymap.feature.qa.QaFirebaseApps.app(checkNotNull(context), "ui20-anchor")
        }
        else if (host != null) FirebaseAuth.getInstance().useEmulator(host, PORT)
        // UI14 E: phone runs wait for this line in Mori's own log before any account step, so a missing switch file
        // stops the run instead of reaching the real project.
        Log.i(TAG, if (host != null) "auth emulator $host:$PORT" + (if (isolated) " isolated QA app" else "") else "auth emulator off")
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?,
        sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    private companion object {
        const val PROPERTY = "debug.mori.auth_emulator"
        const val HOST = "10.0.2.2"
        const val LOOPBACK = "127.0.0.1"
        const val FILE = "debug-auth-emulator"
        const val PORT = 9099
        const val TAG = "MoriAuthEmulator"

        /** `getprop` instead of the hidden SystemProperties API; any failure means "off". */
        fun systemProperty(name: String): String = try {
            Runtime.getRuntime().exec(arrayOf("getprop", name)).inputStream.bufferedReader().use { it.readText().trim() }
        } catch (_: Exception) {
            ""
        }
    }
}
