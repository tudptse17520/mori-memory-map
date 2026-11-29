package com.mori.memorymap.feature.friends

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import com.mori.memorymap.designsystem.MoriMotion
import java.util.Locale
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleStartEffect
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriTypography
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@Composable
internal fun rememberChatAttachments(vm: ChatViewModel, sending: Boolean, closeMenu: () -> Unit): Pair<() -> Unit, () -> Unit> {
    val context = LocalContext.current
    var photoFile by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmPhoto by rememberSaveable { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        confirmPhoto = ok && photoFile != null
        if (!confirmPhoto) { photoFile?.let { File(it).delete() }; photoFile = null }
    }
    fun openCamera() {
        runCatching {
            val dir = File(context.cacheDir, "chat-camera").apply { mkdirs() }
            val file = File.createTempFile("capture-", ".jpg", dir)
            photoFile = file.path
            camera.launch(FileProvider.getUriForFile(context, context.packageName + ".share", file))
        }.onFailure { photoFile?.let { File(it).delete() }; photoFile = null; vm.photoFailed() }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) openCamera() else vm.photoFailed()
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) recording = true else vm.photoFailed()
    }
    if (confirmPhoto) {
        fun discard() { confirmPhoto = false; photoFile?.let { File(it).delete() }; photoFile = null }
        val file = photoFile?.let(::File)
        val image by produceState<ByteArray?>(null, file) {
            if (file != null) {
                value = withContext(Dispatchers.IO) { chatPhotoBytes(context, android.net.Uri.fromFile(file)) }
                if (value == null) { vm.photoFailed(); discard() }
            }
        }
        ChatPanel(::discard, "chat-voice") {
            Thumbnail(image, Modifier.heightIn(max = 210.dp))
            ChatAction(stringResource(R.string.chat_send_photo), enabled = !sending && image != null) {
                image?.let(vm::sendPhoto)
                discard()
            }
            ChatAction(stringResource(android.R.string.cancel), onClick = ::discard)
        }
    }
    if (recording) VoiceRecorder(vm, sending) { recording = false }
    return Pair({
        closeMenu()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) openCamera()
        else cameraPermission.launch(Manifest.permission.CAMERA)
    }, {
        closeMenu()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) recording = true
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    })
}

