package com.mori.memorymap.feature.onboarding

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import kotlinx.coroutines.delay

internal class ScreenGuideProgress(context: Context, private val account: String?) {
    private val prefs = context.getSharedPreferences("screen-guides-v1", Context.MODE_PRIVATE)
    private val scope = "seen/${account ?: "signed-out"}/"
    private val firstSession = "new-account-guide/$account"
    private val replayAll = scope + "replay-all"
    var revision by mutableIntStateOf(0)
        private set

    fun seen(surface: String): Boolean = prefs.getBoolean(scope + surface, false)

    fun replayRequested(surface: String): Boolean = prefs.getBoolean(scope + "replay/$surface", false)

    fun authenticated(created: Boolean) {
        if (account == null) return
        prefs.edit().putBoolean(firstSession, created).apply {
            if (!created) prefs.all.keys.filter { it.startsWith(scope + "replay/") || it == replayAll }
                .forEach(::remove)
        }.apply()
        revision++
    }

    fun shouldOffer(surface: String, replayOnly: Boolean = false): Boolean = shouldOfferScreenGuide(
        automatic = account != null && (prefs.getBoolean(firstSession, false) || prefs.getBoolean(replayAll, false)),
        replay = replayRequested(surface), finished = seen(surface), replayOnly = replayOnly,
    )

    fun completed(surface: String, lesson: String, shared: Boolean): Boolean =
        !prefs.getBoolean(scope + "replay/$surface", false) &&
            prefs.getBoolean(scope + lessonKey(surface, lesson, shared), false)

    fun complete(surface: String, lesson: String, shared: Boolean) {
        prefs.edit().putBoolean(scope + lessonKey(surface, lesson, shared), true).apply()
    }

    private fun lessonKey(surface: String, lesson: String, shared: Boolean): String =
        if (shared) "lesson/shared/$lesson" else "lesson/$surface/$lesson"

    fun finish(surface: String) {
        prefs.edit().putBoolean(scope + surface, true).remove(scope + "replay/$surface").apply()
        revision++
    }

    fun replay(surface: String) {
        val prefix = scope + "lesson/$surface/"
        prefs.edit().remove(scope + surface).apply {
            prefs.all.keys.filter { it.startsWith(prefix) }.forEach(::remove)
            putBoolean(scope + "replay/$surface", true)
        }.apply()
        revision++
    }

    fun replayAll(home: String) {
        val saved = prefs.all.keys.filter { it.startsWith(scope) }
        prefs.edit().apply {
            saved.forEach(::remove)
            putBoolean(scope + "replay/$home", true)
            putBoolean(replayAll, true)
        }.apply()
        revision++
    }
}

internal fun shouldOfferScreenGuide(automatic: Boolean, replay: Boolean, finished: Boolean, replayOnly: Boolean): Boolean =
    !finished && (replay || automatic && !replayOnly)

internal enum class GuideKind(@StringRes val description: Int) {
    Action(R.string.guide_action), Field(R.string.guide_field), Choice(R.string.guide_choice),
    Toggle(R.string.guide_toggle), Scroll(R.string.guide_scroll), Image(R.string.guide_image),
    Screen(R.string.guide_screen), Back(R.string.guide_back),
}

internal val LocalScreenGuideProgress = staticCompositionLocalOf<ScreenGuideProgress?> { null }
private val LocalGuideTargets = staticCompositionLocalOf<Targets?> { null }

private data class Target(
    val title: String,
    val body: String,
    val kind: GuideKind,
    val lesson: String,
    val shared: Boolean,
    val requester: BringIntoViewRequester,
    val topLeft: Offset,
    val size: IntSize,
    val bounds: Rect,
)

private class Targets {
    val items = mutableStateMapOf<Any, Target>()
    var panels by mutableIntStateOf(0)
}

@Composable
internal fun Modifier.guideAnchor(
    @StringRes title: Int,
    @StringRes body: Int = 0,
    kind: GuideKind = GuideKind.Action,
    enabled: Boolean = true,
): Modifier {
    if (LocalGuideTargets.current == null || !enabled) return this
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    val lesson = resources.getResourceEntryName(title) + if (body == 0) "" else "/" + resources.getResourceEntryName(body)
    return registerGuideAnchor(stringResource(title), kind, if (body == 0) null else stringResource(body),
        lesson, shared = body != 0)
}

@Composable
internal fun Modifier.guideAnchor(
    title: String,
    kind: GuideKind = GuideKind.Action,
    body: String? = null,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    return registerGuideAnchor(title, kind, body, title, shared = false)
}

@Composable
private fun Modifier.registerGuideAnchor(
    title: String, kind: GuideKind, body: String?, lesson: String, shared: Boolean,
): Modifier {
    val scope = LocalGuideTargets.current ?: return this
    if (title.isBlank()) return this
    val identity = remember(scope) { Any() }
    val requester = remember(scope) { BringIntoViewRequester() }
    val description = body?.takeIf { it.isNotBlank() } ?: stringResource(kind.description)
    DisposableEffect(scope, identity) { onDispose { scope.items.remove(identity) } }
    return bringIntoViewRequester(requester).onGloballyPositioned { coordinates ->
        if (coordinates.isAttached && coordinates.size.width > 0 && coordinates.size.height > 0) {
            scope.items[identity] = Target(title, description, kind, lesson, shared, requester,
                coordinates.positionInRoot(), coordinates.size, coordinates.boundsInRoot())
        }
    }
}

