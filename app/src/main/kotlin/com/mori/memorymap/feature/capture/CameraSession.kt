package com.mori.memorymap.feature.capture

import androidx.compose.runtime.mutableLongStateOf
import androidx.camera.view.video.AudioConfig
import androidx.camera.video.VideoRecordEvent
import androidx.camera.video.Recording
import androidx.camera.video.QualitySelector
import androidx.camera.video.Quality
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.FallbackStrategy
import androidx.camera.core.MirrorMode
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.RectF
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.compose.runtime.mutableIntStateOf
import java.util.concurrent.TimeUnit
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.ZoomState
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToInt

/** Longest edge of a saved photo (px): enough for a full-screen view, bounded for storage. */
private const val MAX_EDGE = 2400

/** Finishes that still leave a whole clip (a limit reached, the camera closing mid-recording). */
private val KEPT_ERRORS = setOf(VideoRecordEvent.Finalize.ERROR_NONE, VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED,
    VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED, VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE)

/** A tapped focus point holds this long before the camera returns to continuous focus. */
internal const val FOCUS_HOLD_SECONDS = 4L

/** A captured frame and the 3:4 output frame as fractions of the preview view. */
internal class CapturedImage(val image: ImageProxy, val frame: RectF, val mirror: Boolean = false)

/**
 * The bound camera of B.2 (CameraX [LifecycleCameraController]: opens with the screen's lifecycle, closes when it stops
 * and when the screen leaves). Exposes only what the UI renders: availability, zoom, a front camera.
 */