@Suppress("DEPRECATION")
@Composable
private fun VoiceRecorder(vm: ChatViewModel, sending: Boolean, dismiss: () -> Unit) {
    val context = LocalContext.current
    val file = remember { File(context.cacheDir, "voice-" + UUID.randomUUID() + ".m4a") }
    val id = remember { UUID.randomUUID().toString() }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var started by remember { mutableLongStateOf(0L) }
    var elapsed by remember { mutableLongStateOf(0L) }
    val bars = remember { mutableStateListOf<Float>() }
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    fun stop() {
        val mic = recorder ?: return
        recorder = null
        try {
            mic.stop()
            val duration = MediaMetadataRetriever().use {
                it.setDataSource(file.path)
                it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            } ?: 0L
            require(duration > 0 && file.length() > 0)
            elapsed = duration
            ready = true
        } catch (_: Exception) { error = true } finally { mic.release() }
    }
    LifecycleStartEffect(file) { onStopOrDispose { stop() } }
    DisposableEffect(file) { onDispose { recorder?.release(); recorder = null; file.delete() } }
    LaunchedEffect(started, recorder) {
        while (recorder != null) {
            elapsed = SystemClock.elapsedRealtime() - started
            val amplitude = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
            if (bars.size == 40) bars.removeAt(0)
            bars.add(kotlin.math.sqrt(amplitude.coerceIn(0,32767) / 32767f))
            delay(100)
        }
    }
    ChatPanel({ if (!sending) dismiss() }, "chat-attachment-preview") {
        val theme = LocalChatTheme.current
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.chat_voice), color = theme.panelInk, style = MoriTypography.h2)
            val seconds = elapsed / 1000
            Text("%d:%02d".format(seconds / 60, seconds % 60), color = theme.panelInk, style = MoriTypography.title)
        }
        Canvas(Modifier.fillMaxWidth().height(74.dp).clip(RoundedCornerShape(18.dp))
            .background(theme.panelAccent.copy(alpha = .10f)).padding(horizontal = 14.dp)) {
            val step = size.width / 40
            for (i in 0 until 40) {
                val height = 2.dp.toPx() + (bars.getOrNull(i - (40 - bars.size)) ?: 0f) * size.height * .38f
                val x = (i + .5f) * step
                drawLine(theme.panelInk.copy(alpha = if (recorder != null) .85f else .56f),
                    Offset(x, center.y - height), Offset(x, center.y + height), step * .45f, StrokeCap.Round)
            }
        }
        if (error) Text(stringResource(R.string.chat_voice_error), color = theme.panelInk)
        if (ready) {
            val state by vm.state.collectAsState()
            state.sendFailure?.let { Text(stringResource(friendsFailureText(it)), color = theme.panelInk) }
            VoicePlayback(id, elapsed, theme.panelInk) { dest -> withContext(Dispatchers.IO) { file.copyTo(dest, overwrite = true) }; Unit }
            ChatAction(stringResource(R.string.chat_send), enabled = !sending) { vm.sendVoice(id, file, elapsed, dismiss) }
        } else if (recorder != null) ChatAction(stringResource(R.string.chat_stop), onClick = ::stop)
        else ChatAction(stringResource(R.string.chat_record)) {
            val mic = MediaRecorder()
            try {
                mic.setAudioSource(MediaRecorder.AudioSource.MIC)
                mic.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                mic.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                mic.setAudioEncodingBitRate(24000)
                mic.setAudioSamplingRate(22050)
                mic.setOutputFile(file.path)
                mic.prepare()
                mic.start()
                error = false
                started = SystemClock.elapsedRealtime()
                recorder = mic
            } catch (_: Exception) { mic.release(); file.delete(); error = true }
        }
        ChatAction(stringResource(android.R.string.cancel), enabled = !sending, onClick = dismiss)
    }
}

internal class VoicePlaybackGroup {
    private var active: Any? = null
    private var pauseActive: (() -> Unit)? = null

    fun start(key: Any, pause: () -> Unit) {
        if (active !== key) pauseActive?.invoke()
        active = key
        pauseActive = pause
    }

    fun clear(key: Any) {
        if (active === key) {
            active = null
            pauseActive = null
        }
    }
}

internal val LocalVoicePlaybackGroup = staticCompositionLocalOf<VoicePlaybackGroup?> { null }

