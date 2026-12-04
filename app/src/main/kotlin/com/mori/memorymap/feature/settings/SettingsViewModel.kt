package com.mori.memorymap.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.auth.AuthRepository
import com.mori.memorymap.feature.cloud.SyncStatus
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a Settings row leads: Figma reactions of Support 45 Settings 42:1781 (UI14 C2, targets built in UI15 C). */
enum class SettingsTarget {
    /** No prototype reaction: not a button. */
    None,

    /** Row/Nhập ảnh → C.3 Import Photos 32:1023 (built in UI14 B). */
    Import,

    /** Row/Giao diện → Appearance preference 1076:3828. */
    Appearance,

    /** Row/Thông báo and Row/Vị trí → 47 Permission Settings 42:1912. */
    Permissions,

    /** Row/Quyền riêng tư → 46 Privacy 42:1854. */
    Privacy,

    /** Row/Đồng bộ ký ức (UI16 D1, no Figma row: inferred) → the sync screen. */
    Sync,

    /** Row/Trợ giúp → Support / Help + FAQ 531:563 / 531:604 (UI20 5). */
    Help,

    /** Row/Giới thiệu → the open-source notices (UI20 8). */
    About,

    /** Row/Thông báo → Settings / Streak / Notification preferences 472:75 (UI20.F). */
    Reminders,
}

/** The ten rows of 42:1781 in Figma order, with their targets, and UI16's Đồng bộ ký ức after Tài khoản (inferred). */
enum class SettingsRow(val target: SettingsTarget) {
    Account(SettingsTarget.None),
    Sync(SettingsTarget.Sync),
    Appearance(SettingsTarget.Appearance),
    Notifications(SettingsTarget.Reminders),
    AutoFind(SettingsTarget.None),
    Location(SettingsTarget.Permissions),
    /** UI17 D (owner decision; no Figma row: inferred): place-name lookups on/off, toggled in place. */
    PlaceNames(SettingsTarget.None),
    Import(SettingsTarget.Import),
    Privacy(SettingsTarget.Privacy),
    Storage(SettingsTarget.None),
    Help(SettingsTarget.Help),
    About(SettingsTarget.About),
}

@Immutable
data class SettingsUiState(
    /** The signed-in account's email (Row/Tài khoản), null when the provider has none. */
    val email: String? = null,
    /** Bytes of the memories stored on this device (Row/Dung lượng), null while measuring. */
    val storageBytes: Long? = null,
    /** Bytes of Mori's temporary files that can be cleared (Dung lượng sheet), null while measuring. */
    val cacheBytes: Long? = null,
    /** BuildConfig.VERSION_NAME (Row/Giới thiệu). */
    val version: String = "",
    /** Signed out here: the host leaves Settings. */
    val signedOut: Boolean = false,
    /** Row/Đồng bộ ký ức (UI16 D1): off by default. */
    val sync: SyncStatus = SyncStatus.Off,
    /** Owner 2026-12-03 (Dung lượng redesign): what the memories are made of, and the phone's space. */
    val breakdown: StorageBreakdown? = null,
    /** Bytes the last "Dọn" freed (for its animation); null before any clean-up. */
    val freedBytes: Long? = null,
)

/** Mori's memories by kind, and the phone's free and total space (bytes). */
@Immutable
data class StorageBreakdown(val photos: Long, val videos: Long, val data: Long, val deviceFree: Long, val deviceTotal: Long) {
    val memories get() = photos + videos + data
}

/** Sorts the files under [dir] into photos, videos and the rest (index, voice, other). Pure JVM. */
fun storageKinds(dir: File): Triple<Long, Long, Long> {
    var photos = 0L; var videos = 0L; var data = 0L
    dir.walkTopDown().filter { it.isFile }.forEach { f ->
        when (f.extension.lowercase()) {
            "jpg", "jpeg", "png", "webp", "heic" -> photos += f.length()
            "mp4", "mov", "webm", "3gp" -> videos += f.length()
            else -> data += f.length()
        }
    }
    return Triple(photos, videos, data)
}

/** Total size of the regular files under [dir] (0 when it does not exist). Pure JVM. */
fun directorySize(dir: File): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

