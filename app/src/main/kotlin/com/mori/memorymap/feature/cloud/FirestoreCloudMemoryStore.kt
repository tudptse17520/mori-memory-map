package com.mori.memorymap.feature.cloud

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.Source
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * The one Firestore instance of the process, created on first use only (sync off and Friends unused: never), with a
 * memory-only cache: no cloud data is kept on disk by Firestore, the device store stays the only local copy.
 */
object MoriFirestore {
    @Volatile
    private var instance: FirebaseFirestore? = null

    fun get(): FirebaseFirestore = instance ?: synchronized(this) {
        instance ?: FirebaseFirestore.getInstance().also { firestore ->
            try {
                firestore.firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                    .build()
            } catch (_: IllegalStateException) {
                // Already in use with its settings (a second process start path): keep them.
            }
            instance = firestore
        }
    }

    /** Runs [block] against the server with a time limit; maps every failure to [CloudStoreException]. */
    suspend fun <T> call(timeoutMillis: Long = TIMEOUT_MILLIS, block: suspend () -> T): T = try {
        withTimeout(timeoutMillis) { block() }
    } catch (_: TimeoutCancellationException) {
        // Offline, Firestore keeps a write queued and never answers: treated as offline, retried later.
        throw CloudStoreException(CloudFailure.Offline)
    } catch (failure: FirebaseFirestoreException) {
        throw CloudStoreException(failureOf(failure.code))
    }

    fun failureOf(code: FirebaseFirestoreException.Code): CloudFailure = when (code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED, FirebaseFirestoreException.Code.UNAUTHENTICATED ->
            CloudFailure.PermissionDenied
        FirebaseFirestoreException.Code.UNAVAILABLE, FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
            CloudFailure.Offline
        else -> CloudFailure.Other
    }

    private const val TIMEOUT_MILLIS = 20_000L
}

/** [CloudMemoryStore] on Cloud Firestore: reads always from the server ([Source.SERVER]), never from a cache. */
class FirestoreCloudMemoryStore(private val firestore: () -> FirebaseFirestore = MoriFirestore::get) : CloudMemoryStore {
    private fun memories(uid: String) = firestore().collection("users").document(uid).collection("memories")

    override suspend fun list(uid: String): List<CloudMemory> = MoriFirestore.call {
        memories(uid).get(Source.SERVER).await().documents.mapNotNull { cloudMemoryOf(it.id, it.data.orEmpty()) }
    }

    override suspend fun put(uid: String, memory: CloudMemory) {
        MoriFirestore.call {
            memories(uid).document(memory.id).set(memory.toFields() + ("updatedAt" to FieldValue.serverTimestamp())).await()
        }
    }

    override suspend fun delete(uid: String, id: String) {
        MoriFirestore.call { memories(uid).document(id).delete().await() }
    }

    override suspend fun deleteAll(uid: String) {
        MoriFirestore.call {
            val ids = memories(uid).get(Source.SERVER).await().documents.map { it.id }
            for (chunk in ids.chunked(BATCH)) {
                val batch = firestore().batch()
                chunk.forEach { batch.delete(memories(uid).document(it)) }
                batch.commit().await()
            }
        }
    }

    private companion object {
        const val BATCH = 400
    }
}
