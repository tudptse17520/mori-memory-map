package com.mori.memorymap.feature.memory

import androidx.compose.runtime.Immutable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/** Result of [MemoryRepository.save]; success only after the photo and the index are both on disk. */
sealed interface MemorySaveResult {
    data class Saved(val memory: Memory) : MemorySaveResult

    /** The pending capture is gone (e.g. cleaned after a long absence): nothing was written. */
    data object CaptureMissing : MemorySaveResult

    /** Storage failed (full, unavailable); nothing half-written is left behind. */
    data object StorageFailed : MemorySaveResult

    /** No memory store in this build. */
    data object NotAvailable : MemorySaveResult
}

/** One photo chosen for import (UI14 B): [key] identifies it (the same photo twice is imported once). */
class ImportSource(val key: String, val extension: String = "jpg", val open: () -> InputStream?)

/** C.4 "Tạo ký ức": several chosen photos become one memory. [location] is what the user kept (null: removed). */
@Immutable
data class ImportDraft(
    val sources: List<ImportSource>,
    val createdAtMillis: Long,
    val title: String? = null,
    val location: MemoryLocation? = null,
    /** UI17 L: the note typed on C.4 "Chỉnh sửa". */
    val note: String? = null,
    /** Who sees the imported memory (2026-11-16: chosen on C.4, the default from Quyền riêng tư). */
    val audience: Audience = Audience.Private,
)

/** Result of [MemoryRepository.import]; [Saved] only after every copied photo and the index are on disk. */
sealed interface ImportResult {
    /** Saved; [skipped] chosen photos could not be read and were left out. */
    data class Saved(val memory: Memory, val skipped: Int) : ImportResult

    /** None of the chosen photos could be read: nothing was written. */
    data object NothingReadable : ImportResult

    /** Storage failed; no copied photo is left behind. */
    data object StorageFailed : ImportResult

    data object NotAvailable : ImportResult
}

/**
 * The user's memories, stored locally without an account. The separate optional place-name lookup may send
 * coordinates to the device's geocoding provider; this repository itself only reads and writes local files.
 */
interface MemoryRepository {
    /** Saved memories, newest first; null while unavailable (not loaded, damaged index, or no store). */
    val memories: StateFlow<List<Memory>?>

    /** Each memory once it is durably saved (drives the B.7 "Đã lưu ký ức" feedback). */
    val saved: SharedFlow<Memory>

    suspend fun save(draft: MemoryDraft): MemorySaveResult

    /** The clip of a video memory (inside the app's private storage), or null for a photo memory or a missing file. */
    fun video(memory: Memory): File? = null

    /** The photo of a saved memory (inside the app's private storage), or null when there is none. */
    fun photo(memory: Memory): File?

    /** Every photo of a saved memory, cover first; missing files are left out. */
    fun photos(memory: Memory): List<File> = listOfNotNull(photo(memory))

    /** Copies the chosen photos into the app's private storage as one memory (UI14 B). */
    suspend fun import(draft: ImportDraft): ImportResult = ImportResult.NotAvailable

    /**
     * Stores the place name of memory [id] (UI10 D): only for a memory that has a location and no name yet. Returns
     * whether it was written. Stores without places keep the default.
     */
    suspend fun setPlaceName(id: String, name: String): Boolean = false

    /** Stores what a lookup found: the area name if none yet, the exact address if none yet. */
    suspend fun setPlace(id: String, found: PlaceFound): Boolean = found.name?.let { setPlaceName(id, it) } ?: false

    /** Durably replaces the user-assigned groups on this device; does not change the cloud version. */
    suspend fun setGroups(id: String, groups: Set<MemoryGroup>): Boolean = false

    /** Who sees memory [id] (owner 2026-11-16); false when it could not be stored. */
    suspend fun setAudience(id: String, audience: Audience): Boolean = false

    /**
     * Puts newer versions from cloud sync in (UI16 C4): replace by id or add. Returns whether they were written.
     * Stores without sync keep the default.
     */
    suspend fun applyRemote(memories: List<Memory>): Boolean = false

    /**
     * Deletes memory [id] and its photos from this device (UI17 C). Returns whether it is gone. Stores without
     * deletion keep the default.
     */
    suspend fun delete(id: String): Boolean = false

