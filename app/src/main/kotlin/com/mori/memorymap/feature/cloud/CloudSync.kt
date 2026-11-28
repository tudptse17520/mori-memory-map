package com.mori.memorymap.feature.cloud

import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.memory.MemoryRepository
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the Settings row and the sync screen say (UI16 C4: honest, never "synced" before the server answered). */
@Immutable
sealed interface SyncStatus {
    /** Off (the default), or no session. */
    data object Off : SyncStatus

    data object Syncing : SyncStatus

    /** Every memory agreed with the cloud at [atMillis]. */
    data class Synced(val atMillis: Long) : SyncStatus

    /** The last attempt failed; the next one runs after [retryInMillis]. Local data is untouched. */
    data class Waiting(val failure: CloudFailure, val retryInMillis: Long) : SyncStatus
}

/**
 * Opt-in, offline-first memory sync (UI16 C3/C4, design.md §4). The device store stays the source of truth; a pass
 * reads the user's cloud metadata once, plans with [planSync], applies newer cloud versions locally (logging what they
 * replace), uploads and deletes, then saves the ledger. Off or signed out: [store] is never created, so no Firestore
 * request is made at all. Failures (offline, refused) set [SyncStatus.Waiting] and retry with [retryDelayMillis];
 * nothing local is deleted and nothing is thrown to the UI.
 */
class CloudSync(
    private val repository: MemoryRepository,
    store: () -> CloudMemoryStore,
    private val local: CloudLocalState,
    private val uid: () -> String?,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    private val accountRepository: ((String) -> MemoryRepository)? = null,
    private val accountChanges: Flow<String?>? = null,
) : CloudSyncControl {
    private val cloud by lazy(store)
    private val mutable = MutableStateFlow<SyncStatus>(SyncStatus.Off)
    override val status: StateFlow<SyncStatus> = mutable.asStateFlow()
    private val trigger = Channel<Unit>(Channel.CONFLATED)
    private val pass = Mutex()
    private var started = false

    /** Whether the signed-in account turned sync on (false without a session). */
    override fun isEnabled(): Boolean = uid()?.let(local::isEnabled) == true

    /** Turns sync on or off for the signed-in account; refused (false) without a session or when it cannot be stored. */
    override fun setEnabled(on: Boolean): Boolean {
        val account = uid() ?: return false
        if (!local.setEnabled(account, on)) return false
        if (!on) mutable.value = SyncStatus.Off
        trigger.trySend(Unit)
        return true
    }

    /** Ask for a pass (sign-in, sign-out, app start); does nothing while off. */
    fun poke() {
        trigger.trySend(Unit)
    }

    /** Starts following the memories; each change, toggle or retry runs one pass at a time. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            val changes = accountChanges
            if (changes == null) watch(repository)
            else changes.collectLatest { account ->
                mutable.value = SyncStatus.Off
                poke()
                if (account != null) watch(accountRepository?.invoke(account) ?: repository)
            }
        }
        scope.launch {
            var failures = 0
            while (true) {
                trigger.receive()
                if (!isEnabled()) {
                    failures = 0
                    mutable.value = SyncStatus.Off
                    continue
                }
                val failure = syncOnce()
                if (failure == null) {
                    failures = 0
                } else {
                    failures++
                    val wait = retryDelayMillis(failures)
                    mutable.value = SyncStatus.Waiting(failure, wait)
                    sleep(wait)
                    trigger.trySend(Unit)
                }
            }
        }
    }

    private suspend fun watch(memories: MemoryRepository) {
        memories.memories.filterNotNull().collect { if (isEnabled()) poke() }
    }

    /** One pass; returns the failure, or null when it completed (or was skipped because sync is off). */
    /** The pass stops: the account changed under it; nothing more is applied or sent (the next pass starts afresh). */
    private fun switched(): CloudFailure? {
        mutable.value = SyncStatus.Off
        return null
    }

    suspend fun syncOnce(): CloudFailure? = pass.withLock {
        val account = uid()
        if (account == null || !local.isEnabled(account)) {
            mutable.value = SyncStatus.Off
            return@withLock null
        }
        val selectedRepository = accountRepository?.invoke(account) ?: repository
        val memories = selectedRepository.memories.value ?: return@withLock null // not loaded (or unreadable): never plan
        mutable.value = SyncStatus.Syncing
        try {
            val remote = cloud.list(account)
            // The account may have changed while the cloud answered (audit B1, 2026-11-18): A's memories must never
            // reach the device, or B's cloud, in B's session. Every step that writes checks the account again.
            if (uid() != account) return@withLock switched()
            val actions = planSync(memories, remote, local.ledger(account))
            val applied = actions.filterIsInstance<SyncAction.ApplyLocal>()
            if (applied.isNotEmpty()) {
                for (action in applied) {
                    action.overwritten?.let { local.logConflict(account, it, action.memory.localUpdatedAt, clock()) }
                }
                if (uid() != account) return@withLock switched()
                if (!selectedRepository.applyRemote(applied.map { it.memory.toLocal(it.overwritten) })) {
                    throw CloudStoreException(CloudFailure.Other)
                }
            }
            for (action in actions) {
                if (uid() != account) return@withLock switched()
                when (action) {
                    is SyncAction.Upload -> cloud.put(account, action.memory)
                    is SyncAction.DeleteRemote -> cloud.delete(account, action.id)
                    is SyncAction.ApplyLocal -> Unit
                }
            }
            if (uid() != account) return@withLock switched()
            local.saveLedger(account, ledgerAfter(memories, actions))
            mutable.value = SyncStatus.Synced(clock())
            null
        } catch (failure: CloudStoreException) {
            if (uid() != account) return@withLock switched()
            mutable.value = SyncStatus.Waiting(failure.failure, 0)
            failure.failure
        } catch (_: IOException) {
            if (uid() != account) return@withLock switched()
            mutable.value = SyncStatus.Waiting(CloudFailure.Other, 0)
            CloudFailure.Other
        }
    }
}
