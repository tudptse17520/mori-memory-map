package com.mori.memorymap.feature.map

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.mori.memorymap.designsystem.MoriMotion
import kotlinx.coroutines.delay

private const val NavIdleMillis = 4_000L

internal class BottomNavVisibility {
    var revision by mutableIntStateOf(0)
        private set
    var touching by mutableStateOf(false)
    var holds by mutableIntStateOf(0)

    fun reveal() { revision++ }
}

internal val LocalBottomNavVisibility = staticCompositionLocalOf<BottomNavVisibility?> { null }
internal val LocalBottomNavProgress = staticCompositionLocalOf<State<Float>?> { null }

@Composable
internal fun KeepBottomNavVisible(keep: Boolean) {
    val nav = LocalBottomNavVisibility.current
    DisposableEffect(nav, keep) {
        if (keep && nav != null) {
            nav.holds++
            onDispose { nav.holds-- }
        } else onDispose { }
    }
}

@Composable
internal fun BottomNavTouchHost(destination: Any, hasNav: Boolean, tour: Boolean, content: @Composable BoxScope.() -> Unit) {
    val nav = remember { BottomNavVisibility() }
    val manager = LocalContext.current.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    val accessibility = remember(manager) { mutableStateOf(manager.isTouchExplorationEnabled) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { accessibility.value = it }
        manager.addTouchExplorationStateChangeListener(listener)
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
    val pinned = tour || accessibility.value || nav.holds > 0
    val revision = nav.revision
    val touching = nav.touching
    val idle = remember(destination) { mutableStateOf(false) }
    LaunchedEffect(idle, hasNav, pinned, touching, revision) {
        // A tap or drag can finish on the same control even when the dock was tucked away.
        if (hasNav && !pinned && touching) return@LaunchedEffect
        idle.value = false
        if (!hasNav || pinned) return@LaunchedEffect
        delay(NavIdleMillis)
        idle.value = true
    }
    val progress = animateFloatAsState(if (idle.value) 0f else 1f,
        tween(if (idle.value) 260 else 350, easing = MoriMotion.EmphasizedDecelerate), label = "bottomNavVisibility")
    CompositionLocalProvider(LocalBottomNavVisibility provides nav, LocalBottomNavProgress provides progress) {
        Box(Modifier.fillMaxSize().then(if (hasNav) Modifier.pointerInput(nav) {
            // Observe before children handle the pointer, including native map touches. Leave the events available.
            try {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    nav.touching = true
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                    nav.touching = false
                    nav.reveal()
                }
            } finally {
                nav.touching = false
            }
        } else Modifier), content = content)
    }
}
