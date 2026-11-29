package com.mori.memorymap.designsystem

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect as AndroidRect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.roundToInt

/** Debug-only PixelCopy sequence of this app's scene, never the full display. Disposal cancels recording.
 * Both sources stay alive, same revision, bounds and generation. Only the selected handle changes;
 * the glass call sites and their remembered ROI layers are retained across that change.
 */
@Composable
internal fun CoreIdentityFrameProbe() {
    val context = LocalContext.current
    val activity = context.activity()
    val density = LocalDensity.current
    val first = rememberCoreBackdrop()
    val second = rememberCoreBackdrop()
    var frame by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("Ready / two sources at generation 1") }
    var captureRect by remember { mutableStateOf<AndroidRect?>(null) }
    var sceneOrigin by remember { mutableStateOf(Offset.Zero) }
    val placements = remember { arrayOfNulls<CorePlacement>(2) }
    val scope = rememberCoroutineScope()
    val selectedB = frame in 4..7 || frame >= 12
    val selected = if (selectedB) second else first
    val movement = if (frame >= 12) (frame - 12) * 1.25f else 0f
    val extraWidth = if (frame >= 20) (frame - 19) * 2f else 0f
    Column {
        Text("Identity / $result / frame $frame / source ${if (selectedB) "B" else "A"}")
        TextButton(enabled = !running, onClick = {
            val rect = captureRect
            if (rect == null || first.snapshot == null || second.snapshot == null) return@TextButton
            running = true
            scope.launch {
                val bitmaps = mutableListOf<Bitmap>()
                val records = JSONArray()
                try {
                    for (i in 0 until 24) {
                        val time = withFrameNanos { it }
                        frame = i
                        val bitmap = Bitmap.createBitmap(rect.width(), rect.height(), Bitmap.Config.ARGB_8888)
                        bitmaps += bitmap
                        // Complete an outstanding PixelCopy before cancellation can recycle its bitmap.
                        val code = suspendCoroutine { continuation ->
                            PixelCopy.request(activity.window, rect, bitmap, {
                                continuation.resume(it)
                            }, Handler(Looper.getMainLooper()))
                        }
                        check(code == PixelCopy.SUCCESS) { "PixelCopy $code" }
                        val a = first.snapshot!!
                        val b = second.snapshot!!
                        check(a.recording.generation == 1 && b.recording.generation == 1)
                        check(a.placement == b.placement && a.recording.size == b.recording.size)
                        records.put(JSONObject().apply {
                            put("requestedFrame", i); put("requestVsyncNs", time)
                            put("sourceA", a.sourceIdentity); put("sourceB", b.sourceIdentity)
                            put("generationA", a.recording.generation); put("generationB", b.recording.generation)
                            put("sourceOrigin", point(a.placement.origin - sceneOrigin))
                            put("surfaceBounds", JSONArray(placements.map { p -> p?.let {
                                JSONArray(listOf(it.origin.x-sceneOrigin.x, it.origin.y-sceneOrigin.y,
                                    it.size.width,it.size.height))
                            } }))
                        })
                    }
                    withContext(Dispatchers.IO) {
                        val folder = File(context.cacheDir, "glass1y/identity").apply { mkdirs() }
                        bitmaps.forEachIndexed { i, bitmap ->
                            File(folder, "frame-%02d.png".format(i)).outputStream().use {
                                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                            }
                        }
                        File(folder, "frames.json").writeText(JSONObject().apply {
                            put("density", density.density);put("captureWidth", rect.width());put("captureHeight",rect.height())
                            put("frameCount",24);put("marker", "8 little-endian cells, x=8+3*bit dp,y=8..14 dp, code=frame+1")
                            put("records",records)
                        }.toString(2))
                    }
                    result = "Saved 24 frames / cache glass1y/identity"
                } catch (error: Exception) {
                    result = "Stopped / ${error.javaClass.simpleName}"
                } finally {
                    bitmaps.forEach { it.recycle() }
                    running = false
                }
            }
        }) { Text("Record identity + move") }
        BoxWithConstraints(Modifier.height(260.dp).clipToBounds().onGloballyPositioned {
            sceneOrigin = it.localToRoot(Offset.Zero)
            val b = it.boundsInWindow()
            captureRect = AndroidRect(b.left.roundToInt(), b.top.roundToInt(),
                (b.left + with(density) { 280.dp.toPx() }).roundToInt(), b.bottom.roundToInt())
        }) {
            val width = maxWidth
            // Both sources are recorded at precisely the same root transform; selected replay covers them.
            for ((handle, revision) in listOf(first to 1, second to 2)) {
                Box(Modifier.requiredSize(width + 64.dp, 324.dp).coreBackdropSource(handle, revision = 1)) {
                    Canvas(Modifier.matchParentSize()) { drawCoreCheckerboard(revision, 0f) }
                }
            }
            Spacer(Modifier.matchParentSize().drawWithContent { drawLayer(selected.layer) })
            IdentitySurface(selected, CoreSpecimens.chipSelected.copy(label="",width=(104+extraWidth).dp),
                Modifier.offset((40+movement).dp,60.dp)) { placements[0]=it }
            IdentitySurface(selected, CoreSpecimens.secondary.copy(label="",width=(200-extraWidth).dp),
                Modifier.offset((40+movement).dp,160.dp)) { placements[1]=it }
            Canvas(Modifier.matchParentSize()) {
                drawRect(Color.Magenta, Offset(6.dp.toPx(),6.dp.toPx()), Size(28.dp.toPx(),10.dp.toPx()))
                for (bit in 0..7) drawRect(if (((frame+1) shr bit) and 1 == 1) Color.White else Color.Black,
                    Offset((8+3*bit).dp.toPx(),8.dp.toPx()),Size(3.dp.toPx(),6.dp.toPx()))
            }
        }
    }
}

@Composable
private fun IdentitySurface(backdrop: CoreBackdropHandle, binding: CoreSurfaceBinding,
                            modifier: Modifier, placed: (CorePlacement) -> Unit) {
    var placement by remember { mutableStateOf<CorePlacement?>(null) }
    val availability = CoreGlassGeometry.decide(android.os.Build.VERSION.SDK_INT,binding.material.optics,
        backdrop.snapshot,placement,binding.cornerRadius,LocalDensity.current)
    MoriCoreGlassSurface(binding.paint,binding.material,binding.cornerRadius,backdrop,
        { placement=it;placed(it) },modifier.requiredSize(binding.width,binding.height)) {}
}

private fun Context.activity(): Activity = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> error("Debug probe needs Activity")
}
private fun point(p: Offset) = JSONArray(listOf(p.x,p.y))
