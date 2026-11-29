package com.mori.memorymap.feature.gallery

import android.content.ContentResolver
import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import com.mori.memorymap.feature.memory.ImportSource
import com.mori.memorymap.feature.memory.MemoryLocation
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** The device photo library as C.3 needs it (UI14 B). No network; everything is read from the device. */
interface PhotoLibrary {
    /** Photos newest first, [limit] from [offset] (paging); empty past the end. */
    suspend fun page(offset: Int, limit: Int): List<LibraryPhoto>

    /** EXIF date and location of one chosen photo, read only after "Tiếp tục" ([withLocation]: location access given). */
    suspend fun facts(photo: LibraryPhoto, withLocation: Boolean): PhotoFacts

    /** What the memory store copies: the photo's bytes, opened when the import runs. */
    fun source(photo: LibraryPhoto): ImportSource

    /** A sampled grid thumbnail, called on the IO dispatcher by the renderer. */
    fun thumbnail(photo: LibraryPhoto, px: Int): Bitmap? = null
}

/**
 * EXIF "DateTimeOriginal" ("yyyy:MM:dd HH:mm:ss") as epoch millis: with its offset tag ("+07:00") when present, else
 * in [zone] (the camera wrote local time). Null when absent or malformed. Pure.
 */
fun exifDateToMillis(dateTime: String?, offset: String?, zone: ZoneId): Long? {
    val local = try {
        LocalDateTime.parse(dateTime?.trim() ?: return null, EXIF_DATE)
    } catch (_: DateTimeParseException) {
        return null
    }
    val explicit = offset?.trim()?.takeIf { it.isNotEmpty() }?.let {
        try { ZoneOffset.of(it) } catch (_: java.time.DateTimeException) { null }
    }
    return (if (explicit != null) local.atOffset(explicit).toInstant() else local.atZone(zone).toInstant()).toEpochMilli()
}

private val EXIF_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

/** MediaStore images of the shared storage (READ_MEDIA_IMAGES / READ_EXTERNAL_STORAGE, or the user's selection). */
class MediaStorePhotoLibrary(private val resolver: ContentResolver, private val zone: () -> ZoneId = ZoneId::systemDefault) :
    PhotoLibrary {
    private val collection: Uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

    override suspend fun page(offset: Int, limit: Int): List<LibraryPhoto> {
        val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED, MediaStore.Images.Media.MIME_TYPE)
        // A photo without a date taken (not scanned yet, or no EXIF) sorts by when it was added, the same date its cell
        // shows; plain DATE_TAKEN DESC would put every such photo last (SQLite sorts NULL lowest). UI14 E phone finding.
        val sort = "COALESCE(${MediaStore.Images.Media.DATE_TAKEN}, ${MediaStore.Images.Media.DATE_ADDED} * 1000) DESC, " +
            "${MediaStore.Images.Media._ID} DESC"
        // The cursor is a window over the result; only the asked page is materialised (works the same on API 26–37).
        return resolver.query(collection, projection, null, null, sort)?.use { c ->
            if (!c.moveToPosition(offset)) return@use emptyList()
            val out = ArrayList<LibraryPhoto>(limit)
            do {
                val id = c.getLong(0)
                val taken = c.getLong(1).takeIf { it > 0 } ?: (c.getLong(2) * 1000)
                out += LibraryPhoto(id, ContentUris.withAppendedId(collection, id).toString(), taken, c.getString(3))
            } while (out.size < limit && c.moveToNext())
            out
        } ?: emptyList()
    }

    override suspend fun facts(photo: LibraryPhoto, withLocation: Boolean): PhotoFacts {
        val uri = Uri.parse(photo.uri)
        // API 29+: locations are removed from MediaStore streams unless the original is asked for, which needs
        // ACCESS_MEDIA_LOCATION; without it (or if refused) the photo is read without location.
        val original = if (withLocation && Build.VERSION.SDK_INT >= 29) {
            try { MediaStore.setRequireOriginal(uri) } catch (_: Exception) { uri }
        } else uri
        val exif = try {
            (try { resolver.openInputStream(original) } catch (_: SecurityException) { resolver.openInputStream(uri) })
                ?.use { ExifInterface(it) }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } ?: return PhotoFacts(null, null)
        val taken = exifDateToMillis(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL),
            if (Build.VERSION.SDK_INT >= 28) exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL) else null, zone())
        val latLong = FloatArray(2)
        val location = if (withLocation && exif.getLatLong(latLong)) {
            MemoryLocation(latLong[0].toDouble(), latLong[1].toDouble(), null)
        } else null
        return PhotoFacts(taken, location)
    }

    override fun source(photo: LibraryPhoto): ImportSource {
        val extension = when (photo.mimeType) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/heic", "image/heif" -> "heic"
            else -> "jpg"
        }
        return ImportSource(photo.uri, extension) { resolver.openInputStream(Uri.parse(photo.uri)) }
    }

    /** A grid thumbnail: the system's (API 29+) or a sampled decode of the photo (API 26–28, [sampleSizeFor]). */
    override fun thumbnail(photo: LibraryPhoto, px: Int): Bitmap? = try {
        val uri = Uri.parse(photo.uri)
        if (Build.VERSION.SDK_INT >= 29) {
            resolver.loadThumbnail(uri, Size(px, px), null)
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, px) }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}

/**
 * Removes the GPS tags from a photo copied into Mori's storage (UI14 B6), so a memory saved without its location, and
 * a shared photo, never carry it in the file. On API 26–28 MediaStore streams still contain the location. Best effort
 * for formats ExifInterface can write (JPEG, PNG, WebP); others are left as they are.
 */
fun stripGpsTags(file: File) {
    try {
        val exif = ExifInterface(file.path)
        if (exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE) == null &&
            exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE) == null) return
        for (tag in GPS_TAGS) exif.setAttribute(tag, null)
        exif.saveAttributes()
    } catch (_: IOException) {
        // Not a writable format: left as is.
    } catch (_: UnsupportedOperationException) {
    }
}

private val GPS_TAGS = listOf(ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
    ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF, ExifInterface.TAG_GPS_ALTITUDE,
    ExifInterface.TAG_GPS_ALTITUDE_REF, ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
    ExifInterface.TAG_GPS_PROCESSING_METHOD, ExifInterface.TAG_GPS_AREA_INFORMATION)
