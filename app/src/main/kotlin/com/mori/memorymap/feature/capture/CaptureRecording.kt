package com.mori.memorymap.feature.capture

import android.app.Activity
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.permission.AndroidPermissionAccess
import com.mori.memorymap.feature.permission.MicrophonePermission
import com.mori.memorymap.feature.permission.PermissionGrant

/**
 * Holding the shutter records a clip (owner request 2026-11-11). The microphone is asked the first time; without it
 * nothing is recorded (Figma: "Video chưa bắt đầu quay"). Sliding the finger up while holding zooms in, down zooms out.
 */
@Stable
internal class HoldRecorder(
    private val view: View,
    private val viewModel: CaptureViewModel,
    private val session: () -> CameraSession?,
    private val micGranted: () -> Boolean,
    private val micBlocked: () -> Boolean,
    private val askMic: () -> Unit,
    private val perDoublingPx: Float,
) {
    private var startZoom = 1f
    private var started = false
    private val throttle = ZoomThrottle()

    fun start() {
        val camera = session() ?: return
        if (!micGranted()) {
            if (micBlocked()) viewModel.notice(CaptureNotice.MicBlocked) else {
                viewModel.notice(CaptureNotice.MicNeeded)
                askMic()
            }
            return
        }
        val file = viewModel.startVideo() ?: return
        started = true
        startZoom = camera.zoom
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val ok = camera.startRecording(file, audio = true) { kept, millis ->
            viewModel.videoFinished(file, kept, millis, ::writePoster)
        }
        if (!ok) {
            started = false
            viewModel.videoFinished(file, false, 0L) { _, _ -> }
        }
    }

    /** The finger moved [dy] px from where it pressed: up zooms in, down zooms out. */
    fun move(dy: Float) {
        if (!started) return
        val camera = session() ?: return
        val next = wheelZoom(startZoom, dy, perDoublingPx, camera.minZoom, camera.maxZoom)
        if (throttle.offer(System.nanoTime() / 1_000_000, next)) camera.zoomTo(next)
    }

    fun end() {
        if (!started) return
        started = false
        throttle.flush()?.let { session()?.zoomTo(it) }
        session()?.stopRecording()
        view.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    }
}

@Composable
internal fun rememberHoldRecorder(activity: Activity, viewModel: CaptureViewModel, session: () -> CameraSession?): HoldRecorder {
    val view = LocalView.current
    val mic = remember(activity) { AndroidPermissionAccess(activity, MicrophonePermission) }
    val grant = remember { arrayOf(mic.current()) }
    val rationale = remember { BooleanArray(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        grant[0] = mic.afterRequest(rationale[0])
    }
    val perDoubling = with(LocalDensity.current) { 150.dp.toPx() }
    return remember(view, viewModel) {
        HoldRecorder(view, viewModel, session,
            micGranted = { mic.current().also { grant[0] = it } == PermissionGrant.Full },
            micBlocked = { grant[0] == PermissionGrant.Blocked },
            askMic = {
                rationale[0] = mic.showRationale()
                launcher.launch(mic.requested.toTypedArray())
            }, perDoublingPx = perDoubling)
    }
}

/** "● 00:12" at the top of the card while recording; the dot blinks once a second (it rests in between). */
@Composable
internal fun RecordingPill(recording: Boolean, seconds: Int, modifier: Modifier) {
    val text = recordingLabel(seconds)
    val described = stringResource(R.string.capture_recording, text)
    AnimatedVisibility(recording, modifier, enter = fadeIn(MoriMotion.smartAnimate()) + scaleIn(MoriMotion.soft(), 0.7f),
        exit = fadeOut(MoriMotion.smartAnimate()) + scaleOut(targetScale = 0.8f)) {
        val blink = remember { Animatable(1f) }
        LaunchedEffect(seconds) {
            blink.snapTo(0.25f)
            blink.animateTo(1f, tween(360))
        }
        CameraSurfaceBox(CameraSurface.Dark, CircleShape, Modifier.semantics {
            contentDescription = described
            liveRegion = LiveRegionMode.Polite
        }) {
            Row(Modifier.clearAndSetSemantics { }.padding(horizontal = 14.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).graphicsLayer { alpha = blink.value }.background(RecordRed, CircleShape))
                Text(text, color = Color.White, style = MoriTypography.button.copy(fontWeight = FontWeight.SemiBold))
            }
        }
    }
}

/** A red edge round the card while recording, so the state is clear at a glance. */
@Composable
internal fun RecordingEdge(recording: Boolean, radius: Dp) {
    val shown by animateFloatAsState(if (recording) 1f else 0f, MoriMotion.stiff(), label = "recordEdge")
    if (shown <= 0f) return
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown }.border(3.dp, RecordRed, RoundedCornerShape(radius))
        .clearAndSetSemantics { })
}
