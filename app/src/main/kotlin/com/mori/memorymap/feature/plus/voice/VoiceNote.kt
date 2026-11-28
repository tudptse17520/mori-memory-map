package com.mori.memorymap.feature.plus.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.memory.Memory
import java.io.File
import kotlin.math.ln
import kotlin.math.max
import kotlinx.coroutines.delay

/** The longest spoken note. */
const val VOICE_MAX_MILLIS = 60_000L

/** How many bars a note's waveform keeps. */
const val VOICE_BARS = 48

/**
 * The waveform of a recording: [samples] (the recorder's peak level, 0…32767, a few per second) grouped into [bars]
 * bars, each its loudest moment on a log scale, as one digit 1–9 per bar (0 only for silence). Pure.
 */
fun voiceWave(samples: List<Int>, bars: Int = VOICE_BARS): String {
    if (samples.isEmpty()) return ""
    val per = max(1.0, samples.size / bars.toDouble())
    val peaks = (0 until minOf(bars, samples.size)).map { b ->
        val from = (b * per).toInt()
        val to = minOf(samples.size, ((b + 1) * per).toInt().coerceAtLeast(from + 1))
        samples.subList(from, to).maxOrNull() ?: 0
    }
    return peaks.joinToString("") { p ->
        if (p <= 0) "0" else (1 + (ln(1.0 + p) / ln(32768.0) * 8.999).toInt()).coerceIn(1, 9).toString()
    }
}

