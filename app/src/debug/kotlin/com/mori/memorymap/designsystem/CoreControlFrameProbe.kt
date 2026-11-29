package com.mori.memorymap.designsystem

import android.graphics.Bitmap
import android.graphics.Rect as AndroidRect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.Alignment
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

/** Requested state per frame index of the labelled-control sequence (1Z). */
internal object CoreControlFrameScript {
    const val FRAMES = 40
    fun mounted(f: Int) = f >= 4
    fun sourceB(f: Int) = f in 24..27 || f >= 32
    fun sourcePresent(f: Int) = f !in 16..19
    fun revision(f: Int) = if (f >= 28) 2 else 1
    fun moveDp(f: Int) = if (f in 8..11) (f - 7) * 1.25f else if (f >= 12) 5f else 0f
    fun shrinkDp(f: Int) = if (f in 12..15) (f - 11) * 6f else if (f >= 36) (f - 35) * 6f else 0f
    fun phase(f: Int) = when {
        f < 4 -> "unmounted"; f < 8 -> "mount"; f < 12 -> "move"; f < 16 -> "resize"; f < 20 -> "source-loss"
        f < 24 -> "source-restore"; f < 28 -> "swap-A-B"; f < 32 -> "refresh-revision"; f < 36 -> "swap-B"
        else -> "resize-again"
    }
}

/**
 * Debug-only PixelCopy sequence of this app's scene with the shared labelled controls. The unavailable slot is a
 * magenta bar so a displayed frame can be classified from pixels; a binary marker encodes the requested frame.
 */