internal class CameraSession(
    private val controller: LifecycleCameraController,
    private val executor: Executor,
    private val preview: PreviewView? = null,
) {
    var available by mutableStateOf(true)
        private set

    /** Frames are on screen (the viewfinder opens its iris then; a flip waits for the new camera's first frames). */
    var streaming by mutableStateOf(false)
        private set

    /** The front camera is bound. */
    var front by mutableStateOf(false)
        private set

    /** Exposure compensation steps the bound camera accepts (empty: not supported, no sun on the focus ring). */
    var exposureRange by mutableStateOf(IntRange.EMPTY)
        private set
    var exposure by mutableIntStateOf(0)
        private set
    var hasFront by mutableStateOf(false)
        private set
    var presets by mutableStateOf(emptyList<Float>())
        private set
    var zoom by mutableFloatStateOf(1f)
        private set
    var minZoom by mutableFloatStateOf(1f)
        private set
    var maxZoom by mutableFloatStateOf(1f)
        private set

    /** UI17 G: the bound camera has a flash unit (most front cameras do not: the button is then hidden). */
    var hasFlash by mutableStateOf(false)
        private set
    var flash by mutableStateOf(CameraFlash.Off)
        private set

    internal fun initialized(ok: Boolean) {
        available = ok && controller.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
        hasFront = ok && controller.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
        hasFlash = ok && controller.cameraInfo?.hasFlashUnit() == true
    }

    /** Also called after a flip (the new camera reports its own range), so the levels and the flash follow it. */
    internal fun zoomChanged(state: ZoomState) {
        zoom = state.zoomRatio
        minZoom = state.minZoomRatio
        maxZoom = state.maxZoomRatio
        presets = zoomLevelsFor(state.minZoomRatio, state.maxZoomRatio)
        hasFlash = controller.cameraInfo?.hasFlashUnit() == true
        if (!hasFlash && flash != CameraFlash.Off) {
            flash = CameraFlash.Off
            controller.imageCaptureFlashMode = ImageCapture.FLASH_MODE_OFF
        }
        front = controller.cameraSelector == CameraSelector.DEFAULT_FRONT_CAMERA
        val exposureState = controller.cameraInfo?.exposureState
        exposureRange = if (exposureState?.isExposureCompensationSupported == true) {
            exposureState.exposureCompensationRange.let { it.lower..it.upper }
        } else IntRange.EMPTY
        exposure = exposureState?.exposureCompensationIndex ?: 0
    }

    internal fun streamChanged(state: PreviewView.StreamState) {
        streaming = state == PreviewView.StreamState.STREAMING
    }

    /**
     * Focuses and meters at ([x], [y]) px of the viewfinder. [lock] keeps focus and exposure there until the next tap
     * (AE/AF lock); otherwise the camera returns to continuous focus after [FOCUS_HOLD_SECONDS]. [onResult] says
     * whether the lens found focus (false too when the request was replaced by a newer one).
     */
    fun focusAt(x: Float, y: Float, lock: Boolean, onResult: (Boolean) -> Unit) {
        val control = controller.cameraControl
        val view = preview
        if (control == null || view == null) return onResult(false)
        val point = view.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE).apply {
            if (lock) disableAutoCancel() else setAutoCancelDuration(FOCUS_HOLD_SECONDS, TimeUnit.SECONDS)
        }.build()
        val result = control.startFocusAndMetering(action)
        result.addListener({ onResult(runCatching { result.get().isFocusSuccessful }.getOrDefault(false)) }, executor)
    }

    /** Sets the exposure compensation step (sent only when it changes; the sun follows at once). */
    fun exposeTo(index: Int) {
        if (exposureRange.isEmpty()) return
        val next = index.coerceIn(exposureRange)
        if (next == exposure) return
        exposure = next
        controller.cameraControl?.setExposureCompensationIndex(next)
    }

    /** Sends a zoom ratio (callers throttle drags and springs with [ZoomThrottle]). */
    fun zoomTo(ratio: Float) {
        controller.setZoomRatio(ratio.coerceIn(minZoom, maxZoom))
    }

    /** A clip is being recorded (owner request 2026-11-11: hold the shutter). */
    var recording by mutableStateOf(false)
        private set

    /** Whole seconds recorded (the timer); [recordedMillis] for the shutter's ring, read while drawing. */
    var recordedSeconds by mutableIntStateOf(0)
        private set
    var recordedMillis by mutableLongStateOf(0L)
        private set
    private var active: Recording? = null

    /**
     * Starts recording into [file] (sound when [audio]; the caller has checked the microphone permission), at most
     * [VIDEO_LIMIT_MILLIS]. With the flash on, the torch lights the scene while recording. [onFinished] gets whether a
     * playable clip was written and how long it is. False when a recording could not start.
     */
    @SuppressLint("MissingPermission")
    fun startRecording(file: File, audio: Boolean, onFinished: (ok: Boolean, millis: Long) -> Unit): Boolean {
        if (active != null) return false
        val options = FileOutputOptions.Builder(file).setDurationLimitMillis(VIDEO_LIMIT_MILLIS).build()
        return try {
            if (flash == CameraFlash.On && hasFlash) controller.enableTorch(true)
            active = controller.startRecording(options, AudioConfig.create(audio), executor) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> recording = true
                    is VideoRecordEvent.Status -> {
                        recordedMillis = event.recordingStats.recordedDurationNanos / 1_000_000
                        recordedSeconds = (recordedMillis / 1000).toInt()
                    }
                    is VideoRecordEvent.Finalize -> {
                        active = null
                        recording = false
                        if (hasFlash) controller.enableTorch(false)
                        val millis = event.recordingStats.recordedDurationNanos / 1_000_000
                        recordedMillis = 0L
                        recordedSeconds = 0
                        val kept = event.error in KEPT_ERRORS && file.isFile && file.length() > 0
                        onFinished(kept, millis)
                    }
                }
            }
            true
        } catch (_: RuntimeException) {
            active = null
            if (hasFlash) controller.enableTorch(false)
            false
        }
    }

    fun stopRecording() {
        active?.stop()
    }

    fun cycleFlash() {
        flash = flash.next()
        controller.imageCaptureFlashMode = when (flash) {
            CameraFlash.Off -> ImageCapture.FLASH_MODE_OFF
            CameraFlash.Auto -> ImageCapture.FLASH_MODE_AUTO
            CameraFlash.On -> ImageCapture.FLASH_MODE_ON
        }
    }

    fun flip() {
        exposure = 0
        controller.cameraSelector = if (controller.cameraSelector == CameraSelector.DEFAULT_FRONT_CAMERA) {
            CameraSelector.DEFAULT_BACK_CAMERA
        } else CameraSelector.DEFAULT_FRONT_CAMERA
    }

    suspend fun nextImage(frame: Rect, screen: Size): CapturedImage =
        kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
            executor.execute {
                if (continuation.isActive) capture(frame, screen, onImage = { captured ->
                    continuation.resume(captured) { _, unused, _ -> unused.image.close() }
                }, onError = {
                    continuation.resumeWith(Result.failure(java.io.IOException("Capture failed")))
                })
            }
        }

    /** [frame] and [screen] in the same units (dp); the preview fills [screen]. */
    fun capture(frame: Rect, screen: Size, onImage: (CapturedImage) -> Unit, onError: () -> Unit) {
        val fraction = RectF(frame.left / screen.width, frame.top / screen.height, frame.right / screen.width,
            frame.bottom / screen.height)
        try {
            controller.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                // The front preview is mirrored; the saved photo is mirrored too so it matches what was framed.
                override fun onCaptureSuccess(image: ImageProxy) = onImage(CapturedImage(image, fraction,
                    mirror = controller.cameraSelector == CameraSelector.DEFAULT_FRONT_CAMERA))
                override fun onError(exception: ImageCaptureException) = onError()
            })
        } catch (_: IllegalStateException) {
            onError() // not bound (camera closed between the tap and the call)
        }
    }
}