    /** Durably marks or unmarks a favourite on this device ("Ký ức đã lưu"); does not change the cloud version. */
    suspend fun setFavorite(id: String, favorite: Boolean): Boolean = false

    /** Seals memory [id] in a time capsule, opens it, or (null) takes it out; true once written. Device only. */
    suspend fun setCapsule(id: String, capsule: Capsule?): Boolean = false

    /**
     * "Nhật ký giọng nói" (Mori+): keeps [recording] (a finished AAC file outside the store) as memory [id]'s spoken
     * note, replacing any earlier one; null removes it. True once the file and the index are on disk.
     */
    suspend fun setVoice(id: String, recording: File?, millis: Long = 0, wave: String = ""): Boolean = false

    /** The spoken note's file of [memory], if it has one. */
    fun voice(memory: Memory): File? = null

    /**
     * B.4 "Thêm vào ký ức": moves the pending capture [captureFile] into memory [id] as its last photo. True only once
     * the photo and the index are on disk; the capture is kept on failure.
     */
    suspend fun addPhoto(id: String, captureFile: String): Boolean = false
}

/** No memory store (kept for previews/tests of the empty state). */
object UnconfiguredMemoryRepository : MemoryRepository {
    override val memories: StateFlow<List<Memory>?> = MutableStateFlow(null)
    override val saved: SharedFlow<Memory> = MutableSharedFlow()
    override suspend fun save(draft: MemoryDraft): MemorySaveResult = MemorySaveResult.NotAvailable
    override fun photo(memory: Memory): File? = null
}

/**
 * Pending captures (B.2 → B.4/B.5) in the app's cache directory: only a capture the user saves becomes a memory; a
 * retake, a close or a stale file is deleted, so no photo is left without a memory.
 */
class CaptureStore(private val dir: File) {
    fun newFile(): File {
        dir.mkdirs()
        return File(dir, "capture-${UUID.randomUUID()}.jpg")
    }

    /** A new pending clip; its first frame is written to [posterFor] of it, and that photo stands for the capture. */
    fun newVideoFile(): File {
        dir.mkdirs()
        return File(dir, "capture-${UUID.randomUUID()}.mp4")
    }

    /** The photo (first frame) of a pending [video]. */
    fun posterFor(video: File): File = File(dir, video.nameWithoutExtension + ".jpg")

    /** The pending clip whose first frame is the capture [name], if it is a video capture. */
    fun videoFor(name: String): File? = name.takeIf(MemoryIndexCodec::isPlainName)?.substringBeforeLast('.')
        ?.let { File(dir, "$it.mp4") }?.takeIf { it.isFile }

    /** The pending capture called [name], if it is a plain name inside this store and still exists. */
    fun existing(name: String): File? =
        name.takeIf(MemoryIndexCodec::isPlainName)?.let { File(dir, it) }?.takeIf { it.isFile }

    /** Deletes the capture [name] and, for a video capture, its clip. */
    fun delete(name: String) {
        videoFor(name)?.delete()
        name.takeIf(MemoryIndexCodec::isPlainName)?.let { File(dir, it).delete() }
    }

    /** Deletes every pending capture except [keep] (those a restored screen still shows), with their clips. */
    fun cleanup(keep: Set<String>) {
        val stems = keep.mapTo(HashSet()) { it.substringBeforeLast('.') }
        dir.listFiles()?.filter { it.name !in keep && it.nameWithoutExtension !in stems }?.forEach { it.delete() }
    }
}

/**
 * Memories in the app's private files: photos in `photos/<id>.jpg`, metadata in `index.json` ([MemoryIndexCodec]).
 * Writes go to a temporary file first and are moved into place, the photo before the index, so a crash leaves either
 * the old state or an unreferenced photo — which [load] deletes. Every index write also keeps a copy ([backup], UI20 9);
 * a damaged or missing index is restored from it. With no usable copy the damaged index is left untouched. Cleanup runs
 * only after a clean read of the index itself, so nothing is ever deleted on a misread or a recovery.
 */
