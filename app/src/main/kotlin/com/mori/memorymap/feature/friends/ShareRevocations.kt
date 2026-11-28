package com.mori.memorymap.feature.friends

import com.mori.memorymap.feature.cloud.retryDelayMillis
import java.io.File
import java.io.IOException
import kotlinx.coroutines.delay

/**
 * Shares to revoke because their memory was deleted on this device (UI17 C). Kept in a file (survives restarts and
 * offline periods), processed with the signed-in account when it ever used Friends ([canUse]); an id leaves the list
 * only after the server confirmed the revocation. Shares sent before UI17 carry no memory id and cannot be found this
 * way (they can still be revoked one by one in Bạn bè).
 */
class ShareRevocations(
    private val file: File,
    private val friends: FriendsRepository,
    private val canUse: () -> Boolean,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    @Synchronized
    fun add(memoryId: String) {
        if (!memoryId.matches(ID) || memoryId in pending()) return
        try {
            file.parentFile?.mkdirs()
            file.appendText("$memoryId\n")
        } catch (_: IOException) {
        }
    }

    @Synchronized
    fun pending(): List<String> = try {
        file.takeIf { it.isFile }?.readLines().orEmpty().filter { it.matches(ID) }.distinct()
    } catch (_: IOException) {
        emptyList()
    }

    @Synchronized
    private fun remove(memoryId: String) {
        val left = pending() - memoryId
        try {
            if (left.isEmpty()) file.delete() else file.writeText(left.joinToString("") { "$it\n" })
        } catch (_: IOException) {
        }
    }

    /** One pass over the list; returns how many ids were done. Stops at the first failure (tried again later). */
    suspend fun processOnce(): Int {
        if (!canUse()) return 0
        var done = 0
        for (id in pending()) {
            when (friends.revokeSharesOf(id)) {
                is FriendsResult.Ok -> { remove(id); done++ }
                is FriendsResult.Failed -> return done
            }
        }
        return done
    }

    /** Passes until the list is empty, waiting [retryDelayMillis] between failed passes; at most [attempts] passes. */
    suspend fun process(attempts: Int = 6) {
        var failures = 0
        while (pending().isNotEmpty() && canUse() && failures < attempts) {
            val before = pending().size
            processOnce()
            if (pending().isEmpty()) return
            if (pending().size >= before) {
                failures++
                sleep(retryDelayMillis(failures))
            }
        }
    }

    private companion object {
        val ID = Regex("[A-Za-z0-9_-]{1,64}")
    }
}
