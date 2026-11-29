package com.mori.memorymap.feature.capture

import android.content.Context
import java.io.File
import java.io.IOException

/**
 * The photo's shape (Figma Camera / Aspect Ratio Option 384:472 and Ratio=… 403:1053–1059): portrait first, as the
 * camera is held. The capture is cropped to the preview card, so the saved photo has exactly this shape.
 */
enum class PhotoRatio(val width: Int, val height: Int) {
    R3x4(3, 4), R9x16(9, 16), R4x5(4, 5), R1x1(1, 1), R16x9(16, 9), R4x3(4, 3), R5x4(5, 4);

    /** "3:4", the label Figma shows. */
    val label: String get() = "$width:$height"

    /** Width over height. */
    val value: Float get() = width.toFloat() / height
}

/** The saved ratio read back; anything unknown (Photo / Unsupported saved ratio 407:2727) is the default 3:4. Pure. */
fun photoRatioOf(saved: String?): PhotoRatio = PhotoRatio.entries.firstOrNull { it.name == saved?.trim() } ?: PhotoRatio.R3x4

/**
 * The preview card for [ratio] in a box at most [maxWidth] × [maxHeight] (any one unit): as wide as allowed, unless
 * that would make it taller than the room left; then as tall as allowed and narrower. Returns (width, height). Pure.
 */
fun ratioCardSize(maxWidth: Float, maxHeight: Float, ratio: PhotoRatio): Pair<Float, Float> {
    if (maxWidth <= 0f || maxHeight <= 0f) return 0f to 0f
    val tall = maxWidth / ratio.value
    return if (tall <= maxHeight) maxWidth to tall else maxHeight * ratio.value to maxHeight
}

/** The chosen photo ratio on this device (a camera preference, not an account's). One small private file. */
class PhotoRatioStore(private val file: File) {
    /** Reads the saved ratio; call off the main thread. */
    fun read(): PhotoRatio = try {
        photoRatioOf(if (file.exists()) file.readText() else null)
    } catch (_: IOException) {
        PhotoRatio.R3x4
    }

    /** Saves [ratio]; call off the main thread. A failed write keeps the choice for this run only. */
    fun write(ratio: PhotoRatio) {
        try {
            file.parentFile?.mkdirs()
            file.writeText(ratio.name)
        } catch (_: IOException) {
            // Kept in memory by the camera for this run.
        }
    }

    companion object {
        const val FILE_NAME = "capture-ratio"

        fun of(context: Context) = PhotoRatioStore(File(context.applicationContext.filesDir, FILE_NAME))
    }
}
