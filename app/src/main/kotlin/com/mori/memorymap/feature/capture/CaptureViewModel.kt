package com.mori.memorymap.feature.capture

import com.mori.memorymap.feature.memory.awake
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.auth.AuthRepository
import com.mori.memorymap.feature.friends.Friend
import com.mori.memorymap.feature.friends.FriendProfile
import com.mori.memorymap.feature.friends.FriendsRepository
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.memory.CaptureStore
import com.mori.memorymap.feature.profile.profileHeaderOf
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Notices of the camera screen. */
enum class CaptureNotice { NoFrontCamera, CaptureFailed, VideoFailed, VideoTooShort, MicNeeded, MicBlocked }

@Immutable
data class CaptureUiState(
    /** A shutter press is being processed: the shutter shows Disabled and ignores taps. */
    val capturing: Boolean = false,
    /** The shutter is held and a clip is being recorded (owner request 2026-11-11); the ratio is locked meanwhile. */
    val recording: Boolean = false,
    /** The most recent saved memory, shown in Action/Gallery (State=Populated); null = State=Empty. */
    val latest: Memory? = null,
    val notice: CaptureNotice? = null,
    val noticeSerial: Int = 0,
    /** Name of a capture written and not yet handed to the preview (one-shot; see [CaptureViewModel.capturedHandled]). */
    val captured: String? = null,
    /** UI17 G top bar: accepted friends from the server (null: signed out, loading or not readable: no number shown). */
    val friendCount: Int? = null,
    /** UI17 G avatar: the account's initials (null: signed out → a person glyph). */
    val initials: String? = null,
    /** "Lịch sử" badge (owner request 2026-11-04): memories not seen in the Timeline yet. */
    val recentCount: Int = 0,
    /** Accepted friends for the "Bạn bè" drop-down (null: signed out, loading or not readable). */
    val friends: List<Friend>? = null,
    val friendProfiles: Map<String, FriendProfile> = emptyMap(),
    /** The photo's shape (Camera / Aspect Ratio Selection Panel 384:512); the preview card and the saved photo follow it. */
    val ratio: PhotoRatio = PhotoRatio.R3x4,
    /** Self-timer (owner request 2026-11-11): the shutter waits this long; not kept when the camera closes. */
    val timer: SelfTimer = SelfTimer.Off,
    val look: CameraLook = CameraLook.Original,
    val strength: Float = 1f,
    val booth: BoothMode = BoothMode.Single,
    val boothStyle: BoothStyle = BoothStyle(),
    val guides: Boolean = false,
)

/**
 * B.2 Camera state. The camera itself (CameraX) lives in the screen; this holds what must survive recreation and is
 * testable: one capture at a time, the written file handed over exactly once, failures leaving no file behind.
 */
