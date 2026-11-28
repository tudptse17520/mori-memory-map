package com.mori.memorymap.feature.cloud

/** Why a cloud operation did not complete, as the UI tells it (UI16 C4). */
enum class CloudFailure {
    /** No network, the service unreachable or too slow: retried later, nothing is lost. */
    Offline,

    /** Refused by the security rules (for example rules not published yet) or a revoked session. */
    PermissionDenied,

    /** Anything else (including a local write that failed). */
    Other,
}

class CloudStoreException(val failure: CloudFailure) : Exception()

/**
 * The user's memory metadata in the cloud (UI16 C3, `users/{uid}/memories`). Production: [FirestoreCloudMemoryStore];
 * tests: a fake. Every call completes only after the server answered and fails with [CloudStoreException].
 */
interface CloudMemoryStore {
    suspend fun list(uid: String): List<CloudMemory>

    suspend fun put(uid: String, memory: CloudMemory)

    suspend fun delete(uid: String, id: String)

    /** Account deletion (UI16 D2): every memory document of [uid]. */
    suspend fun deleteAll(uid: String)
}