@Composable
internal fun GuidedScreen(surface: String, enabled: Boolean, onlyLesson: String? = null, replayOnly: Boolean = false,
    onFinished: () -> Unit = {}, content: @Composable () -> Unit) {
    GuidedSurface(surface, enabled, panel = false, onlyLesson = onlyLesson, replayOnly = replayOnly,
        onFinished = onFinished, content = content)
}

@Composable
internal fun GuidedPanel(surface: String, content: @Composable () -> Unit) {
    val parent = LocalGuideTargets.current
    DisposableEffect(parent) {
        if (parent != null) parent.panels++
        onDispose { if (parent != null) parent.panels-- }
    }
    GuidedSurface("panel/$surface", true, panel = true, content = content)
}

@Composable
private fun GuidedSurface(surface: String, enabled: Boolean, panel: Boolean, onlyLesson: String? = null,
    replayOnly: Boolean = false,
    onFinished: () -> Unit = {}, content: @Composable () -> Unit) {
    val progress = LocalScreenGuideProgress.current
    val revision = progress?.revision
    val pending = remember(progress, surface, revision, enabled, replayOnly) {
        progress?.shouldOffer(surface, replayOnly) == true
    }
    val targets = remember(progress, surface) { Targets() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var plan by remember(progress, surface, pending) { mutableStateOf<List<Any>>(emptyList()) }
    var index by remember(progress, surface, pending) { mutableIntStateOf(0) }
    val key = plan.getOrNull(index)
    val target = key?.let(targets.items::get)
    val density = LocalDensity.current
    val margin = with(density) { 16.dp.toPx() }
    val collect = enabled && pending
    val active = collect && plan.isNotEmpty() && targets.panels == 0
    com.mori.memorymap.feature.map.KeepBottomNavVisible(active)
    val finish = { progress?.finish(surface); onFinished() }
    var positioned by remember(surface, plan, index, active, viewport) { mutableStateOf(false) }
    val bounds = if (positioned) target?.guideBounds(origin, viewport) else null

    LaunchedEffect(collect, targets.items.size, targets.panels, plan.isEmpty()) {
        if (!collect || plan.isNotEmpty() || targets.items.isEmpty() || targets.panels > 0) return@LaunchedEffect
        delay(if (panel) 300 else 570)
        val ordered = targets.items.entries.sortedWith(compareBy(
            { it.value.topLeft.y }, { it.value.topLeft.x },
        )).distinctBy { it.value.lesson }.filter {
            (onlyLesson == null || it.value.lesson.substringBefore('/') == onlyLesson) &&
                progress?.completed(surface, it.value.lesson, it.value.shared) != true
        }
        val actions = ordered.filter { it.value.kind != GuideKind.Screen && it.value.kind != GuideKind.Back }
        val chosen = actions.ifEmpty { ordered.filter { it.value.kind == GuideKind.Screen } }
        if (chosen.any { it.value.bounds.width >= 12 && it.value.bounds.height >= 12 }) {
            plan = chosen.map { it.key }
        }
    }
    LaunchedEffect(key, target?.requester, active, viewport) {
        if (!active || viewport.height <= 0) return@LaunchedEffect
        // Scroll even a partially visible target. A clipped target can already have nonzero bounds.
        target?.let {
            val height = minOf(it.size.height.toFloat(), viewport.height * .42f)
            it.requester.bringIntoView(Rect(0f, -margin, it.size.width.toFloat(), height + margin))
        }
        // Let placement (including the clipped bounds from scroll containers) catch up before the spotlight.
        withFrameNanos { }
        withFrameNanos { }
        val current = key?.let(targets.items::get)
        if (current?.guideBounds(origin, viewport) != null) positioned = true
        else if (index >= plan.lastIndex) finish() else index++
    }
    Box((if (panel) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
        .onSizeChanged { viewport = it }.onGloballyPositioned { origin = it.positionInRoot() }) {
        Box(if (active && bounds != null) Modifier.clearAndSetSemantics {} else Modifier) {
            CompositionLocalProvider(LocalGuideTargets provides targets.takeIf { collect }, content = content)
        }
        if (active && target != null && bounds != null) {
            SpotlightGuide(target.title, target.body, index, plan.size, bounds,
                onNext = {
                    progress?.complete(surface, target.lesson, target.shared)
                    if (index >= plan.lastIndex) finish() else index++
                }, onSkip = finish, panel = panel, modifier = Modifier.matchParentSize())
        }
    }
}

private fun Target.guideBounds(origin: Offset, viewport: IntSize): Rect? {
    val local = bounds.translate(-origin).intersect(Rect(0f, 0f, viewport.width.toFloat(), viewport.height.toFloat()))
    if (local.width < 12f || local.height < 12f) return null
    return local.copy(bottom = minOf(local.bottom, local.top + viewport.height * .42f))
}
