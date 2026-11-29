package com.mori.memorymap.feature.qa

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.mori.memorymap.navigation.BackendIsolationGuard
import java.io.File

/** Separate SDK persistence keys, sessions and in-memory clients. Never signs in/out of the owner's default app. */
object QaFirebaseApps {
    const val MARKER = "debug-ui20-isolated"
    const val PROJECT = "demo-mori"
    fun isolated(context: Context): Boolean = runCatching {
        val owner = if (context is QaFileContext) context.baseContext else context
        File(owner.filesDir, MARKER).readText().trim() == "isolated"
    }.getOrDefault(false)

    @Synchronized fun app(context: Context, name: String): FirebaseApp {
        require(name in setOf("ui20-anchor", "ui20-person-a", "ui20-person-b"))
        check(isolated(context))
        BackendIsolationGuard.ownerEntryBlocked = true
        FirebaseApp.getApps(context).firstOrNull { it.name == name }?.let { return it }
        val options = FirebaseOptions.Builder(FirebaseApp.getInstance().options).setProjectId(PROJECT).build()
        // Firebase registers Application lifecycle callbacks. Its SDK needs the real Application; named app
        // persistence keys still isolate these sessions from the owner's DEFAULT session.
        val owner = if (context is QaFileContext) context.baseContext else context
        val app = FirebaseApp.initializeApp(owner.applicationContext, options, name)
        FirebaseAuth.getInstance(app).useEmulator("127.0.0.1", 9099)
        FirebaseFirestore.getInstance(app).also { db ->
            db.firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build()
            db.useEmulator("127.0.0.1", 8080)
        }
        return app
    }
}
