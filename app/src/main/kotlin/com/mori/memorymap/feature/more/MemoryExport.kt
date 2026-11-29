package com.mori.memorymap.feature.more

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.memory.MemoryIndexCodec
import com.mori.memorymap.feature.memory.MemoryRepository
import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class MemoryArchive(val file: File, val memories: Int, val photos: Int, val missing: Int)

/** Local archive only. Paths are validated and image bytes are streamed, never decoded or loaded together in RAM. */
class MemoryExportRepository(
    private val memories: MemoryRepository,
    private val cache: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun prepare(): MemoryArchive = withContext(io) {
        val snapshot = memories.memories.value ?: throw IOException("memory store unavailable")
        if (!cache.isDirectory && !cache.mkdirs()) throw IOException("export cache unavailable")
        val target = File.createTempFile("mori-export-", ".zip", cache)
        var written = 0
        var missing = 0
        try {
            ZipOutputStream(target.outputStream().buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("memories.json"))
                zip.write(MemoryIndexCodec.encode(snapshot).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                for (memory in snapshot) {
                    currentCoroutineContext().ensureActive()
                    if (!memory.id.matches(Regex("[A-Za-z0-9_-]{1,64}"))) throw IOException("invalid memory id")
                    val files = memories.photos(memory).associateBy { it.name }
                    for (name in memory.photoFiles.distinct()) {
                        if (name.isBlank() || name == "." || name == ".." || name.any { it == '/' || it == '\\' || it == '\u0000' })
                            throw IOException("invalid photo name")
                        val photo = files[name]
                        if (photo == null || !photo.isFile) { missing++; continue }
                        zip.putNextEntry(ZipEntry("photos/${memory.id}/$name"))
                        photo.inputStream().use { input ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                zip.write(buffer, 0, count)
                            }
                        }
                        zip.closeEntry(); written++
                    }
                }
            }
            MemoryArchive(target, snapshot.size, written, missing)
        } catch (failure: Throwable) { target.delete(); throw failure }
    }

    suspend fun save(archive: MemoryArchive, open: () -> OutputStream?): Boolean = withContext(io) {
        try {
            val output = open() ?: return@withContext false
            output.use { sink -> archive.file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    sink.write(buffer, 0, count)
                }
                sink.flush()
            } }
            true
        } catch (_: IOException) { false } catch (_: SecurityException) { false }
    }
}

enum class ExportStep { Review, Preparing, Ready, Writing, Saved, Failed }
@Immutable
data class ExportUiState(val step: ExportStep = ExportStep.Review, val memories: Int = 0, val photos: Int = 0, val missing: Int = 0)

class MemoryExportViewModel(private val repository: MemoryExportRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) : ViewModel(scope) {
    private val mutable = MutableStateFlow(ExportUiState())
    val state: StateFlow<ExportUiState> = mutable.asStateFlow()
    private var archive: MemoryArchive? = null

    fun prepare() {
        if (mutable.value.step in setOf(ExportStep.Preparing, ExportStep.Writing)) return
        mutable.value = ExportUiState(ExportStep.Preparing)
        viewModelScope.launch {
            try {
                val prepared = repository.prepare()
                archive = prepared
                mutable.value = ExportUiState(ExportStep.Ready, prepared.memories, prepared.photos, prepared.missing)
            } catch (_: IOException) { mutable.value = ExportUiState(ExportStep.Failed)
            } catch (_: SecurityException) { mutable.value = ExportUiState(ExportStep.Failed) }
        }
    }
    fun save(open: () -> OutputStream?) {
        val prepared = archive ?: return
        if (mutable.value.step !in setOf(ExportStep.Ready, ExportStep.Failed)) return
        mutable.update { it.copy(step = ExportStep.Writing) }
        viewModelScope.launch {
            val saved = repository.save(prepared, open)
            mutable.update { it.copy(step = if (saved) ExportStep.Saved else ExportStep.Failed) }
        }
    }
}