/** "0:07", "1:00". Pure. */
fun voiceTime(millis: Long): String {
    val s = (millis / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

private enum class Stage { Idle, Recording, Review }

/**
 * "Nhật ký giọng nói" (Mori+, owner request 2026-11-13): the memory told in one's own voice, up to a minute, kept on
 * the device only. Without a note: "Kể lại bằng giọng nói". Recording: a microphone that breathes with the voice and a
 * live waveform. Afterwards: listen, keep or record again. With a note: play it, the waveform lighting up as it goes.
 */
@Composable
fun VoiceNoteCard(memory: Memory, voiceFile: (Memory) -> File?, onSave: (File, Long, String, (Boolean) -> Unit) -> Unit,
                  onRemove: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    var stage by remember(memory.id) { mutableStateOf(Stage.Idle) }
    var recording by remember { mutableStateOf<File?>(null) }
    val samples = remember { mutableStateListOf<Int>() }
    var elapsed by remember { mutableLongStateOf(0L) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var denied by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }

    fun stop() {
        recorder?.let { r -> runCatching { r.stop() }; r.release() }
        recorder = null
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        stage = if (recording?.let { it.isFile && it.length() > 0 } == true && elapsed >= 800) Stage.Review else Stage.Idle
    }
    fun start() {
        val dir = File(context.cacheDir, "voice").also { it.mkdirs() }
        val file = File(dir, "note-${System.currentTimeMillis()}.m4a")
        val r = (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(44_100)
            setAudioEncodingBitRate(64_000)
            setMaxDuration(VOICE_MAX_MILLIS.toInt())
            setOutputFile(file.path)
        }
        if (runCatching { r.prepare(); r.start() }.isFailure) { r.release(); return }
        recording?.delete()
        recording = file
        recorder = r
        samples.clear()
        elapsed = 0
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        stage = Stage.Recording
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) start()
    }
    fun begin() {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
        else ask.launch(Manifest.permission.RECORD_AUDIO)
    }
    // While recording: the level a few times a second, the time, the minute's limit.
    LaunchedEffect(stage) {
        if (stage != Stage.Recording) return@LaunchedEffect
        val started = System.currentTimeMillis()
        while (stage == Stage.Recording) {
            delay(70)
            val r = recorder ?: break
            samples += runCatching { r.maxAmplitude }.getOrDefault(0)
            elapsed = System.currentTimeMillis() - started
            if (elapsed >= VOICE_MAX_MILLIS) { stop(); break }
        }
    }
    DisposableEffect(Unit) { onDispose { recorder?.let { runCatching { it.stop() }; it.release() }; recording?.takeIf { stage != Stage.Idle }?.delete() } }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MoriColorPrimitives.softWarm.copy(alpha = 0.55f)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.voice_title), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText,
            style = MoriTypography.title)
        val note = memory.voice
        when {
            stage == Stage.Recording -> {
                val level = samples.lastOrNull() ?: 0
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    MicButton(recording = true, level = level) { stop() }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LiveWave(samples)
                        Text(voiceTime(elapsed) + " / " + voiceTime(VOICE_MAX_MILLIS), color = MoriColorPrimitives.globalSecondaryText,
                            style = MoriTypography.caption)
                    }
                }
                Text(stringResource(R.string.voice_recording), color = MoriColorPrimitives.warm, style = MoriTypography.caption,
                    fontWeight = FontWeight.SemiBold)
            }
            stage == Stage.Review -> {
                val wave = remember(samples.size) { voiceWave(samples.toList()) }
                Player(recording, elapsed, wave)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(stringResource(R.string.voice_keep), primary = true, Modifier.weight(1f)) {
                        val file = recording ?: return@Button
                        onSave(file, elapsed, wave) { ok -> if (ok) { recording = null; stage = Stage.Idle } }
                    }
                    Button(stringResource(R.string.voice_again), primary = false, Modifier.weight(1f)) { begin() }
                }
                Text(stringResource(R.string.voice_cancel), Modifier.clickable(role = Role.Button) {
                    recording?.delete(); recording = null; stage = Stage.Idle
                }.padding(4.dp), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
            }
            note != null -> {
                Player(voiceFile(memory), note.millis, note.wave)
                if (confirmRemove) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(stringResource(R.string.voice_remove_yes), primary = true, Modifier.weight(1f)) { confirmRemove = false; onRemove() }
                        Button(stringResource(R.string.voice_remove_no), primary = false, Modifier.weight(1f)) { confirmRemove = false }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(R.string.voice_again), Modifier.clickable(role = Role.Button) { begin() }.padding(4.dp),
                            color = MoriColorPrimitives.warm, style = MoriTypography.caption, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.voice_remove), Modifier.clickable(role = Role.Button) { confirmRemove = true }.padding(4.dp),
                            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
                    }
                }
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    MicButton(recording = false, level = 0) { begin() }
                    Text(stringResource(if (denied) R.string.voice_denied else R.string.voice_invite), Modifier.weight(1f),
                        color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                }
            }
        }
    }
}

/** The microphone: warm, breathing with the voice while recording (a stop square), round and still otherwise. */
@Composable
private fun MicButton(recording: Boolean, level: Int, onClick: () -> Unit) {
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(level, recording) {
        if (recording) pulse.animateTo(1f + (level / 32767f).coerceIn(0f, 1f) * 0.35f, spring(dampingRatio = 0.6f, stiffness = 900f))
        else pulse.snapTo(1f)
    }
    val label = stringResource(if (recording) R.string.voice_stop else R.string.voice_start)
    Box(Modifier.size(64.dp).semantics { contentDescription = label }.clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(64.dp).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value; alpha = if (recording) 0.25f else 0f }
            .clip(CircleShape).background(MoriColorPrimitives.warm))
        Box(Modifier.size(52.dp).clip(CircleShape).background(MoriColorPrimitives.warmFill), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(22.dp).clearAndSetSemantics { }) {
                if (recording) drawRoundRect(Color.White, cornerRadius = CornerRadius(4.dp.toPx()))
                else {
                    val w = size.width
                    drawRoundRect(Color.White, Offset(w * 0.32f, 0f), Size(w * 0.36f, w * 0.62f), CornerRadius(w * 0.18f))
                    drawArc(Color.White, 0f, 180f, false, Offset(w * 0.16f, w * 0.22f), Size(w * 0.68f, w * 0.56f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    drawLine(Color.White, Offset(w / 2, w * 0.78f), Offset(w / 2, w), 2.dp.toPx())
                }
            }
        }
    }
}

