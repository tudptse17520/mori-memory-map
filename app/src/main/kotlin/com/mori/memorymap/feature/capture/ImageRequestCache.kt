package com.mori.memorymap.feature.capture

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Bounded decoded-image LRU. Live readers share work; unused requests are cancelled when the last reader leaves. */
internal class ImageRequestCache<K : Any, V : Any>(
    private val budget: Int,
    private val weight: (V) -> Int,
    private val scope: CoroutineScope,
) {
    private val lock = Any()
    private val values = LinkedHashMap<K, V>(16, .75f, true)
    private class Request<V>(val work: Deferred<V?>, var readers: Int = 0)
    private val requests = mutableMapOf<K, Request<V>>()
    private var size = 0

    fun peek(key: K): V? = synchronized(lock) { values[key] }

    suspend fun load(key: K, decode: suspend () -> V?): V? {
        val request = synchronized(lock) {
            values[key]?.let { return it }
            (requests[key] ?: run {
                lateinit var pending: Request<V>
                val work = scope.async(start = CoroutineStart.LAZY) {
                    try {
                        decode()?.also { value ->
                            currentCoroutineContext().ensureActive()
                            synchronized(lock) {
                                val cost = weight(value).coerceAtLeast(1)
                                if (cost <= budget) {
                                    values.put(key, value)?.let { size -= weight(it).coerceAtLeast(1) }
                                    size += cost
                                    val iterator = values.entries.iterator()
                                    while (size > budget && iterator.hasNext()) {
                                        size -= weight(iterator.next().value).coerceAtLeast(1)
                                        iterator.remove()
                                    }
                                }
                            }
                        }
                    } finally { synchronized(lock) { if (requests[key] === pending) requests.remove(key) } }
                }
                pending = Request(work)
                requests[key] = pending
                pending
            }).also { it.readers++ }
        }
        try {
            request.work.start()
            return request.work.await()
        } finally { synchronized(lock) {
            request.readers--
            if (request.readers == 0 && !request.work.isCompleted) {
                if (requests[key] === request) requests.remove(key)
                request.work.cancel()
            }
        } }
    }

    fun clear() = synchronized(lock) { values.clear(); size = 0 }
}

/** Preserves the existing power-of-two decode quality, including the longest edge at least target pixels. */
internal fun thumbnailSampleSize(width: Int, height: Int, targetPx: Int): Int {
    val edge = maxOf(width, height)
    val target = targetPx.coerceAtLeast(1)
    var sample = 1
    while (sample <= Int.MAX_VALUE / 2 && edge / (sample * 2) >= target) sample *= 2
    return sample
}
