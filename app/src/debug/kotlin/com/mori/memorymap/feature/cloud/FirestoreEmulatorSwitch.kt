package com.mori.memorymap.feature.cloud

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File

/**
 * Debug-only (UI16 C2): points Cloud Firestore at the local Firestore Emulator, like [com.mori.memorymap.feature.auth.
 * AuthEmulatorSwitch] does for Authentication. On only while Mori's own storage has `files/debug-firestore-emulator`
 * containing `localhost` (written with `adb shell run-as` on this debuggable build; no system setting changes);
 * `adb reverse tcp:8080 tcp:8080` forwards 127.0.0.1:8080 to the computer. Cleartext to the loopback is already allowed
 * by the debug network config (UI14 C1).
 *
 * Runs once per process after Firebase's own provider and before any Activity. When the file is there it creates the
 * Firestore instance only to call useEmulator (no request is made until the app reads or writes); without it Firestore
 * is not touched here. UI16 phone runs wait for this line in Mori's own log, as well as the Auth one, before any account
 * or data step.
 */
class FirestoreEmulatorSwitch : ContentProvider() {
    override fun onCreate(): Boolean {
        val on = context?.let { File(it.filesDir, FILE) }
            ?.let { file -> try { file.isFile && file.readText().trim() == "localhost" } catch (_: Exception) { false } } == true
        val isolated = context?.let(com.mori.memorymap.feature.qa.QaFirebaseApps::isolated) == true
        if (isolated) {
            com.mori.memorymap.navigation.BackendIsolationGuard.ownerEntryBlocked = true
            if (on) com.mori.memorymap.feature.qa.QaFirebaseApps.app(checkNotNull(context), "ui20-anchor")
        }
        else if (on) FirebaseFirestore.getInstance().useEmulator(LOOPBACK, PORT)
        Log.i(TAG, if (on) "firestore emulator $LOOPBACK:$PORT" + (if (isolated) " isolated QA app" else "") else "firestore emulator off")
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?,
        sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    private companion object {
        const val LOOPBACK = "127.0.0.1"
        const val FILE = "debug-firestore-emulator"
        const val PORT = 8080
        const val TAG = "MoriFirestoreEmulator"
    }
}
