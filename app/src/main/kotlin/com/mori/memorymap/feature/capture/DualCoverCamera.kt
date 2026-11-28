package com.mori.memorymap.feature.capture

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas as CoverCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color as UiColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.window.area.WindowAreaCapability
import androidx.window.area.WindowAreaController
import androidx.window.area.WindowAreaInfo
import androidx.window.area.WindowAreaPresentationSessionCallback
import androidx.window.area.WindowAreaSessionPresenter
import androidx.window.core.ExperimentalWindowApi
import com.mori.memorymap.designsystem.MoriFoundationTheme

@Composable
internal fun rememberDualCoverCamera(activity: Activity, enabled: Boolean, onFailure: () -> Unit): DualCoverCamera? {
    if (!enabled) return null
    val owner = activity as? ComponentActivity ?: return null
    val failure by rememberUpdatedState(onFailure)
    val mirror = remember(owner) { DualCoverCamera(owner) { failure() } }
    LaunchedEffect(mirror) { mirror.observe() }
    LifecycleStartEffect(mirror) {
        mirror.onForegroundChanged(true)
        onStopOrDispose { mirror.onForegroundChanged(false) }
    }
    return mirror
}

@OptIn(ExperimentalWindowApi::class)
internal class DualCoverCamera(private val activity: ComponentActivity, private val failed: () -> Unit) {
    private val controller = WindowAreaController.getOrCreate()
    private val operation = WindowAreaCapability.Operation.OPERATION_PRESENT_ON_AREA
    private val executor = ContextCompat.getMainExecutor(activity)
    private val saved = activity.getSharedPreferences("camera-display", Context.MODE_PRIVATE)
    private var availableArea: WindowAreaInfo? = null
    private var session: WindowAreaSessionPresenter? = null
    private var output: CoverFrameView? = null
    private var generation = 0
    private var autoAttempted = false
    private var appearance by mutableStateOf<CoverAppearance?>(null)

    var supported by mutableStateOf(false)
        private set
    var canStart by mutableStateOf(false)
        private set
    var foreground by mutableStateOf(false)
        private set
    var running by mutableStateOf(false)
        private set
    var showing by mutableStateOf(false)
        private set

    suspend fun observe() {
        controller.windowAreaInfos.collect { areas ->
            val eligible = areas.filter { it.type == WindowAreaInfo.Type.TYPE_REAR_FACING }
            supported = eligible.any { it.getCapability(operation).status != WindowAreaCapability.Status.WINDOW_AREA_STATUS_UNSUPPORTED }
            availableArea = eligible.firstOrNull { it.getCapability(operation).status == WindowAreaCapability.Status.WINDOW_AREA_STATUS_AVAILABLE }
            canStart = availableArea != null
        }
    }

    fun onForegroundChanged(value: Boolean) {
        foreground = value
        if (!value) {
            close()
            autoAttempted = false
        }
    }

    fun startAutomatically() {
        if (!autoAttempted && saved.getBoolean(AutoCover, false)) start()
    }

    fun toggle() {
        if (running) {
            rememberChoice(false)
            close()
        } else start()
    }

    fun cameraUnavailable() {
        if (!running) return
        rememberChoice(false)
        close()
        failed()
    }

    fun updateAppearance(studio: StudioStyle?, motion: State<Float>, booth: BoothCountdown?, timer: Int?, reservesTimer: Boolean) {
        appearance = CoverAppearance(studio, motion, booth, timer, reservesTimer)
    }

    /** The view owns the frame after handoff. A late frame is discarded if the cover session has closed. */
    fun showFrame(bitmap: Bitmap, front: Boolean, faces: List<BoothFace>, look: CameraLook, amount: Float, prop: BoothProp) {
        val view = output
        if (view == null || !showing) bitmap.recycle()
        else view.update(CoverFrame(bitmap, front, faces, look, amount, prop))
    }

    private fun start() {
        val area = availableArea ?: return
        if (!foreground || running) return
        autoAttempted = true
        running = true
        val request = ++generation
        try {
            controller.presentContentOnWindowArea(area.token, activity, executor, object : WindowAreaPresentationSessionCallback {
                override fun onSessionStarted(session: WindowAreaSessionPresenter) {
                    if (request != generation || !foreground) {
                        session.close()
                        return
                    }
                    try {
                        this@DualCoverCamera.session = session
                        val view = CoverFrameView(session.context)
                        output = view
                        session.setContentView(ComposeView(session.context).apply {
                            setViewTreeLifecycleOwner(activity)
                            setViewTreeSavedStateRegistryOwner(activity)
                            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                            setContent { MoriFoundationTheme { CoverWindow(view, appearance) } }
                        })
                        rememberChoice(true)
                    } catch (_: RuntimeException) {
                        cameraUnavailable()
                    }
                }

                override fun onContainerVisibilityChanged(isVisible: Boolean) {
                    if (request != generation) return
                    showing = isVisible
                    if (!isVisible) output?.clear()
                }

                override fun onSessionEnded(t: Throwable?) {
                    if (request != generation) return
                    session = null
                    close()
                    if (t != null) {
                        rememberChoice(false)
                        failed()
                    }
                }
            })
        } catch (_: RuntimeException) {
            cameraUnavailable()
        }
    }