/** Temporary folders never cleared: a photo or voice note still being made lives there until it is saved. */
val KeptCacheFolders = setOf("capture", "voice")

/** What "Dọn bộ nhớ tạm" may remove under [cacheDir]: everything but [KeptCacheFolders]. Pure JVM. */
fun clearableCache(cacheDir: File): List<File> = cacheDir.listFiles()?.filter { it.name !in KeptCacheFolders }.orEmpty()

/**
 * "2.4 GB" as Figma writes it (one decimal, a point, binary units; inferred): B under 1 KB, then KB, MB, GB.
 */
fun formatStorage(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes / 1024.0
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return String.format(Locale.ROOT, "%.1f %s", value, units[unit])
}

/**
 * Support 45 Settings (UI14 C). Every value shown is real: the account's email, the size of the memories on this
 * device, the build's version. [signOut] keeps the UI06 behaviour (session ended, memories kept, guest Memory Map).
 */
class SettingsViewModel(
    private val auth: AuthRepository,
    private val memoriesDir: File,
    version: String,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val io: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
    /** UI16 D1: the live sync status (none: always "Tắt"). */
    syncStatus: StateFlow<SyncStatus>? = null,
    /** UI17 D: the place-name choice (none: the row says "Tắt" and does nothing). */
    private val placeNames: com.mori.memorymap.feature.memory.PlaceNameControl? = null,
    /** UI20 4a: the saved appearance (none: the default, Theo thiết bị). */
    appearance: StateFlow<Appearance>? = null,
    /** The app's temporary files (Dung lượng sheet, 2026-11-16); none: nothing to clear. */
    private val cacheDir: File? = null,
) : ViewModel(scope) {
    /** Row/Giao diện's line. */
    val appearance: StateFlow<Appearance> = appearance ?: MutableStateFlow(Appearance.System)

    /** UI17 D: the Settings switch for place names. */
    val placeNameConsent: StateFlow<com.mori.memorymap.feature.memory.PlaceNameConsent> = placeNames?.consent
        ?: MutableStateFlow(com.mori.memorymap.feature.memory.PlaceNameConsent.Denied)

    fun togglePlaceNames() {
        val control = placeNames ?: return
        control.decide(control.consent.value != com.mori.memorymap.feature.memory.PlaceNameConsent.Allowed)
    }

    private val local = MutableStateFlow(SettingsUiState(version = version))
    val state: StateFlow<SettingsUiState> = local.asStateFlow()

    init {
        viewModelScope.launch {
            val email = auth.account()?.email
            val bytes = withContext(io) { directorySize(memoriesDir) }
            local.update { it.copy(email = email, storageBytes = bytes) }
            val breakdown = withContext(io) {
                val (photos, videos, data) = storageKinds(memoriesDir)
                val stat = runCatching { android.os.StatFs(memoriesDir.path) }.getOrNull()
                StorageBreakdown(photos, videos, data, stat?.availableBytes ?: 0L, stat?.totalBytes ?: 0L)
            }
            local.update { it.copy(breakdown = breakdown) }
            measureCache()
        }
        syncStatus?.let { flow -> viewModelScope.launch { flow.collect { status -> local.update { it.copy(sync = status) } } } }
    }

    private suspend fun measureCache() {
        val dir = cacheDir ?: return local.update { it.copy(cacheBytes = 0) }
        val bytes = withContext(io) { clearableCache(dir).sumOf { directorySize(it) } }
        local.update { it.copy(cacheBytes = bytes) }
    }

    /** "Dọn bộ nhớ tạm": shared copies, exports and the like; never memories, never a capture in progress. */
    fun clearCache() {
        val dir = cacheDir ?: return
        val before = local.value.cacheBytes ?: 0L
        local.update { it.copy(cacheBytes = null, freedBytes = null) }
        viewModelScope.launch {
            withContext(io) { clearableCache(dir).forEach { it.deleteRecursively() } }
            measureCache()
            local.update { it.copy(freedBytes = (before - (it.cacheBytes ?: 0L)).coerceAtLeast(0L)) }
        }
    }

    fun signOut() {
        auth.signOut()
        local.update { it.copy(signedOut = true) }
    }
}
