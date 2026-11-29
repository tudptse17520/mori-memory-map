package com.mori.memorymap.feature.capture

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R

private enum class Opening { Tap, Pinch, Drag, Cancel }

/**
 * The viewfinder's touch (owner request 2026-11-11), above the frames and below the card's buttons:
 * - tap: focus and exposure there, with the ring landing on the spot;
 * - double tap: flip the camera;
 * - hold: lock focus and exposure there (a padlock on the ring);
 * - drag up or down while a ring is shown: brighter or darker (the sun moves);
 * - pinch: zoom, with a tick at each level and the ratio in a bubble.
 * TalkBack: the viewfinder focuses at its centre on a double tap, and has "Sáng hơn" / "Tối hơn" actions.
 */
@Composable
internal fun ViewfinderGestures(session: CameraSession, fx: ViewfinderFx, onFlip: () -> Unit, onLock: () -> Unit) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val throttle = remember(session) { ZoomThrottle() }
    val sunSpan = with(density) { 220.dp.toPx() }
    val doubleSlop = with(density) { 56.dp.toPx() }
    val last = remember { LongArray(1) }
    val lastAt = remember { FloatArray(2) }
    fun focus(at: Offset, lock: Boolean) {
        if (!lock) session.exposeTo(0)
        fx.exposure = 0f
        val id = fx.showFocus(scope, at, lock)
        if (lock) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onLock()
        }
        session.focusAt(at.x, at.y, lock) { ok -> fx.focusResult(scope, id, ok, view) }
    }
    fun expose(index: Int) {
        val before = session.exposure
        session.exposeTo(index)
        if (session.exposure != before && session.exposure == 0) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        fx.exposure = exposureFraction(session.exposure, session.exposureRange)
    }
    val description = stringResource(R.string.capture_viewfinder)
    val focusCentre = stringResource(R.string.capture_focus_centre)
    val brighter = stringResource(R.string.capture_brighter)
    val darker = stringResource(R.string.capture_darker)
    val size = remember { FloatArray(2) }
    Box(Modifier.fillMaxSize()
        .clearAndSetSemantics {
            contentDescription = description
            onClick(focusCentre) { focus(Offset(size[0] / 2f, size[1] / 2f), lock = false); true }
            if (!session.exposureRange.isEmpty()) customActions = listOf(
                CustomAccessibilityAction(brighter) { expose(session.exposure + 1); true },
                CustomAccessibilityAction(darker) { expose(session.exposure - 1); true },
            )
        }
        .pointerInput(session) {
            size[0] = this.size.width.toFloat()
            size[1] = this.size.height.toFloat()
            awaitEachGesture {
                val down = awaitFirstDown()
                val slop = viewConfiguration.touchSlop
                val opening = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    firstMove(down.id, down.position, slop)
                }
                when (opening) {
                    Opening.Tap -> {
                        val now = down.uptimeMillis
                        if (isDoubleTap(last[0], lastAt[0], lastAt[1], now, down.position.x, down.position.y,
                                viewConfiguration.doubleTapTimeoutMillis, doubleSlop)) {
                            last[0] = 0L
                            fx.clearFocus()
                            onFlip()
                        } else {
                            last[0] = now
                            lastAt[0] = down.position.x
                            lastAt[1] = down.position.y
                            focus(down.position, lock = false)
                        }
                    }
                    Opening.Pinch -> {
                        val start = session.zoom
                        var scale = 1f
                        var shown = start
                        fx.showBubble(scope, start, lifted = false)
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                            if (event.changes.count { it.pressed } < 2) continue
                            scale *= event.calculateZoom()
                            val next = pinchZoom(start, scale, session.minZoom, session.maxZoom)
                            if (crossedLevel(shown, next, session.presets) != null) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            shown = next
                            if (throttle.offer(System.nanoTime() / 1_000_000, next)) session.zoomTo(next)
                            fx.showBubble(scope, next, lifted = false)
                            event.changes.forEach { it.consume() }
                        }
                        throttle.flush()?.let(session::zoomTo)
                        fx.showBubble(scope, shown, lifted = true)
                    }
                    null, Opening.Drag -> {
                        // A hold locks focus where the finger is; a drag after a tap (or the hold) sets the exposure.
                        if (opening == null) focus(down.position, lock = true)
                        if (fx.focusAt != null && !session.exposureRange.isEmpty()) {
                            val start = session.exposure
                            fx.sunTrack = 1f
                            fx.rest(scope)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed || event.changes.count { it.pressed } > 1) break
                                expose(dragExposure(start, change.position.y - down.position.y, sunSpan, session.exposureRange))
                                change.consume()
                            }
                            fx.sunTrack = 0f
                            fx.rest(scope)
                        }
                    }
                    Opening.Cancel -> Unit
                }
            }
        })
}

/** Waits for what the first finger does: lifts (tap), a second finger (pinch), or moves past [slop] (drag). */
private suspend fun AwaitPointerEventScope.firstMove(id: PointerId, from: Offset, slop: Float): Opening {
    while (true) {
        val event = awaitPointerEvent()
        if (event.changes.count { it.pressed } >= 2) return Opening.Pinch
        val change = event.changes.firstOrNull { it.id == id } ?: return Opening.Cancel
        if (change.isConsumed) return Opening.Cancel
        if (!change.pressed) {
            change.consume()
            return Opening.Tap
        }
        if ((change.position - from).getDistance() > slop) return Opening.Drag
    }
}
