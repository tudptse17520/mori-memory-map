package com.mori.memorymap.feature.capture

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.feature.onboarding.guideAnchor
import kotlinx.coroutines.delay
import kotlin.math.ln

private val ZoomInk = Color(0xFF4C352A)
private val ZoomGold = Color(0xFFF5CB8C)
private val ZoomFace = Color(0xFAFFF9F1)
private val ZoomDepth = Color(0xF7EBDDD2)

@Composable
internal fun CameraZoomSelector(session: CameraSession, modifier: Modifier = Modifier) {
    val levels = session.presets
    if (levels.isEmpty()) return
    val min = levels.first()
    val max = levels.last()
    val haptic = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val cell = (46 * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp
    var drag by remember(levels) { mutableStateOf<Float?>(null) }
    var dialOpen by remember(levels) { mutableStateOf(false) }
    val ratio = (drag ?: session.zoom).coerceIn(min, max)
    val label = zoomControlLabel(ratio)
    val adjust = stringResource(R.string.capture_zoom_adjust)
    LaunchedEffect(dialOpen, drag != null) {
        if (dialOpen && drag == null) {
            delay(1_250)
            dialOpen = false
        }
    }
    BoxWithConstraints(modifier.widthIn(max = 224.dp).fillMaxWidth()
        .clip(CircleShape).background(Brush.verticalGradient(listOf(ZoomDepth, ZoomFace)))
        .border(1.dp, Color.White.copy(alpha = .24f), CircleShape).padding(3.dp)
        .guideAnchor(R.string.guide_zoom_title, R.string.guide_camera_zoom)
        .semantics {
            contentDescription = adjust
            stateDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(ratio, min..max)
            setProgress { next ->
                session.zoomTo(next.coerceIn(min, max))
                true
            }
        }
        .pointerInput(session, levels, rtl, haptic) {
            var start = 1f
            var distance = 0f
            val throttle = ZoomThrottle()
            detectHorizontalDragGestures(
                onDragStart = {
                    start = session.zoom
                    distance = 0f
                    drag = start
                    dialOpen = true
                },
                onDragEnd = {
                    throttle.flush()?.let(session::zoomTo)
                    drag = null
                },
                onDragCancel = { drag = null },
            ) { change, delta ->
                change.consume()
                distance += if (rtl) -delta else delta
                val next = dragZoom(start, distance, size.width.toFloat(), min, max)
                if (crossedLevel(drag ?: start, next, levels) != null) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                drag = next
                if (throttle.offer(SystemClock.uptimeMillis(), next)) session.zoomTo(next)
            }
        }) {
        val stops = zoomButtons(levels, (maxWidth / cell).toInt().coerceIn(1, 3))
        Crossfade(dialOpen, animationSpec = MoriMotion.smartAnimate(), label = "zoomDial") { expanded ->
            if (expanded) ZoomDial(label, ratio, min, max, rtl)
            else Row(Modifier.fillMaxWidth().selectableGroup()) {
                val current = selectedLevel(ratio, stops)
                stops.forEach { stop ->
                    val selected = current == stop
                    val fill by animateColorAsState(if (selected) ZoomGold else Color.Transparent, label = "zoomStopFill")
                    val description = stringResource(R.string.capture_zoom, zoomControlLabel(stop))
                    Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(CircleShape).background(fill)
                        .selectable(selected, role = Role.RadioButton) {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            session.zoomTo(stop)
                        }.semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
                        Text(zoomControlLabel(stop), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = ZoomInk, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomDial(label: String, ratio: Float, min: Float, max: Float, rtl: Boolean) {
    Column(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 13.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(label, color = ZoomInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Canvas(Modifier.fillMaxWidth().height(13.dp)) {
            val range = ln(max / min)
            val position = (ln(ratio.coerceIn(min, max) / min) / range).coerceIn(0f, 1f)
            val direction = if (rtl) -1f else 1f
            for (tick in 0..30) {
                val x = center.x + (tick / 30f - position) * size.width * direction
                if (x !in 0f..size.width) continue
                val major = tick % 5 == 0
                val edgeFade = (1f - kotlin.math.abs(x - center.x) / center.x).coerceIn(0f, 1f)
                drawLine(ZoomInk.copy(alpha = edgeFade * if (major) .72f else .37f),
                    Offset(x, size.height - (if (major) 9 else 5).dp.toPx()), Offset(x, size.height),
                    strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
            }
            drawLine(ZoomInk, Offset(center.x, 1.dp.toPx()), Offset(center.x, size.height - 1.dp.toPx()),
                strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

private fun zoomControlLabel(ratio: Float): String = zoomBubbleLabel(ratio).replace(".0×", "×")
