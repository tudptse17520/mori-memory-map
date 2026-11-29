package com.mori.memorymap.feature.settings

import android.content.Context
import java.io.File
import java.io.IOException
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The appearances of 1076:3828 in Figma order, plus Tối (UI20 4a, inferred: Figma draws only the first two). */
enum class Appearance {
    /** "Theo thiết bị": follow the system light/dark setting. The default. */
    System,

    /** "Sáng": the approved Mori look. */
    Light,

    /** "Tối": the dark palette. */
    Dark,
}

/** Whether [this] appearance draws the dark palette when the system is [systemDark]. Pure. */
fun Appearance.isDark(systemDark: Boolean): Boolean = when (this) {
    Appearance.System -> systemDark
    Appearance.Light -> false
    Appearance.Dark -> true
}

/** The saved appearance read back; anything unknown (an older or damaged file) is the default. Pure. */
fun appearanceOf(saved: String?): Appearance =
    Appearance.entries.firstOrNull { it.name == saved?.trim() } ?: Appearance.System

/**
 * The appearance choice on this device (a device preference like the onboarding progress, not an account's). One small
 * file in the app's private storage; backup and device transfer exclude every app file (UI20 S4). It is read once,
 * synchronously, before the first frame: the first frame must already have the right palette (no light flash in dark).
 */
class AppearanceStore(
    private val file: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val replace: (File, File) -> Unit = { part, target ->
        Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    },
) {
    private val state = MutableStateFlow(read())
    private val write = Mutex()
    val appearance: StateFlow<Appearance> = state.asStateFlow()

    /** Publish only after the file is replaced durably; failure leaves the old preference and palette intact. */
    suspend fun set(appearance: Appearance): Boolean = write.withLock {
        withContext(io) {
            val part = File(file.parentFile, file.name + ".part")
            try {
                file.parentFile?.mkdirs()
                FileOutputStream(part).use { stream ->
                    stream.write(appearance.name.toByteArray(Charsets.UTF_8))
                    stream.fd.sync()
                }
                replace(part, file)
                state.value = appearance
                true
            } catch (_: IOException) {
                false
            } catch (_: SecurityException) {
                false
            } finally {
                part.delete()
            }
        }
    }

    private fun read(): Appearance = try {
        appearanceOf(if (file.exists()) file.readText() else null)
    } catch (_: IOException) {
        Appearance.System
    }

    companion object {
        const val FILE_NAME = "appearance"

        @Volatile
        private var instance: AppearanceStore? = null

        fun of(context: Context): AppearanceStore = instance ?: synchronized(this) {
            instance ?: AppearanceStore(File(context.applicationContext.filesDir, FILE_NAME)).also { instance = it }
        }
    }
}
