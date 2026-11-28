package com.mori.memorymap.feature.memory

import androidx.compose.runtime.Immutable

/** The group used to choose recipients. Access is granted only to confirmed individual recipients. */
enum class Audience { Private, CloseFriends, Friends }

/** User-assigned groups on this device; independent of sharing and friendship permissions. */
enum class MemoryGroup { Friends, Trips, Food, Events }

/**
 * A point the user chose to attach (B.5 location row), with the accuracy the OS reported. Never inferred, never filled
 * in for the user; absent when no location was attached.
 */
@Immutable
data class MemoryLocation(val latitude: Double, val longitude: Double, val accuracyMeters: Float?)

/**
 * One saved memory: the contract a future map provider's [com.mori.memorymap.feature.map.MemoryMapCanvas] reads to
 * place pins (id, time, optional coordinates, photo). [photoFile] is a file name inside the app's private photo
 * directory, not a path or URI; it is the cover (Timeline, Map, Search, Share). [extraPhotos]: the other photos of a
 * memory imported from several (UI14 B, C.3 → C.4), in order; empty for a single-photo memory.
 */
@Immutable
data class Memory(
    val id: String,
    val createdAtMillis: Long,
    val photoFile: String,
    val title: String? = null,
    val note: String? = null,
    val location: MemoryLocation? = null,
    val audience: Audience = Audience.Private,
    /**
     * Administrative place of [location] in words ("Phường Linh Xuân, Thành phố Thủ Đức"), looked up after saving
     * (UI10 D, [PlaceNamer]); null until known, and always null without a location. Never a street or house number.
     */
    val placeName: String? = null,
    /**
     * The address nearest the photo, down to the house number or named place when known ("123 Võ Văn Ngân, Linh Chiểu";
     * owner request 2026-11-09). Device only: never sent to the cloud or to a friend, which keep [placeName].
     */
    val placeDetail: String? = null,
    val extraPhotos: List<String> = emptyList(),
    /**
     * The last local change after saving (UI16 C4: a place name found, a newer version from the cloud), used by cloud
     * sync to keep the newer version; null until something changed (then [createdAtMillis] stands for it).
     */
    val updatedAtMillis: Long? = null,
    /** Local organization only. A memory can belong to several groups; old memories start ungrouped. */
    val groups: Set<MemoryGroup> = emptySet(),
    /** "Ký ức đã lưu" (owner request 2026-11-04): marked as a favourite on this device only; never sent to the cloud. */
    val favorite: Boolean = false,
    /**
     * A video memory (owner request 2026-11-11: hold the shutter to record): the clip next to [photoFile], which is its
     * first frame, so the map, lists and sharing keep showing a photo. Device only, like [placeDetail]: never uploaded.
     */
    val videoFile: String? = null,
    /** How long the clip runs, when known. */
    val videoMillis: Long? = null,
    /** "Viên nang thời gian" (Mori+): sealed until a day or a return to its place. Device only. */
    val capsule: Capsule? = null,
    /** "Nhật ký giọng nói" (Mori+): a spoken note kept with the memory. Device only, like [videoFile]: never uploaded. */
    val voice: VoiceNote? = null,
) {
    /** Every photo file, cover first. */
    val photoFiles: List<String> get() = listOf(photoFile) + extraPhotos

    /** Every file of this memory in its store: the photos, the clip and the spoken note. */
    val storedFiles: List<String> get() = photoFiles + listOfNotNull(videoFile, voice?.file)
}

/**
 * A spoken note (Mori+ "Nhật ký giọng nói", 2026-11-13): the AAC file next to the photos, how long it runs, and its
 * waveform as one digit 0–9 per bar (drawn without decoding the audio).
 */
@Immutable
data class VoiceNote(val file: String, val millis: Long, val wave: String)

/** What the user asked to save: a pending capture plus the optional B.5 fields. */
@Immutable
data class MemoryDraft(
    val captureFile: String,
    val capturedAtMillis: Long,
    val title: String? = null,
    val note: String? = null,
    val location: MemoryLocation? = null,
    /** The pending clip of a video capture (next to [captureFile], its first frame), and its length. */
    val videoFile: String? = null,
    val videoMillis: Long? = null,
    /** Who sees it (the default from Quyền riêng tư unless changed on the screen). */
    val audience: Audience = Audience.Private,
)