/**
 * Live preview filling [modifier]'s box (UI17 G: the rounded preview card); reports the session once CameraX has initialised. A device without a usable back camera
 * (or a failed initialisation) still reports it, with [CameraSession.available] false, so the screen can say so.
 */
@Composable
internal fun CameraPreview(onSession: (CameraSession) -> Unit, modifier: Modifier = Modifier.fillMaxSize(),
    look: CameraLook = CameraLook.Original, strength: Float = 1f, trackFaces: Boolean = false,
    onFaces: (List<BoothFace>) -> Unit = {}, coverPhotoOnly: Boolean = false,
    onCoverFrame: ((Bitmap, Boolean, List<BoothFace>) -> Unit)? = null,
    onCoverUnavailable: () -> Unit = {}) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val controller = remember(context) {
        LifecycleCameraController(context).apply {
            // Photo and video both bound, so holding the shutter starts recording at once (no rebinding).
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.VIDEO_CAPTURE)
            videoCaptureQualitySelector = QualitySelector.from(Quality.FHD, FallbackStrategy.lowerQualityOrHigherThan(Quality.FHD))
            // The front camera's clip is mirrored like its photos, so it matches what was framed.
            videoCaptureMirrorMode = MirrorMode.MIRROR_MODE_ON_FRONT_ONLY
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
            // The viewfinder's own gestures draw the focus ring, the sun and the zoom bubble (CameraGestures.kt).
            isTapToFocusEnabled = false
            isPinchToZoomEnabled = false
        }
    }
    val filtered = look != CameraLook.Original
    val view = remember(context, filtered) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // A SurfaceView (measured on the Samsung 2026-11-11): the frames go straight to the display, so a still
            // viewfinder draws nothing in the app (0 frames/s against 31 with a TextureView, 15 % of them janky).
            // The viewfinder's motion is therefore drawn above the frames and never moves the surface itself.
            implementationMode = if (filtered) PreviewView.ImplementationMode.COMPATIBLE else PreviewView.ImplementationMode.PERFORMANCE
            this.controller = controller
        }
    }
    // The viewfinder's description and actions live on the gesture layer above it (CameraGestures.kt).
    androidx.compose.runtime.key(view) {
        AndroidView({ view }, modifier.clearAndSetSemantics { }, update = {
            if (filtered) it.setLayerType(android.view.View.LAYER_TYPE_HARDWARE, look.paint(strength))
        })
    }
    DisposableEffect(owner, controller, view) {
        val main = ContextCompat.getMainExecutor(context)
        val session = CameraSession(controller, main, view)
        val zoom = Observer<ZoomState> { session.zoomChanged(it) }
        val stream = Observer<PreviewView.StreamState> { session.streamChanged(it) }
        view.previewStreamState.observe(owner, stream)
        var disposed = false
        controller.bindToLifecycle(owner)
        controller.initializationFuture.addListener({
            if (disposed) return@addListener
            val ok = runCatching { controller.initializationFuture.get() }.isSuccess
            session.initialized(ok)
            onSession(session)
        }, main)
        controller.zoomState.observe(owner, zoom)
        onDispose {
            disposed = true
            controller.zoomState.removeObserver(zoom)
            view.previewStreamState.removeObserver(stream)
            controller.unbind()
        }
    }
    val publishFaces by rememberUpdatedState(onFaces)
    val publishCover by rememberUpdatedState(onCoverFrame)
    val coverUnavailable by rememberUpdatedState(onCoverUnavailable)
    val mirroring = onCoverFrame != null
    DisposableEffect(controller, owner, trackFaces, mirroring, coverPhotoOnly) {
        if (!trackFaces && !mirroring) return@DisposableEffect onDispose { }
        val worker = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        var disposed = false
        val queued = AtomicBoolean(false)
        var lastSampleAt = -200L
        var lastFaceAt = -200L
        var found = emptyList<BoothFace>()
        val interval = if (mirroring) 83L else 160L
        controller.setImageAnalysisAnalyzer(worker, ImageAnalysis.Analyzer { image ->
            val now = SystemClock.elapsedRealtime()
            if (now - lastSampleAt < interval || !queued.compareAndSet(false, true)) {
                image.close()
                return@Analyzer
            }
            lastSampleAt = now
            val sample = try { captureBitmap(CapturedImage(image, RectF(0f, 0f, 1f, 1f)), 480) }
                catch (_: RuntimeException) { null }
            val analyzed = trackFaces && now - lastFaceAt >= 160L
            if (analyzed) {
                lastFaceAt = now
                found = sample?.let(::boothFaces).orEmpty()
            }
            val detection = found
            main.execute {
                try {
                    if (disposed) {
                        sample?.recycle()
                        return@execute
                    }
                    val front = controller.cameraSelector == CameraSelector.DEFAULT_FRONT_CAMERA
                    val oriented = if (front) detection.map { it.copy(x = 1f - it.x, roll = -it.roll) } else detection
                    if (analyzed) publishFaces(oriented)
                    val coverSink = publishCover
                    if (sample != null) {
                        if (mirroring && coverSink != null) coverSink(sample, front, oriented) else sample.recycle()
                    }
                } finally {
                    queued.set(false)
                }
            }
        })
        // Preserve recording for single-photo Camera. Photobooth can free the unused recording stream.
        val video = if (coverPhotoOnly || trackFaces) 0 else CameraController.VIDEO_CAPTURE
        val useCases = CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS or video
        if (runCatching { controller.setEnabledUseCases(useCases) }.isFailure) {
            controller.clearImageAnalysisAnalyzer()
            runCatching { controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.VIDEO_CAPTURE) }
            if (mirroring) coverUnavailable()
        }
        onDispose {
            disposed = true
            controller.clearImageAnalysisAnalyzer()
            worker.shutdown()
            publishFaces(emptyList())
            runCatching { controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.VIDEO_CAPTURE) }
        }
    }
}

