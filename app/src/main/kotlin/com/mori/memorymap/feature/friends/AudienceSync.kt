package com.mori.memorymap.feature.friends

import android.content.Context
import com.mori.memorymap.feature.cloud.CloudServices
import com.mori.memorymap.feature.memory.Audience
import com.mori.memorymap.feature.memory.MemoryStores
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException

/** One share the audience made: memory [memoryId] given to friend [friendUid] as share [shareId]. */
data class AudienceEntry(val memoryId: String, val friendUid: String, val shareId: String)

/** Only old automatic shares may be withdrawn. Creating a share requires the explicit send screen. */
internal fun legacySharesToWithdraw(memories: Map<String, Audience>, friends: List<Friend>, close: Set<String>,
    ledger: List<AudienceEntry>): List<AudienceEntry> {
    val accepted = friends.mapTo(hashSetOf()) { it.uid }
    return ledger.filter { entry ->
        when (memories[entry.memoryId]) {
            null, Audience.Private -> true
            Audience.CloseFriends -> entry.friendUid !in accepted || entry.friendUid !in close
            Audience.Friends -> entry.friendUid !in accepted
        }
    }
}

object AudienceSync {
    private val lock = Mutex()

    private fun ledgerFile(context: Context, uid: String) = File(context.filesDir, "audience/$uid.ledger")

    internal fun readLedger(file: File): List<AudienceEntry> = try {
        if (!file.isFile) emptyList() else file.readLines().mapNotNull { line ->
            val p = line.split('\t'); if (p.size == 3) AudienceEntry(p[0], p[1], p[2]) else null
        }
    } catch (_: IOException) { emptyList() }

    private fun writeLedger(file: File, entries: List<AudienceEntry>) {
        file.parentFile?.mkdirs()
        val part = File(file.parentFile, file.name + ".part")
        part.writeText(entries.joinToString("\n") { "${it.memoryId}\t${it.friendUid}\t${it.shareId}" })
        if (!part.renameTo(file)) { file.delete(); part.renameTo(file) }
    }

    /** Turning off location withdraws immutable legacy audience copies without recreating them. */
    suspend fun withdrawLegacyLocationShares(context: Context) {
        val app = context.applicationContext
        lock.withLock {
            val uid = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() ?: return@withLock
            val cloud = runCatching { CloudServices.of(app) }.getOrNull() ?: return@withLock
            val file = ledgerFile(app, uid)
            val ledger = readLedger(file).toMutableList()
            for (entry in ledger.toList()) {
                val r = cloud.friends.revoke(entry.shareId)
                if (r is FriendsResult.Ok || (r as? FriendsResult.Failed)?.failure == com.mori.memorymap.feature.cloud.CloudFailure.PermissionDenied)
                    ledger.remove(entry)
            }
            runCatching { writeLedger(file, ledger) }
        }

    }

    suspend fun reconcile(context: Context) = lock.withLock {
        val app = context.applicationContext
        val cloud = runCatching { CloudServices.of(app) }.getOrNull() ?: return@withLock
        val uid = cloud.uid() ?: return@withLock
        val repo = MemoryStores.of(app, uid).memories
        val list = withTimeoutOrNull(5_000) { repo.memories.filterNotNull().first() } ?: return@withLock
        val file = ledgerFile(app, uid)
        val ledger = readLedger(file).toMutableList()
        val wanted = list.associate { it.id to it.audience }
        // Nothing shared by audience and nothing to share: no network at all.
        if (ledger.isEmpty()) return@withLock
        val friends = (cloud.friends.overview() as? FriendsResult.Ok)?.value?.friends ?: return@withLock
        val close = if (wanted.values.any { it == Audience.CloseFriends })
            (cloud.safety.lists() as? FriendsResult.Ok)?.value?.close ?: return@withLock else emptySet()
        val withdrawn = legacySharesToWithdraw(wanted, friends, close, ledger)
        for (entry in withdrawn) {
            if (cloud.uid() != uid) return@withLock
            // Taken back, or already gone (revoked by hand: the rules then refuse to read it) counts as done; offline
            // or any other failure keeps the entry, so the next run tries again and nothing stays shared by mistake.
            val r = cloud.friends.revoke(entry.shareId)
            if (r is FriendsResult.Ok || (r as? FriendsResult.Failed)?.failure == com.mori.memorymap.feature.cloud.CloudFailure.PermissionDenied)
                ledger.remove(entry)
        }
        runCatching { writeLedger(file, ledger) }
    }
}