/** The last few seconds of the voice as bars, newest on the right. */
@Composable
private fun LiveWave(samples: List<Int>) {
    val colour = MoriColorPrimitives.warm
    Canvas(Modifier.fillMaxWidth().height(40.dp).clearAndSetSemantics { }) {
        val bars = 40
        val gap = size.width / bars
        val recent = samples.takeLast(bars)
        recent.forEachIndexed { i, v ->
            val h = (size.height * (0.08f + 0.92f * (ln(1.0 + v) / ln(32768.0)).toFloat())).coerceAtMost(size.height)
            val x = size.width - (recent.size - i) * gap + gap * 0.2f
            drawRoundRect(colour, Offset(x, (size.height - h) / 2f), Size(gap * 0.6f, h), CornerRadius(gap * 0.3f))
        }
    }
}

/** Play/pause with the waveform lighting up as the note plays, and the time. */
@Composable
private fun Player(file: File?, millis: Long, wave: String) {
    var player by remember(file) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(file) { mutableStateOf(false) }
    val progress = remember(file) { mutableFloatStateOf(0f) }
    DisposableEffect(file) { onDispose { player?.release(); player = null } }
    LaunchedEffect(playing) {
        while (playing) {
            withFrameMillis { }
            val p = player ?: break
            progress.floatValue = runCatching { p.currentPosition / max(1f, p.duration.toFloat()) }.getOrDefault(0f)
        }
    }
    val label = stringResource(if (playing) R.string.voice_pause else R.string.voice_play)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(MoriColorPrimitives.warmFill).semantics { contentDescription = label }
            .clickable(enabled = file != null, role = Role.Button) {
                val p = player ?: runCatching { MediaPlayer().apply { setDataSource(file!!.path); prepare() } }.getOrNull()?.also { mp ->
                    player = mp
                    mp.setOnCompletionListener { playing = false; progress.floatValue = 0f }
                } ?: return@clickable
                if (p.isPlaying) { p.pause(); playing = false } else { p.start(); playing = true }
            }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(18.dp).clearAndSetSemantics { }) {
                if (playing) {
                    drawRect(Color.White, Offset(size.width * 0.12f, 0f), Size(size.width * 0.26f, size.height))
                    drawRect(Color.White, Offset(size.width * 0.62f, 0f), Size(size.width * 0.26f, size.height))
                } else {
                    drawPath(androidx.compose.ui.graphics.Path().apply {
                        moveTo(size.width * 0.18f, 0f); lineTo(size.width, size.height / 2f); lineTo(size.width * 0.18f, size.height); close()
                    }, Color.White)
                }
            }
        }
        val lit = MoriColorPrimitives.warm
        val dim = MoriColorPrimitives.warm.copy(alpha = 0.25f)
        Canvas(Modifier.weight(1f).height(40.dp).clearAndSetSemantics { }) {
            val levels = wave.ifEmpty { "3".repeat(VOICE_BARS) }
            val gap = size.width / levels.length
            levels.forEachIndexed { i, ch ->
                val h = size.height * (0.12f + 0.88f * ((ch - '0') / 9f))
                val on = (i + 0.5f) / levels.length <= progress.floatValue
                drawRoundRect(if (on) lit else dim, Offset(i * gap + gap * 0.2f, (size.height - h) / 2f), Size(gap * 0.6f, h),
                    CornerRadius(gap * 0.3f))
            }
        }
        Text(voiceTime(millis), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
    }
}

@Composable
private fun Button(text: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(46.dp).clip(CircleShape).background(if (primary) MoriColorPrimitives.warmFill else MoriColorPrimitives.surface)
        .clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = if (primary) Color.White else MoriColorPrimitives.globalText, style = MoriTypography.button)
    }
}

/** Whether this device can record (a microphone exists). */
fun canRecord(context: Context): Boolean = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
