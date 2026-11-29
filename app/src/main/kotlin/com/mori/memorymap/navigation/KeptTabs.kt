package com.mori.memorymap.navigation

import android.os.SystemClock
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import kotlinx.coroutines.delay
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mori.memorymap.designsystem.LocalTabShown
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.TabShown

/** The key of the route page [entry] belongs to: its main tabs' group, or the entry itself. */
internal fun routePageKey(entry: BackStackEntry): Any = entry.tabGroup?.let { "tabs-$it" } ?: entry.id

/**
 * What the route AnimatedContent moves between: a page per entry, and one page for all main tabs of a Memory Map, so a
 * tab switch is not a route transition at all (it would recompose the whole page on every frame of its fade). Equal by
 * key; [entry] is the entry the page was opened with (the tab shown then, for a tabs page).
 */
@Stable
internal class RoutePage(val entry: BackStackEntry) {
    val key: Any = routePageKey(entry)
    override fun equals(other: Any?) = other is RoutePage && other.key == key
    override fun hashCode() = key.hashCode()
}

/**
 * The four main tabs of one Memory Map, kept alive (owner decision 2026-11-12: switching tabs must be smooth and never
 * stutter). Measured on Samsung (r8Check) before: every switch built the whole tab again (60–76 ms on its first frame)
 * and tore the old one down (the map alone ~35 ms), 6–9 frames lost at 120 Hz each time; with KeptTabs the switch frame
 * is ~25 ms and nothing is built or torn down.
 *
 * A tab is composed the first time it is shown, or built in advance while the user is idle, and then stays. The
 * shown tab fades in over the one it replaces, which stays still underneath (one layer fading, not two). Every other
 * tab stays laid out but is not drawn, touched or read; it is held at most CREATED (a map stops drawing, lifecycle-aware
 * collection pauses, Back handlers stand down) and takes no part in shared-photo transitions
 * ([com.mori.memorymap.designsystem.tabShown]). [selected] is the tab to show, [prewarm] the tabs to build in advance,
 * [content] draws a tab's screen.
 */
@Composable
internal fun KeptTabs(selected: BackStackEntry, prewarm: List<AppRoute>,
    content: @Composable (BackStackEntry) -> Unit) {
    // Plain memory updated while composing: [selected] changing, or [warmed] after a tab built in advance, recomposes.
    val tabs = remember { LinkedHashMap<AppRoute, BackStackEntry>() }
    tabs[selected.route] = selected
    var warmed by remember { mutableIntStateOf(0) }
    val last = remember { arrayOf(selected.route) }
    val switch = remember(selected.route) {
        TabSwitch(from = last[0].takeIf { it != selected.route }).also { last[0] = selected.route }
    }
    LaunchedEffect(switch) {
        if (switch.from != null) switch.alpha.animateTo(1f, MoriMotion.smartAnimate())
        switch.done = true
    }
    // The first visit of a tab builds it from nothing (measured 115–211 ms on Samsung, debug build). While the user
    // leaves the screen alone, the other tabs are built in advance, hidden, one at a time; their entrances wait until
    // they are first shown (MoriEntranceHost). A touch or a switch puts it off.
    val touch = remember { TouchWatch() }
    val currentSwitch by rememberUpdatedState(switch)
    LaunchedEffect(prewarm, selected.tabGroup) {
        val group = selected.tabGroup ?: return@LaunchedEffect
        for (route in prewarm) {
            if (route in tabs) continue
            while (!(touch.quietFor(PREWARM_QUIET_MILLIS) && currentSwitch.done)) delay(PREWARM_POLL_MILLIS)
            if (route in tabs) continue
            // Not on the stack: an entry of this tab group only to key its ViewModels and state (replaced when shown).
            tabs[route] = BackStackEntry(route, PREWARM_ID - route.ordinal, null, group)
            warmed++
            delay(PREWARM_POLL_MILLIS)
        }
    }
    Box(Modifier.fillMaxSize().pointerInput(touch) { touch.watch(this) }) {
        warmed // read: a tab added in advance recomposes this
        tabs.forEach { (route, entry) ->
            key(route) {
                val shown = route == selected.route
                val under = !switch.done && route == switch.from
                KeptTab(shown, under, switch, entry, content)
            }
        }
    }
}

private const val PREWARM_QUIET_MILLIS = 1_200L
private const val PREWARM_POLL_MILLIS = 300L
private const val PREWARM_ID = -1_000L

/** When the user last touched the screen, watched without taking any touch. */
private class TouchWatch {
    private var down = false
    private var lastMillis = SystemClock.uptimeMillis()

    fun quietFor(millis: Long) = !down && SystemClock.uptimeMillis() - lastMillis >= millis

    suspend fun watch(scope: PointerInputScope) = scope.awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            down = event.changes.any { it.pressed }
            lastMillis = SystemClock.uptimeMillis()
        }
    }
}

/** One switch: the tab it comes [from] (null: nothing to fade from) and the shown tab's fade. */
private class TabSwitch(val from: AppRoute?) {
    val alpha = Animatable(if (from == null) 1f else 0f)
    var done by mutableStateOf(from == null)
}

@Composable
private fun KeptTab(shown: Boolean, under: Boolean, switch: TabSwitch, entry: BackStackEntry,
    content: @Composable (BackStackEntry) -> Unit) {
    val parent = LocalLifecycleOwner.current
    val lifecycle = remember(parent) { TabLifecycle(parent.lifecycle) }
    DisposableEffect(lifecycle) {
        lifecycle.attach()
        onDispose { lifecycle.detach() }
    }
    // Provided once and never replaced (a replaced value would rebuild the whole tab); only their state changes,
    // after this composition is applied, so lifecycle events (a map pausing) are not dispatched while composing.
    val visibility = remember { TabShown(shown) }
    SideEffect {
        lifecycle.active = shown || under
        visibility.shown = shown
    }
    val visible = shown || under
    val fading = shown && !switch.done
    // Each piece rebuilt only when what it depends on changes: a new draw or pointer block on every switch would make
    // every kept tab record its drawing again.
    val fade = remember(fading, switch) {
        if (fading) Modifier.graphicsLayer { alpha = switch.alpha.value } else Modifier
    }
    val hide = remember(visible) {
        // A hidden tab stays laid out where it is (placing a whole tab again made a switch slow) but is not drawn and
        // not read by TalkBack.
        if (visible) Modifier else Modifier.drawWithContent { }.clearAndSetSemantics { }
    }
    // The shown tab, on top, takes every touch that lands on it, so none reaches a tab below.
    val touches = remember(shown) { if (shown) Modifier.pointerInput(Unit) { } else Modifier }
    Box(Modifier.zIndex(if (shown) 1f else 0f).then(fade).then(hide).then(touches)) {
        // Back handlers and lifecycle-aware collection follow this lifecycle: below STARTED a hidden tab takes no Back.
        CompositionLocalProvider(LocalLifecycleOwner provides lifecycle, LocalTabShown provides visibility) {
            content(entry)
        }
    }
}

/** A tab's lifecycle: its parent's while [active], at most CREATED otherwise. */
private class TabLifecycle(private val parent: Lifecycle) : LifecycleOwner, LifecycleEventObserver {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry
    var active = true
        set(value) {
            if (field == value) return
            field = value
            sync()
        }

    fun attach() {
        parent.addObserver(this)
        sync()
    }

    fun detach() = parent.removeObserver(this)

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) = sync()

    private fun sync() {
        if (registry.currentState == Lifecycle.State.DESTROYED) return
        val state = parent.currentState
        registry.currentState = if (active) state else minOf(state, Lifecycle.State.CREATED)
    }
}
