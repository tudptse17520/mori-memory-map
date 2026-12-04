package com.mori.memorymap.feature.cloud

import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.memory.Audience
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import kotlin.math.roundToLong

/**
 * What leaves the device for one memory when sync is on (UI16 C5, `users/{uid}/memories/{id}`): metadata only. No
 * photo, no file, no EXIF, no accuracy; the location rounded to 2 decimals (about 1.1 km, [roundCoordinate]).
 * [coverPhotoId] is the cover's file name on the device that saved it: another device has no such file and shows a
 * placeholder. [localUpdatedAt] (the last local change) decides conflicts; the server time is kept apart by the store.
 */
@Immutable
data class CloudMemory(
    val id: String,
    val title: String?,
    val note: String?,
    val capturedAt: Long,
    val latitude: Double?,
    val longitude: Double?,
    val placeName: String?,
    val photoCount: Int,
    val coverPhotoId: String,
    val localUpdatedAt: Long,
)

/** Schema version written in every document (the rules accept only this one). */
const val CLOUD_MEMORY_VERSION = 1L

/** 2 decimals of a degree: at most about 1.1 km from the real point, the precision the rules accept. */
fun roundCoordinate(value: Double): Double = (value * 100).roundToLong() / 100.0

/** The last local change of [Memory] (its creation until something was edited). */
val Memory.localUpdatedAt: Long get() = updatedAtMillis ?: createdAtMillis

fun Memory.toCloud(): CloudMemory = CloudMemory(
    id = id,
    title = title,
    note = note,
    capturedAt = createdAtMillis,
    latitude = location?.latitude?.let(::roundCoordinate),
    longitude = location?.longitude?.let(::roundCoordinate),
    placeName = placeName,
    photoCount = photoFiles.size.coerceIn(1, MAX_PHOTOS),
    coverPhotoId = photoFile,
    localUpdatedAt = localUpdatedAt,
)

/**
 * The local memory a cloud document becomes. An existing memory keeps its photos and its exact location when the
 * cloud only has the same point rounded; a memory made on another device has no photo here ([CloudMemory.coverPhotoId]
 * names a file that does not exist, so screens show their placeholder).
 */
fun CloudMemory.toLocal(existing: Memory?): Memory {
    val cloudLocation = if (latitude != null && longitude != null) MemoryLocation(latitude, longitude, null) else null
    val keepExact = existing?.location?.let { it.latitude.let(::roundCoordinate) == latitude &&
        it.longitude.let(::roundCoordinate) == longitude } == true
    return Memory(
        id = id,
        createdAtMillis = capturedAt,
        photoFile = existing?.photoFile ?: coverPhotoId,
        title = title,
        note = note,
        location = if (keepExact) existing?.location else cloudLocation,
        audience = existing?.audience ?: Audience.Private,
        placeName = placeName?.takeIf { cloudLocation != null },
        extraPhotos = existing?.extraPhotos.orEmpty(),
        updatedAtMillis = localUpdatedAt,
        groups = existing?.groups.orEmpty(),
        favorite = existing?.favorite ?: false,
        placeDetail = existing?.placeDetail?.takeIf { keepExact },
        // The clip never leaves the device: a newer cloud version keeps it.
        videoFile = existing?.videoFile,
        videoMillis = existing?.videoMillis,
        // A time capsule is the owner's own seal on this device.
        capsule = existing?.capsule,
        // The spoken note (Mori+) never leaves the device either.
        voice = existing?.voice,
    )
}

/** The document fields except `updatedAt` (the store adds the server time). */
fun CloudMemory.toFields(): Map<String, Any?> = buildMap {
    put("title", title?.take(200))
    put("note", note?.take(5000))
    put("capturedAt", capturedAt)
    if (latitude != null && longitude != null) put("location", mapOf("lat" to latitude, "lon" to longitude))
    put("placeName", placeName?.take(200))
    put("photoCount", photoCount.toLong())
    put("coverPhotoId", coverPhotoId.take(100))
    put("version", CLOUD_MEMORY_VERSION)
    put("localUpdatedAt", localUpdatedAt)
}

/** Reads a document back; null when it is not a version-1 Mori memory (never guessed). */
fun cloudMemoryOf(id: String, fields: Map<String, Any?>): CloudMemory? {
    if ((fields["version"] as? Number)?.toLong() != CLOUD_MEMORY_VERSION) return null
    val location = fields["location"] as? Map<*, *>
    return CloudMemory(
        id = id,
        title = fields["title"] as? String,
        note = fields["note"] as? String,
        capturedAt = (fields["capturedAt"] as? Number)?.toLong() ?: return null,
        latitude = (location?.get("lat") as? Number)?.toDouble(),
        longitude = (location?.get("lon") as? Number)?.toDouble(),
        placeName = fields["placeName"] as? String,
        photoCount = (fields["photoCount"] as? Number)?.toInt() ?: return null,
        coverPhotoId = fields["coverPhotoId"] as? String ?: return null,
        localUpdatedAt = (fields["localUpdatedAt"] as? Number)?.toLong() ?: return null,
    )
}

private const val MAX_PHOTOS = 50
