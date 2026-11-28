package com.mori.memorymap.feature.capture

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** Longest edge of a clip's first frame saved as its photo (px). */
private const val POSTER_EDGE = 1600

/** The longest clip the shutter records (owner request 2026-11-11; the limit itself is inferred, awaiting approval). */
internal const val VIDEO_LIMIT_MILLIS = 60_000L

/** A clip shorter than this is a slip of the finger, not a video: it is discarded with a hint. */
internal const val VIDEO_MIN_MILLIS = 600L

/**
 * Writes the first frame of [video] as a JPEG [poster] (the photo that stands for the clip on the map and in lists).
 * Throws when the clip has no readable frame.
 */
internal fun writePoster(video: File, poster: File) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(video.path)
        var frame = checkNotNull(retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)) { "no frame" }
        val edge = max(frame.width, frame.height)
        if (edge > POSTER_EDGE) {
            val scale = POSTER_EDGE.toFloat() / edge
            frame = Bitmap.createScaledBitmap(frame, (frame.width * scale).roundToInt(), (frame.height * scale).roundToInt(), true)
        }
        FileOutputStream(poster).use { out ->
            check(frame.compress(Bitmap.CompressFormat.JPEG, 90, out)) { "JPEG encoding failed" }
            out.fd.sync()
        }
    } finally {
        retriever.release()
    }
}

/** How long [video] runs, or null when it cannot be read. */
fun clipMillis(video: File): Long? = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(video.path)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
    } finally {
        retriever.release()
    }
}.getOrNull()

/** "0:07", "1:00": a clip's length as lists and the player show it. Pure. */
internal fun clipLabel(millis: Long): String {
    val seconds = ((millis + 500) / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

/** "00:12": the recording timer. Pure. */
internal fun recordingLabel(seconds: Int): String = "%02d:%02d".format(seconds / 60, seconds % 60)
