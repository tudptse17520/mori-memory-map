package com.mori.memorymap.feature.capture

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.mori.memorymap.feature.memory.Memory
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.*

internal data class PhotoThumbnail(val bitmap: Bitmap? = null, val loading: Boolean = true)
/** [crop] > 0: only the centred band of that width/height shape is decoded (a cropped card needs no more). */
private data class ThumbnailKey(val path: String, val modified: Long, val bytes: Long, val target: Int, val hardware: Boolean,
    val crop: Float = 0f)
private data class ThumbnailSource(val file: File, val modified: Long, val bytes: Long)

/** RAM only, bounded by heap size; source files are immutable in normal use, but replacements are revalidated on IO. */
private object PhotoThumbnails {
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(2))
    private val decoded = ImageRequestCache<ThumbnailKey, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 4).coerceIn(8L * 1024 * 1024, 64L * 1024 * 1024).toInt(),
        { maxOf(it.allocationByteCount, (it.width.toLong() * it.height * 4).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) }, work)
    private val sources = LruCache<String, ThumbnailSource>(512)
    private val installed = AtomicBoolean()

    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        context.applicationContext.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onConfigurationChanged(newConfig: Configuration) = Unit
            override fun onLowMemory() { decoded.clear(); sources.evictAll() }
            @Suppress("DEPRECATION") // Older Android still delivers running-low callbacks; 35+ delivers background only.
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) onLowMemory()
            }
        })
    }

    fun peek(source: String, target: Int, hardware: Boolean, crop: Float = 0f): Bitmap? = sources.get(source)?.let {
        decoded.peek(ThumbnailKey(it.file.path, it.modified, it.bytes, target, hardware, crop))
    }

    suspend fun load(source: String, target: Int, hardware: Boolean, crop: Float = 0f, resolve: () -> File?): PhotoThumbnail = withContext(Dispatchers.IO) {
        val file = try { resolve()?.takeIf { it.isFile } } catch (_: SecurityException) { null }
        if (file == null) {
            sources.remove(source)
            return@withContext PhotoThumbnail(loading = false)
        }
        val stamp = ThumbnailSource(file, file.lastModified(), file.length())
        sources.put(source, stamp)
        val bitmap = decoded.load(ThumbnailKey(file.path, stamp.modified, stamp.bytes, target, hardware, crop)) {
            try {
                (if (crop > 0f) decodeCentreBand(file, target, crop) else decodeSampled(file, target, hardware))?.let { image ->
                    currentCoroutineContext().ensureActive()
                    image.also { it.prepareToDraw() }
                }
            } catch (_: IOException) { null
            } catch (_: SecurityException) { null
            } catch (_: IllegalArgumentException) { null
            } catch (_: OutOfMemoryError) { decoded.clear(); null }
        }
        PhotoThumbnail(bitmap, loading = false)
    }
}

/** File lookup, metadata and JPEG work stay off composition; cache hits are immediately usable during fast flings. */
@Composable
private fun photoThumbnail(source: String?, targetPx: Int, hardware: Boolean = true, crop: Float = 0f, resolve: () -> File?): PhotoThumbnail {
    val context = LocalContext.current
    DisposableEffect(Unit) { PhotoThumbnails.install(context); onDispose { } }
    val resolver by rememberUpdatedState(resolve)
    var result by remember(source, targetPx, hardware, crop) {
        mutableStateOf(PhotoThumbnail(source?.let { PhotoThumbnails.peek(it, targetPx, hardware, crop) }, loading = source != null))
    }
    LaunchedEffect(source, targetPx, hardware, crop) {
        // A photo already decoded needs no second trip through the IO queue (it would cost a frame while flinging).
        if (result.bitmap != null) return@LaunchedEffect
        result = if (source == null) PhotoThumbnail(loading = false)
            else PhotoThumbnails.load(source, targetPx, hardware, crop) { resolver() }
    }
    return result
}

@Composable
internal fun rememberThumbnail(file: File?, targetPx: Int): Bitmap? = photoThumbnail(file?.path, targetPx) { file }.bitmap

/** Warm only pixels, never compose an offscreen page or start its entrance animation early. */
internal suspend fun prefetchThumbnail(file: File?, targetPx: Int) {
    if (file != null) PhotoThumbnails.load(file.path, targetPx, true) { file }
}

@Composable
internal fun rememberMemoryThumbnail(memory: Memory, photo: (Memory) -> File?, targetPx: Int,
    hardware: Boolean = true, cropAspect: Float = 0f): PhotoThumbnail =
    photoThumbnail(memorySource(memory), targetPx, hardware, cropAspect) { photo(memory) }

/** Decodes a memory's photo exactly as [rememberMemoryThumbnail] would, so the card that comes next finds it ready. */
internal suspend fun prefetchMemoryThumbnail(memory: Memory, photo: (Memory) -> File?, targetPx: Int, hardware: Boolean = true,
    cropAspect: Float = 0f) {
    PhotoThumbnails.load(memorySource(memory), targetPx, hardware, cropAspect) { photo(memory) }
}

private fun memorySource(memory: Memory) = "memory:${memory.id}/${memory.photoFile}"

/** The centred band of [aspect] (width / height) in a [width] × [height] image: left, top, right, bottom. Pure. */
internal fun centreBand(width: Int, height: Int, aspect: Float): IntArray {
    if (width <= 0 || height <= 0 || aspect <= 0f) return intArrayOf(0, 0, width.coerceAtLeast(0), height.coerceAtLeast(0))
    return if (width.toFloat() / height > aspect) {
        val w = (height * aspect).toInt().coerceIn(1, width)
        val left = (width - w) / 2
        intArrayOf(left, 0, left + w, height)
    } else {
        val h = (width / aspect).toInt().coerceIn(1, height)
        val top = (height - h) / 2
        intArrayOf(0, top, width, top + h)
    }
}

/** Decodes only the centred band at least [targetPx] wide: what a cropped card shows, and nothing it does not. */
private fun decodeCentreBand(file: File, targetPx: Int, aspect: Float): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val band = centreBand(bounds.outWidth, bounds.outHeight, aspect)
    val bandWidth = band[2] - band[0]
    var sample = 1
    while (bandWidth / (sample * 2) >= targetPx) sample *= 2
    val decoder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) BitmapRegionDecoder.newInstance(file.path)
        else @Suppress("DEPRECATION") BitmapRegionDecoder.newInstance(file.path, false)
    return try {
        decoder?.decodeRegion(Rect(band[0], band[1], band[2], band[3]), BitmapFactory.Options().apply { inSampleSize = sample })
    } finally {
        decoder?.recycle()
    }
}