class LocalMemoryRepository(
    root: File,
    private val captures: CaptureStore,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Applied to every imported photo once copied (Android: remove its GPS tags, UI14 B6). */
    private val sanitize: (File) -> Unit = {},
    /** Last step of every durable write (tests make it fail to prove nothing is lost). */
    private val replace: (part: File, target: File) -> Unit = { part, target ->
        Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    },
    /** Time of a local change ([Memory.updatedAtMillis]). */
    private val now: () -> Long = System::currentTimeMillis,
) : MemoryRepository {
    internal val storageDirectory = root
    private val photos = File(root, "photos")
    private val index = File(root, "index.json")
    private val backup = File(root, "index.backup.json")
    private val lock = Mutex()
    private val state = MutableStateFlow<List<Memory>?>(null)
    private val events = MutableSharedFlow<Memory>(extraBufferCapacity = 8)

    override val memories: StateFlow<List<Memory>?> = state.asStateFlow()
    override val saved: SharedFlow<Memory> = events.asSharedFlow()

    /**
     * Reads the index and removes unreferenced photos. Safe to call more than once. A version 1 index is rewritten as
     * version 2 (UI14 B) through the same durable write; if that fails the version 1 file stays as it was and is
     * still read, so a failed migration loses nothing.
     */
    suspend fun load() = lock.withLock {
        withContext(io) {
            val clean = readIndex()
            val list = clean ?: recoverFromBackup()
            if (clean != null) {
                val referenced = clean.flatMapTo(HashSet()) { it.storedFiles }
                photos.listFiles()?.filter { it.name !in referenced }?.forEach { it.delete() }
                if (index.isFile && !backup.isFile) keepBackup(index.readBytes()) // installs from before the copy existed
            }
            state.value = list?.sortedByDescending { it.createdAtMillis }
        }
    }

    /** The index as stored; empty when there is neither an index nor a copy; null when it cannot be trusted. */
    private fun readIndex(): List<Memory>? = try {
        when {
            index.isFile -> {
                val text = index.readText()
                MemoryIndexCodec.decode(text).also { decoded ->
                    if (MemoryIndexCodec.versionOf(text) != MemoryIndexCodec.VERSION) {
                        try {
                            writeIndex(decoded)
                        } catch (_: IOException) {
                            // Kept as version 1; the next load tries again.
                        }
                    }
                }
            }
            backup.isFile -> null // the index vanished: recover it, never treat this as an empty store
            else -> emptyList()
        }
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: IOException) {
        null
    }

    /** The last good copy, put back in place of a damaged index; null when there is none (the index stays untouched). */
    private fun recoverFromBackup(): List<Memory>? = try {
        if (!backup.isFile) null else {
            val bytes = backup.readBytes()
            MemoryIndexCodec.decode(String(bytes)).also {
                try {
                    writeDurably(index) { out -> out.write(bytes) }
                } catch (_: IOException) {
                    // Served from the copy for this run; the next load tries again.
                }
            }
        }
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: IOException) {
        null
    }

    /** Writes the index, then its copy. A failed copy never fails the save: the index itself is on disk. */
    private fun writeIndex(memories: List<Memory>) {
        val bytes = MemoryIndexCodec.encode(memories).toByteArray()
        writeDurably(index) { out -> out.write(bytes) }
        keepBackup(bytes)
    }

    private fun keepBackup(bytes: ByteArray) {
        try {
            writeDurably(backup) { out -> out.write(bytes) }
        } catch (_: IOException) {
            // The previous copy stays; the next write tries again.
        }
    }

    override suspend fun save(draft: MemoryDraft): MemorySaveResult = lock.withLock {
        val current = state.value ?: return@withLock MemorySaveResult.StorageFailed
        val pending = captures.existing(draft.captureFile) ?: return@withLock MemorySaveResult.CaptureMissing
        val clip = draft.videoFile?.let { captures.existing(it) ?: return@withLock MemorySaveResult.CaptureMissing }
        val id = newId()
        val memory = Memory(id, draft.capturedAtMillis, "$id.jpg", draft.title?.trim()?.ifEmpty { null },
            draft.note?.trim()?.ifEmpty { null }, draft.location, audience = draft.audience,
            videoFile = clip?.let { "$id.mp4" }, videoMillis = clip?.let { draft.videoMillis })
        val photo = File(photos, memory.photoFile)
        val video = memory.videoFile?.let { File(photos, it) }
        val result = withContext(io) {
            try {
                photos.mkdirs()
                writeDurably(photo) { out -> pending.inputStream().use { it.copyTo(out) } }
                if (clip != null && video != null) writeDurably(video) { out -> clip.inputStream().use { it.copyTo(out) } }
                val updated = listOf(memory) + current
                writeIndex(updated)
                pending.delete()
                clip?.delete()
                updated
            } catch (_: IOException) {
                photo.delete()
                video?.delete()
                null
            }
        } ?: return@withLock MemorySaveResult.StorageFailed
        state.value = result
        events.tryEmit(memory)
        MemorySaveResult.Saved(memory)
    }

    override fun video(memory: Memory): File? =
        memory.videoFile?.takeIf(MemoryIndexCodec::isPlainName)?.let { File(photos, it) }?.takeIf { it.isFile }

    override fun photo(memory: Memory): File? =
        memory.photoFile.takeIf(MemoryIndexCodec::isPlainName)?.let { File(photos, it) }?.takeIf { it.isFile }

    override fun photos(memory: Memory): List<File> = memory.photoFiles.mapNotNull { name ->
        name.takeIf(MemoryIndexCodec::isPlainName)?.let { File(photos, it) }?.takeIf { it.isFile }
    }

    /**
     * Each chosen photo (once per [ImportSource.key]) is copied durably into `photos/` (`<id>.<ext>`, then
     * `<id>-1.<ext>` ...); a photo that cannot be opened or read is left out and counted. The index is written last.
     * On any failure or cancellation before the index is written, every photo copied so far is deleted.
     */
    override suspend fun import(draft: ImportDraft): ImportResult = lock.withLock {
        val current = state.value ?: return@withLock ImportResult.StorageFailed
        val id = newId()
        val copied = mutableListOf<File>()
        var committed = false
        try {
            val outcome = withContext(io) {
                photos.mkdirs()
                var skipped = 0
                for (source in draft.sources.distinctBy { it.key }) {
                    coroutineContext.ensureActive()
                    val extension = source.extension.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "jpg" }
                    val name = if (copied.isEmpty()) "$id.$extension" else "$id-${copied.size}.$extension"
                    val target = File(photos, name)
                    val input = try {
                        source.open()
                    } catch (_: IOException) {
                        null
                    } catch (_: SecurityException) {
                        null
                    }
                    if (input == null) {
                        skipped++
                        continue
                    }
                    try {
                        writeDurably(target) { out -> input.use { it.copyTo(out) } }
                        copied += target
                        sanitize(target)
                    } catch (_: IOException) {
                        target.delete()
                        skipped++
                    }
                }
                if (copied.isEmpty()) return@withContext ImportResult.NothingReadable
                val memory = Memory(id, draft.createdAtMillis, copied.first().name, draft.title?.trim()?.ifEmpty { null },
                    draft.note?.trim()?.ifEmpty { null }, location = draft.location,
                    extraPhotos = copied.drop(1).map { it.name }, audience = draft.audience)
                val updated = (listOf(memory) + current).sortedByDescending { it.createdAtMillis }
                try {
                    writeIndex(updated)
                } catch (_: IOException) {
                    return@withContext ImportResult.StorageFailed
                }
                committed = true
                state.value = updated
                ImportResult.Saved(memory, skipped)
            }
            if (outcome is ImportResult.Saved) events.tryEmit(outcome.memory)
            outcome
        } finally {
            if (!committed) copied.forEach { it.delete() }
        }
    }

    /** Same durability as [save]: the whole index is rewritten through a temporary file and moved into place. */
    override suspend fun setPlaceName(id: String, name: String): Boolean = lock.withLock {
        val current = state.value ?: return@withLock false
        val target = current.firstOrNull { it.id == id }
        if (target == null || target.location == null || target.placeName != null || name.isBlank()) return@withLock false
        val updated = current.map { if (it.id == id) it.copy(placeName = name.trim(), updatedAtMillis = now()) else it }
        val written = withContext(io) {
            try {
                writeIndex(updated)
                true
            } catch (_: IOException) {
                false
            }
        }
        if (written) state.value = updated
        written
    }

    /**
     * The exact address never changes [Memory.updatedAtMillis]: it does not sync, so finding one is not an edit to send.
     */
    override suspend fun setPlace(id: String, found: PlaceFound): Boolean = lock.withLock {
        val current = state.value ?: return@withLock false
        val target = current.firstOrNull { it.id == id }?.takeIf { it.location != null } ?: return@withLock false
        val name = found.name?.trim()?.takeIf { target.placeName == null && it.isNotEmpty() }
        val detail = found.detail?.trim()?.takeIf { target.placeDetail == null && it.isNotEmpty() }
        if (name == null && detail == null) return@withLock false
        val updated = current.map { memory ->
            if (memory.id != id) memory else memory.copy(placeName = name ?: memory.placeName, placeDetail = detail ?: memory.placeDetail,
                updatedAtMillis = if (name != null) now() else memory.updatedAtMillis)
        }
        val written = withContext(io) {
            try {
                writeIndex(updated)
                true
            } catch (_: IOException) {
                false
            }
        }
        if (written) state.value = updated
        written
    }

    /**
     * Cloud sync (UI16 C4) puts newer versions in: each memory replaces the one with its id (its photos stay as the
     * caller built them) or is added. Same durable write as [save]; nothing is deleted here.
     */
    override suspend fun applyRemote(memories: List<Memory>): Boolean = lock.withLock {
        val current = state.value ?: return@withLock false
        if (memories.isEmpty()) return@withLock true
        // Group edits may finish after sync planned its pass. Preserve the latest local groups under this lock.
        val existing = current.associateBy { it.id }
        val incoming = memories.associate { remote ->
            val local = existing[remote.id]
            remote.id to remote.copy(groups = local?.groups.orEmpty(), favorite = local?.favorite ?: false,
                placeDetail = local?.placeDetail?.takeIf { local.location == remote.location },
                capsule = local?.capsule, voice = local?.voice)
        }
        val updated = (current.map { incoming[it.id] ?: it } + incoming.values.filter { it.id !in existing })
            .sortedByDescending { it.createdAtMillis }
        val written = withContext(io) {
            try {
                writeIndex(updated)
                true
            } catch (_: IOException) {
                false
            }
        }
        if (written) state.value = updated
        written
    }

    override fun voice(memory: Memory): File? =
        memory.voice?.file?.takeIf(MemoryIndexCodec::isPlainName)?.let { File(photos, it) }?.takeIf { it.isFile }

    override suspend fun setVoice(id: String, recording: File?, millis: Long, wave: String): Boolean = lock.withLock {
        val current = state.value ?: return@withLock false
        val target = current.firstOrNull { it.id == id } ?: return@withLock false
        val name = recording?.let { "$id-voice-${now()}.m4a" }
        val written = withContext(io) {
            try {
                if (recording != null && name != null) {
                    photos.mkdirs()
                    recording.copyTo(File(photos, name), overwrite = true)
                }
                val voice = name?.let { VoiceNote(it, millis, wave) }
                writeIndex(current.map { if (it.id == id) it.copy(voice = voice, updatedAtMillis = now()) else it })
                // The earlier note's file goes only once the index no longer names it.
                target.voice?.file?.takeIf(MemoryIndexCodec::isPlainName)?.let { File(photos, it).delete() }
                recording?.delete()
                true
            } catch (_: IOException) {
                name?.let { File(photos, it).delete() }
                false
            }
        }
        if (written) state.value = current.map {
            if (it.id == id) it.copy(voice = name?.let { n -> VoiceNote(n, millis, wave) }, updatedAtMillis = now()) else it
        }
        written
    }

    override suspend fun setCapsule(id: String, capsule: Capsule?): Boolean = lock.withLock {
        val current = state.value ?: return@withLock false
        val target = current.firstOrNull { it.id == id } ?: return@withLock false
        if (target.capsule == capsule) return@withLock true
        val updated = current.map { if (it.id == id) it.copy(capsule = capsule) else it }
        val written = withContext(io) {
            try {
                writeIndex(updated)
                true
            } catch (_: IOException) {
                false
            }
        }
        if (written) state.value = updated
        written
    }

    override suspend fun setFavorite(id: String, favorite: Boolean): Boolean = lock.withLock {
        val current = state.value ?: return@withLock false
        val target = current.firstOrNull { it.id == id } ?: return@withLock false
        if (target.favorite == favorite) return@withLock true
        val updated = current.map { if (it.id == id) it.copy(favorite = favorite) else it }
        val written = withContext(io) {
            try {
                writeIndex(updated)
                true
            } catch (_: IOException) {
                false
            }
        }
        if (written) state.value = updated
        written
    }

    override suspend fun addPhoto(id: String, captureFile: String): Boolean = lock.withLock {
        val current = state.value ?: return@withLock false
        val target = current.firstOrNull { it.id == id } ?: return@withLock false
        val pending = captures.existing(captureFile) ?: return@withLock false
        // A video's poster is not the video (audit B3, 2026-11-18): appending it alone acknowledged the save and lost
        // the clip. Until a memory can take a second video, refuse and keep the capture (poster and clip) untouched.
        if (captures.videoFor(captureFile) != null) return@withLock false
        val used = target.photoFiles.toSet()
        val name = generateSequence(target.photoFiles.size) { it + 1 }.map { "${target.id}-$it.jpg" }.first { it !in used }
        val photo = File(photos, name)
        val updated = current.map {
            if (it.id == id) it.copy(extraPhotos = it.extraPhotos + name, updatedAtMillis = System.currentTimeMillis())
            else it
        }
        val written = withContext(io) {
            try {
                photos.mkdirs()
                writeDurably(photo) { out -> pending.inputStream().use { it.copyTo(out) } }
                writeIndex(updated)
                pending.delete()
                true
            } catch (_: IOException) {
                photo.delete()
                false
            }
        }
        if (written) state.value = updated
        written
    }

    override suspend fun setAudience(id: String, audience: Audience): Boolean = lock.withLock {
        val current = state.value ?: return@withLock false
        val target = current.firstOrNull { it.id == id } ?: return@withLock false
        if (target.audience == audience) return@withLock true
        val updated = current.map { if (it.id == id) it.copy(audience = audience) else it }
        val written = withContext(io) {
            try {
                writeIndex(updated)
                true
            } catch (_: IOException) {
                false
            }
        }
        if (written) state.value = updated
        written
    }

    override suspend fun setGroups(id: String, groups: Set<MemoryGroup>): Boolean = lock.withLock {
        val current = state.value ?: return@withLock false
        val target = current.firstOrNull { it.id == id } ?: return@withLock false
        if (target.groups == groups) return@withLock true
        val updated = current.map { if (it.id == id) it.copy(groups = groups.toSet()) else it }
        val written = withContext(io) {
            try {
                writeIndex(updated)
                true
            } catch (_: IOException) {
                false
            }
        }
        if (written) state.value = updated
        written
    }

    /**
     * UI17 C: the index is rewritten without the memory first (same durable write as [save]); only then are its photos
     * deleted. A failed index write changes nothing; a photo that cannot be deleted is an orphan the next [load]
     * removes. Cloud sync sees the memory gone from the index and deletes its copy (the ledger remembers it).
     */
    override suspend fun delete(id: String): Boolean = lock.withLock {
        val current = state.value ?: return@withLock false
        val target = current.firstOrNull { it.id == id } ?: return@withLock false
        val updated = current.filterNot { it.id == id }
        val written = withContext(io) {
            try {
                writeIndex(updated)
                target.storedFiles.filter(MemoryIndexCodec::isPlainName).forEach { File(photos, it).delete() }
                true
            } catch (_: IOException) {
                false
            }
        }
        if (written) state.value = updated
        written
    }

    /** Temporary file, flushed to disk, then moved over [target] in one step. */
    private fun writeDurably(target: File, write: (FileOutputStream) -> Unit) {
        val part = File(target.parentFile, target.name + ".part")
        try {
            FileOutputStream(part).use { out ->
                write(out)
                out.fd.sync()
            }
            replace(part, target)
        } finally {
            part.delete()
        }
    }
}
