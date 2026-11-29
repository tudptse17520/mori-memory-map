package com.mori.memorymap.feature.profile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min

const val AVATAR_MIN_ZOOM = 1f
const val AVATAR_MAX_ZOOM = 4f
private const val AVATAR_OUTPUT_PX = 512
private const val AVATAR_SOURCE_LIMIT_PX = 2048
private const val AVATAR_JPEG_QUALITY = 88

/** The square of the source image that ends up in the circle. */
@Immutable
data class AvatarCrop(val left: Int, val top: Int, val size: Int)

/** The furthest the image may be dragged on one axis, so the circle's square stays covered. Pure. */
fun maxAvatarPan(imageSide: Int, otherSide: Int, viewport: Float, zoom: Float): Float {
    val scale = viewport / min(imageSide, otherSide) * zoom
    return ((imageSide * scale - viewport) / 2f).coerceAtLeast(0f)
}

/**
 * The source square under a [viewport]-wide window, with the image zoomed [zoom] over "fills the window" and moved by
 * ([panX], [panY]) from centred. Pure.
 */
fun avatarCrop(width: Int, height: Int, viewport: Float, zoom: Float, panX: Float, panY: Float): AvatarCrop {
    val scale = viewport / min(width, height) * zoom
    val size = (viewport / scale).toInt().coerceIn(1, min(width, height))
    val left = ((width * scale - viewport) / 2f - panX) / scale
    val top = ((height * scale - viewport) / 2f - panY) / scale
    return AvatarCrop(left.toInt().coerceIn(0, width - size), top.toInt().coerceIn(0, height - size), size)
}

/** Reads and re-encodes images. Separate so the flow can be tested without Android's decoders. */
interface AvatarImages {
    /** The upright image, or null when the file is not an image Mori can open. */
    fun open(file: File): Bitmap?

    /** The cropped square as a metadata-free JPEG (no location, device or time leaves with it). */
    fun encode(image: Bitmap, crop: AvatarCrop): ByteArray?
}

object AndroidAvatarImages : AvatarImages {
    override fun open(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > AVATAR_SOURCE_LIMIT_PX) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val turn = try {
            when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: IOException) {
            0
        }
        if (turn == 0) return decoded
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(turn.toFloat()) }, true)
    }

    override fun encode(image: Bitmap, crop: AvatarCrop): ByteArray? {
        val square = Bitmap.createBitmap(image, crop.left, crop.top, crop.size, crop.size)
        val output = Bitmap.createScaledBitmap(square, AVATAR_OUTPUT_PX, AVATAR_OUTPUT_PX, true)
        return ByteArrayOutputStream().use { out ->
            if (output.compress(Bitmap.CompressFormat.JPEG, AVATAR_JPEG_QUALITY, out)) out.toByteArray() else null
        }
    }
}

/** Where the flow is. Names follow the frames 486:147…486:478. */
sealed interface AvatarStep {
    data object Source : AvatarStep
    data object Opening : AvatarStep
    data class Preview(val image: Bitmap) : AvatarStep
    data class Crop(val image: Bitmap) : AvatarStep
    data class Saving(val image: Bitmap) : AvatarStep
    data object Success : AvatarStep
    data class Failure(val image: Bitmap, val crop: AvatarCrop) : AvatarStep
    data object Invalid : AvatarStep
    data object CameraDenied : AvatarStep
    data object ConfirmRemove : AvatarStep
    data object Cancelled : AvatarStep
}

/**
 * The avatar flow. The current avatar is only replaced once the new one is whole on disk ("Ảnh đại diện hiện tại vẫn
 * được giữ cho đến khi hoàn tất"), and the source photo is forgotten as soon as the flow ends.
 */
class AvatarViewModel(
    private val store: ProfileExtrasStore,
    private val images: AvatarImages,
    private val work: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val mutable = MutableStateFlow<AvatarStep>(AvatarStep.Source)
    val step: StateFlow<AvatarStep> = mutable.asStateFlow()
    val hasAvatar: Boolean get() = store.avatarVersion.value != 0L
    val avatarFile: File get() = store.avatarFile
    private var saving: Job? = null

    /** A photo was picked or taken and copied to [file]; a null [file] means it could not be read. */
    fun picked(file: File?) {
        mutable.value = AvatarStep.Opening
        viewModelScope.launch {
            val image = file?.let { withContext(work) { images.open(it) } }
            withContext(work) { file?.delete() }
            mutable.value = if (image == null) AvatarStep.Invalid else AvatarStep.Preview(image)
        }
    }

    fun cameraDenied() { mutable.value = AvatarStep.CameraDenied }
    fun toCrop(image: Bitmap) { mutable.value = AvatarStep.Crop(image) }
    fun backToSource() { mutable.value = AvatarStep.Source }

    /** A source was chosen (library or camera): the sheet closes and the page waits for the photo. */
    fun opening() { mutable.value = AvatarStep.Opening }
    fun cancel() { mutable.value = AvatarStep.Cancelled }
    fun askRemove() { mutable.value = AvatarStep.ConfirmRemove }

    fun use(image: Bitmap, crop: AvatarCrop) {
        mutable.value = AvatarStep.Saving(image)
        saving = viewModelScope.launch {
            val done = withContext(work) { images.encode(image, crop)?.let(store::saveAvatar) ?: false }
            mutable.value = if (done) AvatarStep.Success else AvatarStep.Failure(image, crop)
        }
    }

    fun cancelSaving() {
        saving?.cancel()
        cancel()
    }

    fun remove() = store.removeAvatar()
}