    private fun close() {
        generation++
        val current = session
        session = null
        showing = false
        running = false
        output?.clear()
        output = null
        if (current != null) runCatching { current.close() }
    }

    private fun rememberChoice(enabled: Boolean) {
        saved.edit().putBoolean(AutoCover, enabled).apply()
    }
}

private const val AutoCover = "auto_show_cover_camera"

private data class CoverFrame(val image: Bitmap, val front: Boolean, val faces: List<BoothFace>,
    val look: CameraLook, val amount: Float, val prop: BoothProp)

private data class CoverAppearance(val studio: StudioStyle?, val motion: State<Float>,
    val booth: BoothCountdown?, val timer: Int?, val reservesTimer: Boolean)

@Composable
private fun CoverWindow(view: CoverFrameView, appearance: CoverAppearance?) {
    BoxWithConstraints(Modifier.fillMaxSize().background(UiColor.Black).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val style = appearance?.studio
        if (style != null) StudioBackdropArt(style, appearance.motion, Modifier.matchParentSize())
        val booth = appearance?.booth
        val timer = appearance?.timer
        val reserved = if (appearance?.reservesTimer == true) 62.dp else 0.dp
        val inset = if (style == null) 0.dp else 9.dp
        val availableW = (maxWidth - inset * 2).coerceAtLeast(1.dp)
        val availableH = (maxHeight - reserved - inset * 2).coerceAtLeast(1.dp)
        val frameWidth = minOf(availableW, availableH * view.aspect)
        Box(Modifier.fillMaxSize().padding(bottom = reserved), contentAlignment = Alignment.Center) {
            Box(Modifier.size(frameWidth, frameWidth / view.aspect)) {
                AndroidView(factory = { view }, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(PreviewRadius)))
                if (style != null) StudioFrameArt(style, appearance.motion, Modifier.matchParentSize())
            }
        }
        if (booth != null || timer != null) {
            CoverCountdownBadge(booth, timer, style?.let { UiColor(it.accent) } ?: UiColor(0xFFB98251),
                Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp))
        }
    }
}

@Composable
private fun CoverCountdownBadge(booth: BoothCountdown?, timer: Int?, rim: UiColor, modifier: Modifier) {
    val sweep = remember { Animatable(1f) }
    LaunchedEffect(booth?.photo, timer != null) {
        val seconds = if (booth != null) BoothCountdownSeconds else timer ?: return@LaunchedEffect
        sweep.snapTo(1f)
        sweep.animateTo(0f, tween(seconds * 1_000, easing = LinearEasing))
    }
    Box(modifier.size(52.dp).clip(CircleShape).background(UiColor(0xFFFFF3E2))
        .border(2.dp, rim.copy(alpha = .30f), CircleShape), contentAlignment = Alignment.Center) {
        CoverCanvas(Modifier.fillMaxSize()) {
            val inset = 2.dp.toPx()
            drawArc(rim, -90f, 360f * sweep.value, false, Offset(inset, inset),
                Size(size.width - inset * 2, size.height - inset * 2), style = Stroke(inset, cap = StrokeCap.Round))
        }
        if (booth != null) BoothShutterNumber(booth, .72f)
        else if (timer != null) ShutterNumber(timer, null, .80f)
    }
}

private class CoverFrameView(context: Context) : View(context) {
    private var frame: CoverFrame? = null
    private val destination = RectF()
    var aspect by mutableFloatStateOf(1f)
        private set

    init { setBackgroundColor(Color.BLACK) }

    fun update(value: CoverFrame) {
        frame = value
        aspect = value.image.width.toFloat() / value.image.height
        postInvalidateOnAnimation()
    }

    fun clear() {
        frame = null
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val shown = frame ?: return
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val scale = minOf(w / shown.image.width, h / shown.image.height)
        val imageWidth = scale * shown.image.width
        val imageHeight = scale * shown.image.height
        val x = (w - imageWidth) / 2f
        val y = (h - imageHeight) / 2f
        destination.set(x, y, x + imageWidth, y + imageHeight)

        canvas.save()
        canvas.clipRect(destination)
        canvas.save()
        if (shown.front) canvas.scale(-1f, 1f, destination.centerX(), destination.centerY())
        canvas.drawBitmap(shown.image, null, destination, shown.look.paint(shown.amount))
        canvas.restore()
        if (shown.prop != BoothProp.None) {
            canvas.translate(destination.left, destination.top)
            shown.faces.forEach { canvas.drawBoothProp(shown.prop, it, imageWidth, imageHeight) }
        }
        canvas.restore()
    }
}