/**
 * Writes [captured] as JPEG into [file]: the sensor image cropped to what the preview showed, rotated upright,
 * cropped to the 3:4 output frame and bounded to [MAX_EDGE]. Always closes the image.
 */
internal fun writeCapture(captured: CapturedImage, file: File, look: CameraLook = CameraLook.Original, strength: Float = 1f) {
    val source = captureBitmap(captured, MAX_EDGE)
    try {
        if (look == CameraLook.Original || strength == 0f) writeJpeg(source, file) else {
            val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
            try {
                android.graphics.Canvas(result).drawBitmap(source, 0f, 0f, look.paint(strength))
                writeJpeg(result, file)
            } finally { result.recycle() }
        }
    } finally { source.recycle() }
}

internal fun writeJpeg(bitmap: Bitmap, file: File) {
    FileOutputStream(file).use { stream ->
        check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream)) { "JPEG encoding failed" }
        stream.fd.sync()
    }
}

internal fun captureBitmap(captured: CapturedImage, maxEdge: Int): Bitmap =
    captured.image.use { image ->
        var bitmap = image.toBitmap()
        fun useNext(next: Bitmap) {
            if (next !== bitmap) {
                bitmap.recycle()
                bitmap = next
            }
        }
        try {
            val crop = image.cropRect
            if (bitmap.width == image.width && bitmap.height == image.height &&
                (crop.width() != image.width || crop.height() != image.height) && crop.width() > 0 && crop.height() > 0) {
                useNext(Bitmap.createBitmap(bitmap, crop.left, crop.top, crop.width(), crop.height()))
            }
            val rotation = image.imageInfo.rotationDegrees
            if (rotation != 0) {
                useNext(Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height,
                    Matrix().apply { postRotate(rotation.toFloat()) }, true))
            }
            val f = captured.frame
            val x = (f.left * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
            val y = (f.top * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
            val w = (f.width() * bitmap.width).roundToInt().coerceIn(1, bitmap.width - x)
            val h = (f.height() * bitmap.height).roundToInt().coerceIn(1, bitmap.height - y)
            useNext(if (captured.mirror) Bitmap.createBitmap(bitmap, x, y, w, h,
                Matrix().apply { postScale(-1f, 1f) }, true) else Bitmap.createBitmap(bitmap, x, y, w, h))
            val edge = max(bitmap.width, bitmap.height)
            if (edge > maxEdge) {
                val scale = maxEdge.toFloat() / edge
                useNext(Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                    (bitmap.height * scale).roundToInt().coerceAtLeast(1), true))
            }
            bitmap
        } catch (error: Throwable) {
            bitmap.recycle()
            throw error
        }
    }

internal fun decodeSampled(file: File, targetPx: Int, hardware: Boolean = false): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val sample = thumbnailSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
    return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
        inSampleSize = sample
        // Display-only images can be uploaded during decode. Editing/sharing callers keep software pixels.
        if (hardware) inPreferredConfig = Bitmap.Config.HARDWARE
    })
}