@Composable
internal fun CoreControlFrameProbe() {
    val context = LocalContext.current
    val activity = context.activityForProbe()
    val density = LocalDensity.current
    val first = rememberCoreBackdrop()
    val second = rememberCoreBackdrop()
    var frame by remember { mutableIntStateOf(-1) }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("Ready") }
    var captureRect by remember { mutableStateOf<AndroidRect?>(null) }
    var sceneOrigin by remember { mutableStateOf(Offset.Zero) }
    val bounds = remember { arrayOfNulls<CorePlacement>(4) }
    val scope = rememberCoroutineScope()
    val f = frame
    val selected = if (CoreControlFrameScript.sourceB(f)) second else first
    val unavailable: @Composable BoxScope.(CoreAvailability) -> Unit = {
        Box(Modifier.size(24.dp, 8.dp).background(Color.Magenta))
    }
    Column {
        Text("Control frames / $result / frame $f")
        TextButton(enabled = !running, onClick = {
            val rect = captureRect ?: return@TextButton
            running = true
            scope.launch {
                val bitmaps = mutableListOf<Bitmap>()
                val records = JSONArray()
                try {
                    for (i in 0 until CoreControlFrameScript.FRAMES) {
                        val time = withFrameNanos { it }
                        frame = i
                        val bitmap = Bitmap.createBitmap(rect.width(), rect.height(), Bitmap.Config.ARGB_8888)
                        bitmaps += bitmap
                        val code = suspendCoroutine { continuation ->
                            PixelCopy.request(activity.window, rect, bitmap, { continuation.resume(it) },
                                Handler(Looper.getMainLooper()))
                        }
                        check(code == PixelCopy.SUCCESS) { "PixelCopy $code" }
                        records.put(JSONObject().apply {
                            put("requestedFrame", i); put("requestVsyncNs", time)
                            put("phase", CoreControlFrameScript.phase(i))
                            put("bounds", JSONArray(bounds.map { p -> p?.let {
                                JSONArray(listOf(it.origin.x - sceneOrigin.x, it.origin.y - sceneOrigin.y,
                                    it.size.width, it.size.height))
                            } }))
                        })
                    }
                    withContext(Dispatchers.IO) {
                        val folder = File(context.cacheDir, "glass1z/controls").apply { deleteRecursively(); mkdirs() }
                        bitmaps.forEachIndexed { i, bitmap ->
                            File(folder, "frame-%02d.png".format(i)).outputStream().use {
                                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                            }
                        }
                        File(folder, "frames.json").writeText(JSONObject().apply {
                            put("density", density.density); put("captureWidth", rect.width())
                            put("captureHeight", rect.height()); put("frameCount", CoreControlFrameScript.FRAMES)
                            put("marker", "8 little-endian cells, x=8+3*bit dp, y=8..14 dp, code=frame+1")
                            put("unavailable", "magenta 24x8 dp bar centred in the control")
                            put("records", records)
                        }.toString(2))
                    }
                    result = "Saved ${CoreControlFrameScript.FRAMES} frames / cache glass1z/controls"
                } catch (error: Exception) {
                    result = "Stopped / ${error.javaClass.simpleName}"
                } finally {
                    bitmaps.forEach { it.recycle() }
                    running = false
                    frame = -1
                }
            }
        }) { Text("Record control frames") }
        BoxWithConstraints(Modifier.height(320.dp).clipToBounds().onGloballyPositioned {
            sceneOrigin = it.localToRoot(Offset.Zero)
            val b = it.boundsInWindow()
            captureRect = AndroidRect(b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(),
                b.bottom.roundToInt())
        }) {
            val width = maxWidth
            if (CoreControlFrameScript.sourcePresent(f)) {
                // Both sources share revision, bounds and root transform; only the selected one is passed on.
                for ((handle, phase) in listOf(first to 1, second to 2)) {
                    val revision = CoreControlFrameScript.revision(f)
                    Box(Modifier.requiredSize(width + 64.dp, 384.dp).coreBackdropSource(handle, revision)) {
                        Canvas(Modifier.matchParentSize()) {
                            drawCoreCheckerboard(phase + revision - 1, if (revision == 2) 3.dp.toPx() else 0f)
                        }
                    }
                }
                Spacer(Modifier.matchParentSize().drawWithContent { drawLayer(selected.layer) })
            } else {
                Box(Modifier.matchParentSize().background(Color.LightGray))
            }
            if (CoreControlFrameScript.mounted(f)) {
                val maxW = (353f - CoreControlFrameScript.shrinkDp(f)).dp
                Column(Modifier.offset((4 + CoreControlFrameScript.moveDp(f)).dp, 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoriCoreButton("Tiếp tục", {}, selected, unavailable,
                        Modifier.widthIn(max = maxW).onGloballyPositioned { bounds[0] = it.placementForProbe() })
                    MoriCoreButton("Tiếp tục", {}, selected, unavailable,
                        Modifier.widthIn(max = maxW).onGloballyPositioned { bounds[1] = it.placementForProbe() },
                        MoriCoreButtonVariant.Secondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        MoriCoreChip("Chuyến đi", false, {}, selected, unavailable,
                            Modifier.onGloballyPositioned { bounds[2] = it.placementForProbe() })
                        MoriCoreChip("Tất cả", true, {}, selected, unavailable,
                            Modifier.onGloballyPositioned { bounds[3] = it.placementForProbe() })
                    }
                }
            }
            Canvas(Modifier.matchParentSize()) {
                drawRect(Color.Magenta, Offset(6.dp.toPx(), 6.dp.toPx()), Size(28.dp.toPx(), 10.dp.toPx()))
                for (bit in 0..7) drawRect(if (((f + 1) shr bit) and 1 == 1) Color.White else Color.Black,
                    Offset((8 + 3 * bit).dp.toPx(), 8.dp.toPx()), Size(3.dp.toPx(), 6.dp.toPx()))
            }
        }
    }
}

private fun androidx.compose.ui.layout.LayoutCoordinates.placementForProbe(): CorePlacement {
    val w = size.width.toFloat(); val h = size.height.toFloat()
    return CorePlacement(localToRoot(Offset.Zero), localToRoot(Offset(w, 0f)), localToRoot(Offset(0f, h)), Size(w, h))
}

private fun android.content.Context.activityForProbe(): android.app.Activity = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.activityForProbe()
    else -> error("Debug probe needs Activity")
}
