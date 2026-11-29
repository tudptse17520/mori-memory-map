package com.mori.memorymap.feature.memory

import android.content.Context
import com.mori.memorymap.feature.gallery.stripGpsTags
import com.mori.memorymap.feature.plus.MoriPlusStatus
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Private memories, pending captures and place-name lookup for one account, with one writer per directory.
 */
class MemoryStores internal constructor(
    val memories: LocalMemoryRepository,
    val captures: CaptureStore,
    val placeNames: PlaceNamer,
    /** UI17 E2: the filter Memory Map, Timeline and Search share (memory only). */
    val filter: com.mori.memorymap.feature.map.SharedMemoryFilter = com.mori.memorymap.feature.map.SharedMemoryFilter(),
) {
    companion object {
        private val accounts = mutableMapOf<String?, MemoryStores>()

        fun initialize(context: Context) = synchronized(this) {
            legacyMemoryOwner(context.filesDir, MoriPlusStatus.signedInUid(context))
        }

        fun of(context: Context): MemoryStores = of(context, MoriPlusStatus.signedInUid(context))

        internal fun of(context: Context, uid: String?): MemoryStores = synchronized(this) {
            val account = uid?.takeIf(memoryAccountId::matches)
            accounts.getOrPut(account) {
                val app = context.applicationContext
                val legacy = account != null && initialize(app) == account
                create(app, account?.let { "account-$it" } ?: "signed-out", legacy)
            }
        }

        private fun create(app: Context, account: String, legacy: Boolean): MemoryStores {
            val captures = CaptureStore(File(app.cacheDir,
                if (legacy) "capture" else "memory-captures/$account"))
            // Imported photos lose their GPS tags once copied: the location is kept only if the user chose to (UI14 B6).
            val memories = LocalMemoryRepository(File(app.filesDir,
                if (legacy) "memories" else "memory-accounts/$account"), captures, sanitize = ::stripGpsTags)
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            scope.launch { memories.load() }
            // UI17 D: lookups only after the user's yes (asked once, changeable in Settings).
            val consent = FilePlaceNameConsentStore(File(app.filesDir, "place-name-consent"))
            val placeNames = PlaceNamer(memories, GeocoderPlaceNameSource(app), scope, store = consent).also { it.start() }
            return MemoryStores(memories, captures, placeNames)
        }
    }
}

private val memoryAccountId = Regex("[A-Za-z0-9_-]{1,128}")

internal fun legacyMemoryOwner(files: File, uid: String?): String? {
    val marker = File(files, "memory-legacy-owner")
    if (!marker.exists()) {
        val temporary = File(files, "memory-legacy-owner.part")
        try {
            temporary.writeText(uid?.takeIf(memoryAccountId::matches) ?: "-")
            Files.move(temporary.toPath(), marker.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (_: IOException) {
            temporary.delete()
        }
    }
    return marker.readOwner()
}

private fun File.readOwner(): String? = try {
    readText().takeIf(memoryAccountId::matches)
} catch (_: IOException) {
    null
}
