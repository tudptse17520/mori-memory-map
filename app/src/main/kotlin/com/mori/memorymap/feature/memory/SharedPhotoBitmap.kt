package com.mori.memorymap.feature.memory

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.mori.memorymap.designsystem.GlassTier
import com.mori.memorymap.designsystem.MoriGlassQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val sharedPhotoCache by lazy {
    val maxBytes = if (MoriGlassQuality.tier == GlassTier.Fallback) 2_000_000 else 6_000_000
    object : LruCache<ByteArray, ImageBitmap>(maxBytes) {
        override fun sizeOf(key: ByteArray, value: ImageBitmap) =
            key.size + value.asAndroidBitmap().allocationByteCount
    }
}
private val sharedPhotoWorker = Dispatchers.Default.limitedParallelism(2)

/** Reuse the decoded bytes already shown elsewhere, and keep JPEG decoding away from Compose and fast scroll. */
@Composable
internal fun rememberSharedPhoto(bytes: ByteArray?): ImageBitmap? {
    if (bytes == null) return null
    return key(bytes) {
        produceState(sharedPhotoCache.get(bytes), bytes) {
            if (value == null) value = withContext(sharedPhotoWorker) {
                sharedPhotoCache.get(bytes) ?: BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?.asImageBitmap()?.also { sharedPhotoCache.put(bytes, it) }
            }
        }.value
    }
}