class CaptureViewModel(
    private val memories: MemoryRepository,
    private val captures: CaptureStore,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val auth: AuthRepository? = null,
    private val friends: FriendsRepository? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val history: HistorySeen? = null,
    /** UI20 5: the saved photo ratio (none: 3:4, not kept). */
    private val ratios: PhotoRatioStore? = null,
) : ViewModel(scope) {
    private val local = MutableStateFlow(CaptureUiState(latest = memories.memories.value?.awake()?.firstOrNull()))
    val state: StateFlow<CaptureUiState> = local.asStateFlow()
    private var peopleJob: Job? = null

    init {
        viewModelScope.launch {
            if (history == null) {
                memories.memories.collect { list ->
                    local.update { it.copy(latest = list?.awake()?.firstOrNull(), recentCount = recentMemoryCount(list, clock())) }
                }
            } else {
                combine(memories.memories, history.seen) { list, seen -> list to seen }.collect { (list, seen) ->
                    history.baseline(list)
                    local.update { it.copy(latest = list?.awake()?.firstOrNull(), recentCount = unseenMemoryCount(list, seen)) }
                }
            }
        }
        refreshPeople()
        ratios?.let { store -> viewModelScope.launch { val saved = withContext(io) { store.read() }; local.update { it.copy(ratio = saved) } } }
    }

    /** Picks the photo's shape; the next capture is cropped to it. Kept for the next time the camera opens. */
    fun chooseRatio(ratio: PhotoRatio) {
        if (local.value.capturing || local.value.recording) return
        local.update { it.copy(ratio = ratio) }
        ratios?.let { store -> viewModelScope.launch { withContext(io) { store.write(ratio) } } }
    }

    /** Off → 3 s → 10 s → Off. */
    fun setTools(look: CameraLook, strength: Float, booth: BoothMode, guides: Boolean, plus: Boolean) {
        local.update { old -> if (old.capturing || old.recording) old else old.copy(
            look = if (look.plus && !plus) CameraLook.Original else look,
            strength = strength.coerceIn(0f, 1f), booth = if (booth.plus && !plus) BoothMode.Single else booth,
            guides = guides) }
    }

    fun cycleTimer() = local.update { it.copy(timer = it.timer.next()) }

    internal fun decorateBooth(style: BoothStyle) {
        local.update { if (it.capturing || it.recording) it else it.copy(boothStyle = style) }
    }

    /**
     * Reads the account's initials and the number of accepted friends (UI17 G). Signed out: nothing is read and the
     * bar shows the plain "Bạn bè" pill and a person glyph. A failed read keeps the number hidden (never a guess).
     */
    fun refreshPeople() {
        val auth = auth ?: return
        viewModelScope.launch {
            if (!auth.hasActiveSession()) {
                local.update { it.copy(friendCount = null, initials = null, friends = null, friendProfiles = emptyMap()) }
                return@launch
            }
            val initials = auth.account()?.let { profileHeaderOf(it).initials.ifEmpty { null } }
            local.update { it.copy(initials = initials) }
            val list = when (val result = friends?.overview()) {
                is FriendsResult.Ok -> result.value.friends
                else -> null
            }
            local.update { it.copy(friendCount = list?.size, friends = list) }
        }
    }

    internal fun watchFriendAvatars(open: Boolean) {
        peopleJob?.cancel()
        peopleJob = if (open && friends != null) viewModelScope.launch {
            local.map { state -> state.friends.orEmpty().map(Friend::uid).toSet() }.distinctUntilChanged()
                .collectLatest { people ->
                    local.update { state -> state.copy(friendProfiles = state.friendProfiles.filterKeys { it in people }) }
                    if (people.isNotEmpty()) friends.profiles(people).collect { profiles ->
                        local.update { state -> state.copy(friendProfiles = profiles) }
                    }
                }
        } else null
    }

    fun photo(memory: Memory): File? = memories.photo(memory)

    /** Shutter pressed: true when a capture may start (none running). */
    fun startCapture(): Boolean {
        var started = false
        local.update { if (it.capturing || it.recording) it else it.copy(capturing = true).also { started = true } }
        return started
    }

    /**
     * Writes the captured image with [write] into a new pending file. Success hands the file name to the screen;
     * failure (or cancellation) deletes the partial file and shows a notice.
     */
    fun store(write: suspend (File) -> Unit) {
        viewModelScope.launch { storePending(write) }
    }

    /** The booth runs in the screen's scope so leaving the camera discards an unfinished strip. */
    internal suspend fun storePending(write: suspend (File) -> Unit) {
        val file = captures.newFile()
        try {
            withContext(io) { write(file) }
            check(file.isFile && file.length() > 0)
            local.update { it.copy(capturing = false, captured = file.name) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            file.delete()
            local.update { it.copy(capturing = false) }
            throw e
        } catch (_: Exception) {
            file.delete()
            captureFailed()
        }
    }

    /** The shutter is held: a new pending clip when recording may start (no photo or clip in progress), else null. */
    fun startVideo(): File? {
        var started = false
        local.update { if (it.capturing || it.recording) it else it.copy(recording = true).also { started = true } }
        return if (started) captures.newVideoFile() else null
    }

    /**
     * The recording ended. A clip that failed, or one shorter than [VIDEO_MIN_MILLIS] (a slip of the finger), is
     * deleted with a notice; otherwise its first frame is written with [poster] and that photo is handed to the screen,
     * the clip beside it. Any failure leaves neither file behind.
     */
    fun videoFinished(video: File, ok: Boolean, millis: Long, poster: suspend (File, File) -> Unit) {
        if (!ok || millis < VIDEO_MIN_MILLIS) {
            video.delete()
            val notice = if (ok) CaptureNotice.VideoTooShort else CaptureNotice.VideoFailed
            local.update { it.copy(recording = false, notice = notice, noticeSerial = it.noticeSerial + 1) }
            return
        }
        local.update { it.copy(recording = false, capturing = true) }
        viewModelScope.launch {
            val photo = captures.posterFor(video)
            val written = try {
                withContext(io) { poster(video, photo) }
                photo.isFile && photo.length() > 0
            } catch (e: kotlinx.coroutines.CancellationException) {
                photo.delete()
                video.delete()
                throw e
            } catch (_: Exception) {
                false
            }
            if (written) {
                local.update { it.copy(capturing = false, captured = photo.name) }
            } else {
                photo.delete()
                video.delete()
                local.update {
                    it.copy(capturing = false, notice = CaptureNotice.VideoFailed, noticeSerial = it.noticeSerial + 1)
                }
            }
        }
    }

    fun captureFailed() = local.update {
        it.copy(capturing = false, notice = CaptureNotice.CaptureFailed, noticeSerial = it.noticeSerial + 1)
    }

    fun capturedHandled(name: String) = local.update { if (it.captured == name) it.copy(captured = null) else it }

    fun notice(notice: CaptureNotice) = local.update { it.copy(notice = notice, noticeSerial = it.noticeSerial + 1) }

    fun noticeShown(serial: Int) = local.update { if (it.noticeSerial == serial) it.copy(notice = null) else it }
}
