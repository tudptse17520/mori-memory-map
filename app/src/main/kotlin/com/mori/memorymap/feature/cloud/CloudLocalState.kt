package com.mori.memorymap.feature.cloud

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryIndexCodec
import java.io.File
import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.ConcurrentHashMap

/**
 * What cloud sync keeps on the device, per account (`files/cloud/<uid>/`, app-private, excluded from backup like the
 * memories): whether the user turned sync on (off when absent: the default), whether the account ever used the cloud
 * (account deletion then cleans it), the ledger (id → last synced version) and the conflict log (local versions a
 * newer cloud version replaced, one line each). A read failure means "off" / "empty", never a guess.
 */
class CloudLocalState(
    private val root: File,
    /** Where the "used" mark is written (production: off the main thread; tests: in place). */
    private val background: Executor = Executor { it.run() },
) {
    /** Accounts already marked in this process: Friends calls [markUsed] on every read, and one write is enough. */
    private val marked: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private fun dir(uid: String): File {
        require(uid.matches(UID)) { "cloud: invalid account id" }
        return File(root, uid)
    }

    fun isEnabled(uid: String): Boolean = File(dir(uid), ENABLED).isFile

    /** Returns whether the choice was stored. Turning sync on also marks the account as having used the cloud. */
    fun setEnabled(uid: String, on: Boolean): Boolean = try {
        val folder = dir(uid).apply { mkdirs() }
        if (on) {
            File(folder, ENABLED).writeText("on")
            File(folder, USED).writeText("used")
        } else File(folder, ENABLED).delete() || !File(folder, ENABLED).exists()
        true
    } catch (_: IOException) {
        false
    }

    /** Friends also count as cloud use (invites, friendships, shares to clean on account deletion). */
    fun markUsed(uid: String) {
        val folder = dir(uid)
        if (!marked.add(uid)) return
        background.execute {
            try {
                File(folder.apply { mkdirs() }, USED).writeText("used")
            } catch (_: IOException) {
                marked.remove(uid) // not on disk: the next use tries again
            }
        }
    }

    fun wasUsed(uid: String): Boolean = uid in marked || File(dir(uid), USED).isFile

    fun ledger(uid: String): Map<String, Long> = try {
        File(dir(uid), LEDGER).takeIf { it.isFile }?.readLines().orEmpty().mapNotNull { line ->
            val (id, version) = line.split('\t').takeIf { it.size == 2 } ?: return@mapNotNull null
            version.toLongOrNull()?.let { id to it }
        }.toMap()
    } catch (_: IOException) {
        emptyMap()
    }

    fun saveLedger(uid: String, ledger: Map<String, Long>) {
        val folder = dir(uid).apply { mkdirs() }
        val part = File(folder, "$LEDGER.part")
        part.writeText(ledger.entries.joinToString("") { (id, version) -> "$id\t$version\n" })
        if (!part.renameTo(File(folder, LEDGER))) {
            File(folder, LEDGER).delete()
            part.renameTo(File(folder, LEDGER))
        }
    }

    /** Keeps [memory] (the local version) before the cloud version [replacedBy] overwrites it. */
    fun logConflict(uid: String, memory: Memory, replacedBy: Long, atMillis: Long) {
        File(dir(uid).apply { mkdirs() }, CONFLICTS)
            .appendText("$atMillis\t$replacedBy\t${MemoryIndexCodec.encode(listOf(memory))}\n")
    }

    fun conflicts(uid: String): List<String> = File(dir(uid), CONFLICTS).takeIf { it.isFile }?.readLines().orEmpty()

    /** After the account is deleted: nothing of it is kept here. */
    fun forget(uid: String) {
        dir(uid).deleteRecursively()
    }

    private companion object {
        val UID = Regex("[A-Za-z0-9_-]{1,128}")
        const val ENABLED = "sync-enabled"
        const val USED = "cloud-used"
        const val LEDGER = "ledger.tsv"
        const val CONFLICTS = "conflicts.jsonl"
    }
}
