package com.mori.memorymap.feature.plus.world

import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.feature.onboarding.GuideKind
import android.opengl.GLSurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.capture.rememberThumbnail
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.formatTimelineDay
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Built(val world: ThreadWorld, val atlas: android.graphics.Bitmap, val labels: ThreadAtlas.Labels)

/**
 * "Thế giới ký ức 3D" (Mori+), version 3 (2026-11-17): one's memories as a space-time world. The ground is a map of
 * one's own places; every photo floats above where it was taken, higher the newer it is, and one glowing thread runs
 * through them in time order. Turn it with a finger, pinch to come closer, tap a photo to fly to it; the time slider
 * and "Phát lại" move the present along the thread. Built on the device from one's own photos; nothing is sent.
 */
@Composable
fun WorldScreen(repository: MemoryRepository, onOpen: (Memory) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val all by repository.memories.collectAsState()
    val memories = all
    val reduceMotion = animatorScale() == 0f
    val noPlace = stringResource(R.string.world_no_place)
    val built by produceState<Built?>(null, memories) {
        val list = memories ?: return@produceState
        if (list.isEmpty()) return@produceState
        value = withContext(Dispatchers.IO) {
            val world = threadWorld(list)
            val format = DateFormat.getDateInstance(DateFormat.SHORT)
            val names = world.places.map { if (it.located) it.name else noPlace }
            val (bitmap, labels) = ThreadAtlas.build(world, { i -> repository.photo(world.cards[i].memory) },
                { format.format(Date(it)) }, names)
            Built(world, bitmap, labels)
        }
    }

    var renderer by remember { mutableStateOf<ThreadRenderer?>(null) }
    var surface by remember { mutableStateOf<GLSurfaceView?>(null) }
    var ready by remember { mutableStateOf(false) }
    var now by remember { mutableFloatStateOf(1f) }
    var playing by remember { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(-1) }
    val listener = remember {
        object : ThreadListener {
            override fun onReady() { ready = true }
            override fun onNow(now2: Float, card: Int, playing2: Boolean) { now = now2; playing = playing2; selected = card }
            override fun onSelect(card: Int) { selected = card }
        }
    }
    LaunchedEffect(renderer, built) {
        val r = renderer ?: return@LaunchedEffect
        val b = built ?: return@LaunchedEffect
        ready = false; now = 1f; playing = false; selected = -1
        r.load(b.world, b.atlas, b.labels)
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, surface) {
        val view = surface
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view?.onResume()
                Lifecycle.Event.ON_PAUSE -> { view?.onPause(); renderer?.pause() }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val world = built?.world
    Box(Modifier.fillMaxSize().background(Color(0xFF070A1A))) {
        if (memories?.isEmpty() != true) {
            val description = stringResource(R.string.world_view)
            AndroidView(factory = { ctx ->
                GLSurfaceView(ctx).also { view ->
                    view.setEGLContextClientVersion(2)
                    view.setEGLConfigChooser(ThreadConfigChooser())
                    view.preserveEGLContextOnPause = true
                    val r = ThreadRenderer(view, listener, reduceMotion)
                    view.setRenderer(r)
                    view.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                    renderer = r
                    surface = view
                }
            }, modifier = Modifier.fillMaxSize().semantics { contentDescription = description }.worldGestures(renderer))
        }

        // The top bar.
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xCC070A1A), Color.Transparent)))
            .statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val back = stringResource(R.string.detail_back)
                Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable(role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = back }, contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.detail_icon_back), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(Color.White))
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.world_title), Modifier.guideAnchor(R.string.world_title, R.string.world_hint, GuideKind.Screen).semantics { heading() }, color = Color.White,
                        style = MoriTypography.title, fontWeight = FontWeight.Bold)
                    if (world != null) Text(summary(world), color = Color(0xB3FFFFFF), style = MoriTypography.secondary, maxLines = 2)
                }
                if (world != null && ready) Pill(stringResource(R.string.world_overview)) { renderer?.overview(); selected = -1 }
            }
        }

        // Loading veil until the world is on the GPU.
        AnimatedVisibility(!ready || memories?.isEmpty() == true, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF070A1A), Color(0xFF1E1B45)))),
                contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(32.dp)) {
                    ThreadMark()
                    Text(stringResource(if (memories?.isEmpty() == true) R.string.world_empty else R.string.world_building),
                        color = Color.White, style = MoriTypography.title)
                }
            }
        }

        // The bottom: the chosen memory, then the time slider with play.
        if (world != null && ready) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6070A1A))))
            .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 12.dp, top = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val card = world.cards.getOrNull(selected)
            AnimatedVisibility(card != null, enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
                card?.let { c -> MemoryCard(c.memory, repository) { onOpen(c.memory) } }
            }
            if (card == null) Text(stringResource(R.string.world_hint), Modifier.fillMaxWidth(), color = Color(0x99FFFFFF),
                style = MoriTypography.secondary)
            TimeBar(world, now, playing,
                onScrub = { v -> now = v; playing = false; selected = world.cardAt(v); renderer?.scrub(v) },
                onSettled = { renderer?.select(world.cardAt(now)) },
                onPlay = { if (playing) renderer?.pause() else { playing = true; renderer?.play() } })
        }
    }
}

