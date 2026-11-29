package com.mori.memorymap.feature.share

import com.mori.memorymap.feature.memory.Memory
import java.io.File

/**
 * Temporary copies of memory photos handed to another app through the system share sheet (UI12 G). The only folder
 * the FileProvider exposes is `cache/shared/` (res/xml/share_paths.xml), and it holds at most the one photo of the
 * latest share: [prepare] empties it first, and the app empties it again at each cold start ([clear]). The copy is
 * named by the time only, so its name carries no memory id. Pure file operations (no Android type).
 */
object SharedPhotos {
    const val DIRECTORY = "shared"

    fun directory(cacheDir: File) = File(cacheDir, DIRECTORY)

    /** Copies [photo] as the single shared file and returns it; throws when the photo cannot be read or copied. */
    fun prepare(cacheDir: File, photo: File, nowMillis: Long): File {
        clear(cacheDir)
        val dir = directory(cacheDir).apply { mkdirs() }
        val extension = photo.extension.lowercase().takeIf { it in MIME_TYPES } ?: "jpg"
        val copy = File(dir, "mori-$nowMillis.$extension")
        photo.copyTo(copy, overwrite = true)
        return copy
    }

    /** Deletes every earlier shared copy (the folder itself stays). */
    fun clear(cacheDir: File) {
        directory(cacheDir).listFiles()?.forEach { it.deleteRecursively() }
    }

    fun mimeOf(file: File): String = MIME_TYPES[file.extension.lowercase()] ?: "image/*"

    private val MIME_TYPES = mapOf("jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png",
        "webp" to "image/webp")
}

/**
 * Text that goes with the photo: the memory's title, plus its place name only when [includePlace] (off by default;
 * UI17 E3: the share preview's "Kèm tên địa điểm" turns it on). Never coordinates, the note, the date or anything about the account.
 * Null when there is nothing to say.
 */
fun shareTextOf(memory: Memory, includePlace: Boolean = false): String? =
    listOfNotNull(memory.title?.trim()?.takeIf { it.isNotEmpty() },
        memory.placeName?.takeIf { includePlace && memory.location != null })
        .joinToString(" · ").ifEmpty { null }
