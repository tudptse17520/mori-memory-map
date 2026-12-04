package com.mori.memorymap.designsystem

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView

/**
 * Shared screen-transition rule from the 10 — Prototype Flows reactions: SMART_ANIMATE, EASE_OUT, 240 ms.
 * Figma EASE_OUT is cubic-bezier(0, 0, 0.58, 1) = Compose [EaseOut]. Compose scales every duration by the system
 * animator duration scale, so "Remove animations" / animator scale 0 ends the transition immediately (springs too).
 *
 * UI17 I adds the motion tokens every screen shares: two springs (stiff for controls, soft for sheets and sliding
 * content), three durations, an emphasized easing for things entering, and a bounded stagger for lists.
 */
object MoriMotion {
    const val SMART_ANIMATE_MILLIS = 240

    fun <T> smartAnimate(): FiniteAnimationSpec<T> = tween(SMART_ANIMATE_MILLIS, easing = EaseOut)

    /** Quick feedback (press, small state change). */
    const val QUICK_MILLIS = 120

    /** Pages moving in and out. */
    const val PAGE_MILLIS = 300

    /** Things arriving on screen: fast out of the gate, a long soft settle (iOS-like). */
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Controls: settles quickly, no visible bounce. */
    fun <T> stiff(): SpringSpec<T> = spring(dampingRatio = 0.86f, stiffness = 700f)

    /** Sheets, indicators, sliding content: a touch of give. */
    fun <T> soft(): SpringSpec<T> = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = 300f)

    /** Pressed controls shrink to this scale. */
    const val PRESSED_SCALE = 0.97f

    /** Delay of list item [index] when a list first appears: 30 ms apart, never more than 6 steps (180 ms). */
    fun staggerMillis(index: Int): Int = index.coerceIn(0, 6) * 30
}

/** The scale a control is drawn at: [MoriMotion.PRESSED_SCALE] while pressed (and enabled), else 1. Pure. */
fun pressScale(pressed: Boolean, enabled: Boolean): Float = if (pressed && enabled) MoriMotion.PRESSED_SCALE else 1f

/**
 * Press feedback (UI17 I): the control shrinks a little while pressed, with the stiff spring, drawn in the layer only
 * (no relayout, no recomposition of its content). Animator scale 0 makes it instant.
 */
@Composable
fun Modifier.moriPress(interactionSource: InteractionSource, enabled: Boolean = true): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(pressScale(pressed, enabled), MoriMotion.stiff(), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** The glyph gets a small spring response while its tap target stays fixed. */
@Composable
internal fun Modifier.moriIconPress(source: InteractionSource, tilt: Boolean = false): Modifier {
    val pressed by source.collectIsPressedAsState()
    val response = animateFloatAsState(
        if (pressed) 1f else 0f,
        if (pressed) MoriMotion.stiff() else spring(dampingRatio = .63f, stiffness = 570f),
        label = "iconPress",
    )
    return graphicsLayer {
        val progress = response.value
        scaleX = 1f - .13f * progress
        scaleY = scaleX
        if (tilt) rotationZ = -7f * progress
    }
}

/** The system's own key-press haptic; it follows the user's "touch feedback" setting (off: nothing). */
@Composable
fun rememberPressHaptic(): () -> Unit {
    val view = LocalView.current
    return { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
}

/** How the app moves from one route entry to the next (UI17 I). */
enum class RouteMotion { Push, Pop, Fade }

/**
 * Push for a new entry (its id is higher), Pop going back, Fade between two tabs (they are siblings, not a deeper
 * level) or when nothing changed. Pure.
 */
fun routeMotion(fromId: Long, toId: Long, fromTab: Boolean, toTab: Boolean): RouteMotion = when {
    fromTab && toTab -> RouteMotion.Fade
    toId > fromId -> RouteMotion.Push
    toId < fromId -> RouteMotion.Pop
    else -> RouteMotion.Fade
}
