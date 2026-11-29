package com.mori.memorymap.feature.cloud

import com.mori.memorymap.feature.memory.Memory

/** One step of a sync pass (UI16 C4, design.md §4). */
sealed interface SyncAction {
    val id: String

    /** The local version is newer, or the cloud has none: upload it. */
    data class Upload(val memory: CloudMemory) : SyncAction {
        override val id: String get() = memory.id
    }

    /** Deleted on this device after it was synced: delete the cloud copy. */
    data class DeleteRemote(override val id: String) : SyncAction

    /**
     * The cloud version is newer, or the memory was made on another device: apply it locally. [overwritten] is the
     * local version it replaces (kept in the conflict log first), null for a new memory.
     */
    data class ApplyLocal(val memory: CloudMemory, val overwritten: Memory?) : SyncAction {
        override val id: String get() = memory.id
    }
}

/**
 * The actions of one pass. [synced] is the ledger: id → the [CloudMemory.localUpdatedAt] last synced. Offline-first: a
 * cloud signal never deletes local data (a memory missing from the cloud is uploaded again); the newer
 * `localUpdatedAt` wins, equal versions need nothing.
 */
fun planSync(local: List<Memory>, remote: List<CloudMemory>, synced: Map<String, Long>): List<SyncAction> {
    val cloud = remote.associateBy { it.id }
    val here = local.associateBy { it.id }
    val actions = mutableListOf<SyncAction>()
    for (memory in local) {
        val other = cloud[memory.id]
        when {
            other == null -> actions += SyncAction.Upload(memory.toCloud())
            memory.localUpdatedAt > other.localUpdatedAt -> actions += SyncAction.Upload(memory.toCloud())
            other.localUpdatedAt > memory.localUpdatedAt -> actions += SyncAction.ApplyLocal(other, memory)
        }
    }
    for (other in remote) {
        if (other.id in here) continue
        actions += if (other.id in synced) SyncAction.DeleteRemote(other.id) else SyncAction.ApplyLocal(other, null)
    }
    return actions
}

/**
 * The ledger once every action of a pass over [local] succeeded: both sides then hold the same version of every local
 * memory and of every memory applied from the cloud; deleted ones are gone.
 */
fun ledgerAfter(local: List<Memory>, actions: List<SyncAction>): Map<String, Long> {
    val next = local.associate { it.id to it.localUpdatedAt }.toMutableMap()
    for (action in actions) {
        when (action) {
            is SyncAction.Upload -> next[action.id] = action.memory.localUpdatedAt
            is SyncAction.ApplyLocal -> next[action.id] = action.memory.localUpdatedAt
            is SyncAction.DeleteRemote -> next.remove(action.id)
        }
    }
    return next
}

/** Wait before the next attempt after [failures] failed attempts in a row: 5 s doubling, at most 15 min. */
fun retryDelayMillis(failures: Int): Long {
    if (failures <= 0) return 0
    val exponent = (failures - 1).coerceAtMost(20)
    return (FIRST_RETRY_MILLIS shl exponent).coerceAtMost(MAX_RETRY_MILLIS)
}

const val FIRST_RETRY_MILLIS = 5_000L
const val MAX_RETRY_MILLIS = 15 * 60_000L