/** One finger turns the world, two pinch it closer, a short touch taps a photo; a sideways flick keeps it turning. */
private fun Modifier.worldGestures(renderer: ThreadRenderer?): Modifier = pointerInput(renderer) {
    val r = renderer ?: return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val start = down.position
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var moved = false
        var multi = false
        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) break
            if (pressed.size >= 2) {
                multi = true
                val zoom = event.calculateZoom()
                if (zoom != 1f) r.pinch(zoom)
            } else if (!multi) {
                val c = pressed[0]
                if (!moved && !isTap((c.position - start).x, (c.position - start).y, viewConfiguration.touchSlop)) moved = true
                if (moved) {
                    val d = c.positionChange()
                    if (d != Offset.Zero) r.drag(d.x / size.width, d.y / size.height)
                    tracker.addPosition(c.uptimeMillis, c.position)
                }
            }
            event.changes.forEach { it.consume() }
        }
        if (!moved && !multi) r.tap(start.x, start.y)
        else if (moved && !multi) r.fling(tracker.calculateVelocity().x / size.width)
    }
}

@Composable
private fun summary(world: ThreadWorld): String {
    val years = world.years.map { it.year }
    val span = when {
        years.isEmpty() -> ""
        years.first() == years.last() -> " · ${years.first()}"
        else -> " · ${years.first()}–${years.last()}"
    }
    return stringResource(R.string.world_summary, pluralStringResource(R.plurals.count_memories, world.cards.size, world.cards.size), world.places.count { it.located }.let { pluralStringResource(R.plurals.count_places, it, it) }) + span
}

@Composable
private fun TimeBar(world: ThreadWorld, now: Float, playing: Boolean, onScrub: (Float) -> Unit, onSettled: () -> Unit, onPlay: () -> Unit) {
    val at = world.cards.getOrNull(world.cardAt(now))
    val label = at?.let { c -> formatTimelineDay(c.memory.createdAtMillis) + (shortPlaceName(c.memory.placeName)?.let { " · $it" } ?: "") } ?: ""
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val play = stringResource(if (playing) R.string.world_pause else R.string.world_play)
        Box(Modifier.size(52.dp).guideAnchor(R.string.guide_world_play).clip(CircleShape).background(Color(0xFFFFD27A)).clickable(role = Role.Button, onClick = onPlay)
            .semantics { contentDescription = play }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(20.dp)) {
                val ink = Color(0xFF3A2400)
                if (playing) {
                    val w = size.width * 0.3f
                    drawRect(ink, Offset(size.width * 0.12f, 0f), androidx.compose.ui.geometry.Size(w, size.height))
                    drawRect(ink, Offset(size.width * 0.58f, 0f), androidx.compose.ui.geometry.Size(w, size.height))
                } else drawPath(Path().apply {
                    moveTo(size.width * 0.2f, 0f); lineTo(size.width, size.height / 2f); lineTo(size.width * 0.2f, size.height); close()
                }, ink)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(label, color = Color.White, style = MoriTypography.secondary, fontWeight = FontWeight.SemiBold, maxLines = 1)
            val title = stringResource(R.string.world_time)
            Slider(now, onScrub, Modifier.fillMaxWidth().height(36.dp).semantics { contentDescription = title; stateDescription = label },
                steps = (world.cards.size - 2).coerceAtLeast(0), onValueChangeFinished = onSettled,
                colors = SliderDefaults.colors(thumbColor = Color(0xFFFFD27A), activeTrackColor = Color(0xFFFF8A80),
                    inactiveTrackColor = Color(0x33FFFFFF), activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent))
        }
    }
}

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    Text(text, Modifier.guideAnchor(text).clip(CircleShape).background(Color(0x33FFFFFF)).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 9.dp), color = Color.White, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun MemoryCard(memory: Memory, repository: MemoryRepository, onOpen: () -> Unit) {
    val px = with(LocalDensity.current) { 72.dp.roundToPx() }
    val thumb = rememberThumbnail(repository.photo(memory), px)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xF2FFFFFF))
        .clickable(role = Role.Button, onClick = onOpen).padding(12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x22000000))) {
            thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(memory.title ?: shortPlaceName(memory.placeName) ?: stringResource(R.string.world_memory), color = Color(0xFF1B1B2F),
                style = MoriTypography.body, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(formatTimelineDay(memory.createdAtMillis) + (memory.placeName?.let { " · $it" } ?: ""), color = Color(0xFF55556A),
                style = MoriTypography.secondary, maxLines = 2)
        }
        Text(stringResource(R.string.world_open), color = Color(0xFF7C4DFF), fontWeight = FontWeight.Bold)
    }
}

/** The world's sign while it is built: three cards on a rising thread (drawn once, still). */
@Composable
private fun ThreadMark() {
    Canvas(Modifier.width(120.dp).height(90.dp)) {
        val thread = Path().apply {
            moveTo(size.width * 0.1f, size.height * 0.95f)
            cubicTo(size.width * 0.9f, size.height * 0.8f, size.width * 0.05f, size.height * 0.35f, size.width * 0.85f, size.height * 0.08f)
        }
        drawPath(thread, Brush.linearGradient(listOf(Color(0xFFFF6B7A), Color(0xFFFFD27A))),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()))
        val s = 22.dp.toPx()
        for ((x, y) in listOf(0.28f to 0.72f, 0.5f to 0.45f, 0.7f to 0.2f)) {
            drawRoundRect(Color(0xFFFAF7F0), Offset(size.width * x - s / 2, size.height * y - s / 2), androidx.compose.ui.geometry.Size(s, s),
                androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
            drawRect(Color(0xFF7AC8FF), Offset(size.width * x - s / 2 + 3.dp.toPx(), size.height * y - s / 2 + 3.dp.toPx()),
                androidx.compose.ui.geometry.Size(s - 6.dp.toPx(), s - 9.dp.toPx()))
        }
    }
}
