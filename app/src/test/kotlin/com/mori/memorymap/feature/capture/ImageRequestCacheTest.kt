package com.mori.memorymap.feature.capture

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ImageRequestCacheTest {
    @Test fun scrollBackUsesTheDecodedImageAndEvictsLeastRecentlyUsedByBytes() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val cache = ImageRequestCache<String, String>(6, String::length, scope)
            var decodes = 0
            suspend fun load(key: String, content: String) = cache.load(key) { decodes++; content }
            assertEquals("aa", load("a", "aa"))
            load("b", "bbb")
            assertEquals("aa", load("a", "must not decode again"))
            load("c", "cc")
            assertEquals(3, decodes)
            assertNull(cache.peek("b"))
            assertEquals("aa", cache.peek("a")); assertEquals("cc", cache.peek("c"))
        } finally { scope.cancel() }
    }

    @Test fun concurrentGridAndCardRequestsShareDecodeEvenIfOneCellLeavesComposition() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val cache = ImageRequestCache<String, String>(16, String::length, scope)
            val finish = CompletableDeferred<String>()
            var decodes = 0
            val first = async(start = CoroutineStart.UNDISPATCHED) { cache.load("same") { decodes++; finish.await() } }
            val second = async(start = CoroutineStart.UNDISPATCHED) { cache.load("same") { error("duplicate decode") } }
            first.cancelAndJoin()
            finish.complete("photo")
            assertEquals("photo", second.await()); assertEquals(1, decodes)
            assertEquals("photo", cache.peek("same"))
        } finally { scope.cancel() }
    }

    @Test fun missingPhotosCanBeRetriedAndOversizedImagesNeverDisplaceTheCache() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val cache = ImageRequestCache<String, String>(4, String::length, scope)
            assertNull(cache.load("lost") { null })
            assertEquals("ok", cache.load("lost") { "ok" })
            assertEquals("large image", cache.load("big") { "large image" })
            assertNull(cache.peek("big")); assertEquals("ok", cache.peek("lost"))
            cache.clear(); assertNull(cache.peek("lost"))
        } finally { scope.cancel() }
    }

    @Test fun failedDecodeDoesNotLeaveAStuckRequestThatPreventsRetry() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val cache = ImageRequestCache<String, String>(32, String::length, scope)
            try {
                cache.load("photo") { throw java.io.IOException("unreadable") }
                fail("decode failure must reach the waiting loader")
            } catch (_: java.io.IOException) { }
            assertEquals("restored", cache.load("photo") { "restored" })
        } finally { scope.cancel() }
    }

    @Test fun aRequestWithNoRemainingReadersStopsWorkInsteadOfDecodingTheWholeFlingBacklog() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val cache = ImageRequestCache<String, String>(16, String::length, scope)
            val started = CompletableDeferred<Unit>()
            val cancelled = CompletableDeferred<Unit>()
            val waiting = async(start = CoroutineStart.UNDISPATCHED) { cache.load("offscreen") {
                started.complete(Unit)
                try { awaitCancellation() } finally { cancelled.complete(Unit) }
            } }
            started.await(); waiting.cancelAndJoin(); cancelled.await()
            assertNull(cache.peek("offscreen"))
            assertEquals("visible again", cache.load("offscreen") { "visible again" })
        } finally { scope.cancel() }
    }

    @Test fun samplingKeepsExistingQualityAndBoundsVeryLargeImages() {
        assertEquals(2, thumbnailSampleSize(2160, 2880, 1080))
        assertEquals(2, thumbnailSampleSize(2160, 2880, 1440))
        assertEquals(16, thumbnailSampleSize(2160, 2880, 144))
        assertEquals(8, thumbnailSampleSize(10000, 10000, 1080))
        assertEquals(1, thumbnailSampleSize(200, 100, 1440))
        assertTrue(thumbnailSampleSize(Int.MAX_VALUE, Int.MAX_VALUE, 0) > 0)
    }
}