@Composable
internal fun VoicePlayback(id: String, duration: Long, ink: Color, onHold: (() -> Unit)? = null, load: suspend (File) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var player by remember(id) { mutableStateOf<MediaPlayer?>(null) }
    var work by remember(id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var loading by remember(id) { mutableStateOf(false) }
    var failed by remember(id) { mutableStateOf(false) }
    var playing by remember(id) { mutableStateOf(false) }
    var position by rememberSaveable(id) { mutableIntStateOf(0) }
    var length by remember(id) { mutableLongStateOf(duration.coerceAtLeast(0)) }
    val group = LocalVoicePlaybackGroup.current
    val playerKey = remember(id) { Any() }
    fun release() {
        work?.cancel()
        work = null
        player?.release()
        player = null
        loading = false
        playing = false
        group?.clear(playerKey)
    }
    fun rememberPosition() {
        if (playing) runCatching { player?.currentPosition }.getOrNull()?.let { position = it }
    }
    fun pause() {
        if (loading) release()
        else {
            rememberPosition()
            if (runCatching { player?.pause() }.isFailure) release()
            playing = false
            group?.clear(playerKey)
        }
    }
    fun play(prepared: MediaPlayer) {
        if (runCatching { prepared.start() }.isSuccess) playing = true
        else { failed = true; release() }
    }
    LifecycleStartEffect(playerKey) { onStopOrDispose { rememberPosition(); release() } }
    LaunchedEffect(playing) { while (playing) { rememberPosition(); delay(90) } }
    val label = when {
        loading -> R.string.friends_loading
        playing -> R.string.chat_voice_pause_action
        position > 0 -> R.string.chat_voice_resume_action
        else -> R.string.chat_voice_play_action
    }
    val action = stringResource(label)
    val progress = if (length > 0) (position.toFloat() / length).coerceIn(0f, 1f) else 0f
    val glyph by androidx.compose.animation.core.animateFloatAsState(if (playing) 1f else 0f, MoriMotion.stiff(), label = "voiceGlyph")
    Row(Modifier.widthIn(max = 236.dp).heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(ink.copy(alpha = .14f))
            .combinedClickable(role = Role.Button, enabled = !loading, onLongClick = onHold, onClick = {
                if (playing) pause() else {
                    group?.start(playerKey, ::pause)
                    val prepared = player
                    if (prepared != null) play(prepared) else {
                        failed = false
                        loading = true
                        work = scope.launch {
                            val file = File(context.cacheDir, "play-" + UUID.randomUUID() + ".m4a")
                            try {
                                load(file)
                                val p = MediaPlayer()
                                player = p
                                p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                                file.inputStream().use { p.setDataSource(it.fd) }
                                p.setOnPreparedListener {
                                    if (player === p) {
                                        length = p.duration.toLong().takeIf { it > 0 } ?: length
                                        if (position > 0 && position < length) {
                                            p.setOnSeekCompleteListener {
                                                if (player === p) { loading = false; p.setOnSeekCompleteListener(null); play(p) }
                                            }
                                            p.seekTo(position)
                                        } else { loading = false; play(p) }
                                    }
                                }
                                p.setOnCompletionListener { if (player === p) { position = 0; release() } }
                                p.setOnErrorListener { _, _, _ -> if (player === p) { failed = true; release() }; true }
                                p.prepareAsync()
                            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                            catch (_: Exception) { failed = true; release() }
                            finally { file.delete() }
                        }
                    }
                }
            }).semantics { contentDescription = action }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(20.dp)) {
                val blend = glyph.coerceIn(0f, 1f)
                val triangle = Path().apply {
                    moveTo(size.width * .28f, size.height * .12f)
                    lineTo(size.width * .85f, size.height * .5f)
                    lineTo(size.width * .28f, size.height * .88f)
                    close()
                }
                drawPath(triangle, ink, alpha = (1f - blend) * if (loading) .42f else 1f)
                for (x in listOf(.34f, .66f)) {
                    drawLine(ink, Offset(size.width * x, size.height * .22f), Offset(size.width * x, size.height * .78f),
                        2.5.dp.toPx(), StrokeCap.Round, alpha = blend)
                }
            }
        }
        Column(Modifier.weight(1f).widthIn(min = 82.dp)) {
            Canvas(Modifier.fillMaxWidth().height(25.dp).semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
            }) {
                val count = 24
                val spacing = size.width / count
                for (index in 0 until count) {
                    val bar = size.height * VoiceProgressBars[index] / 20f
                    val x = spacing * (index + .5f)
                    val color = if (index / count.toFloat() < progress) ink else ink.copy(alpha = .34f)
                    drawLine(color, Offset(x, center.y - bar / 2f), Offset(x, center.y + bar / 2f),
                        minOf(spacing * .48f, 2.5.dp.toPx()), StrokeCap.Round)
                }
            }
            val seconds = (if (position == 0 && !playing) (length + 999) / 1000 else position.toLong() / 1000)
            Text(String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60),
                color = ink, style = MoriTypography.caption)
        }
    }
    if (failed) Text(stringResource(R.string.chat_voice_error), color = ink, style = MoriTypography.caption)
}

private val VoiceProgressBars = intArrayOf(5, 8, 12, 7, 16, 13, 9, 4, 6, 15, 19, 10, 12, 7, 4, 13, 17, 10, 15, 5, 10, 13, 7, 4)
