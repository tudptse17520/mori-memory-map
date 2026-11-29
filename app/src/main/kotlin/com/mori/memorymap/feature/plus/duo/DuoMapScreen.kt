package com.mori.memorymap.feature.plus.duo

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.BuildConfig
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.map.MAP_BACKGROUND_COLOR
import com.mori.memorymap.feature.map.vietmapRasterStyle
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.plus.PlusGold
import com.mori.memorymap.feature.plus.PlusPill
import com.mori.memorymap.feature.plus.PlusScaffold
import com.mori.memorymap.feature.plus.SocialPlusViewModel
import com.mori.memorymap.feature.plus.duo
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

private val Warm = Color(0xFFFFB25E)
private val Cool = Color(0xFF5EC8FF)
private val Bloom = Color(0xFFFFD27A)
private val Petal = Color(0xFFFF8FB8)
private val Day = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val Month = DateTimeFormatter.ofPattern("MM/yyyy")

/**
 * "Bản đồ đôi" (Mori+; owner 2026-11-17: a premium redesign). Two lights, the user's and the friend's, fly in from either
 * side and meet in a burst; the numbers count up; then on a real map of where they have been (a night picture of the
 * Vietmap tiles, made once, not a live map) their two journeys draw themselves in time as glowing trails, warm and cool,
 * and every place both stood blooms when the second of them gets there. A shared timeline under it can be dragged to
 * any day. Everything plays once, then rests; with system animations off it shows the end at once.
 */
@Composable
internal fun DuoMapScreen(viewModel: SocialPlusViewModel, memories: MemoryRepository, onBack: () -> Unit) {
    val overview by viewModel.overview.collectAsState()
    val mine by memories.memories.collectAsState()
    val zone = remember { ZoneId.systemDefault() }
    val friends = overview?.friends.orEmpty()
    var pick by remember(friends) { mutableStateOf(friends.firstOrNull()) }
    val friend = pick
    val stats = remember(overview, mine, friend) {
        friend?.let { f -> overview?.let { duo(mine.orEmpty(), it.received, it.sent, f.pairId, zone) } }
    }
    val journey = remember(overview, mine, friend) {
        friend?.let { f -> overview?.let { duoJourney(mine.orEmpty(), it.received, f.pairId, zone) } }
    }
    val still = animatorScale() == 0f
    val intro = remember(friend?.pairId) { Animatable(if (still) 1f else 0f) }
    val count = remember(friend?.pairId) { Animatable(if (still) 1f else 0f) }
    val play = remember(friend?.pairId) { Animatable(if (still) 1f else 0f) }
    val scope = rememberCoroutineScope()
    fun replay() = scope.launch {
        play.snapTo(0f)
        play.animateTo(1f, tween(if (still) 0 else 5_200, easing = LinearEasing))
    }
    LaunchedEffect(friend?.pairId) {
        if (still) return@LaunchedEffect
        intro.animateTo(1f, tween(1_400, easing = FastOutSlowInEasing))
        launch { count.animateTo(1f, tween(1_300, easing = FastOutSlowInEasing)) }
        play.animateTo(1f, tween(5_200, easing = LinearEasing))
    }
    val you = stringResource(R.string.duo_you)
    PlusScaffold(stringResource(R.string.plus_duo), onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                friends.forEach { f ->
                    PlusPill(f.name, Modifier.clickable(role = Role.Tab) { pick = f }, colour = if (f == friend) PlusGold else Color(0x26FFFFFF),
                        textColour = if (f == friend) Color(0xFF3A2400) else Color.White)
                }
            }
            if (overview != null && friends.isEmpty()) Text(stringResource(R.string.duo_no_friends), color = Color(0xB3FFFFFF), style = MoriTypography.secondary)
            if (friend == null || stats == null) return@Column
            Meeting(you, friend.name, intro.value, Modifier.fillMaxWidth().height(150.dp))
            Text(stringResource(R.string.duo_and, you, friend.name), Modifier.fillMaxWidth().graphicsLayer { alpha = intro.value },
                color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(stats.crossings.size, stringResource(R.string.duo_places), count.value, 0f, Modifier.weight(1f))
                Stat(stats.sameDays, stringResource(R.string.duo_same_days), count.value, 0.12f, Modifier.weight(1f))
                Stat(stats.exchanged, stringResource(R.string.duo_exchanged), count.value, 0.24f, Modifier.weight(1f))
            }
            if (journey == null) {
                Text(stringResource(R.string.duo_no_places), color = Color(0xB3FFFFFF), style = MoriTypography.secondary)
            } else {
                Box(Modifier.graphicsLayer {
                    val k = ((intro.value - 0.55f) / 0.45f).coerceIn(0f, 1f)
                    alpha = k; scaleX = 0.94f + 0.06f * k; scaleY = 0.94f + 0.06f * k
                }) {
                    DuoMapCard(journey, you, friend.name, play.value)
                }
                Timeline(journey, play.value, onSeek = { f -> scope.launch { play.stop(); play.snapTo(f) } }, onReplay = { replay() })
            }
            stats.firstShare?.let {
                Text(stringResource(R.string.duo_first, Day.format(Instant.ofEpochMilli(it).atZone(zone))), color = Color(0xCCFFFFFF),
                    style = MoriTypography.secondary)
            }
        }
    }
}

/** Two lights fly in on arcs from either side, trailing sparks, and meet in a ring of light; their initials ride in them. */
@Composable
private fun Meeting(me: String, them: String, p: Float, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.height * 0.27f
        val travel = (p / 0.7f).coerceIn(0f, 1f)
        val e = 1 - (1 - travel) * (1 - travel) * (1 - travel)
        val rest = r * 0.62f
        fun at(side: Float, t: Float): Offset {
            val startX = c.x + side * (size.width / 2 + r)
            val endX = c.x + side * rest
            val x = startX + (endX - startX) * t
            val y = c.y - sin(t * PI.toFloat()) * size.height * 0.28f * side
            return Offset(x, y)
        }
        // Trails of sparks behind each light.
        for ((side, colour) in listOf(-1f to Warm, 1f to Cool)) {
            for (k in 1..10) {
                val t = (e - k * 0.035f).coerceAtLeast(0f)
                if (t <= 0f || p > 0.95f) continue
                drawCircle(colour.copy(alpha = (0.5f - k * 0.045f).coerceAtLeast(0f)), (5f - k * 0.35f).dp.toPx(), at(side, t))
            }
        }
        // The burst where they meet.
        val meet = ((p - 0.68f) / 0.32f).coerceIn(0f, 1f)
        if (meet > 0f) {
            drawCircle(Color.White.copy(alpha = 0.6f * (1 - meet)), r * (1 + 2.2f * meet), c, style = Stroke((3f * (1 - meet) + 0.5f).dp.toPx()))
            drawCircle(Brush.radialGradient(listOf(Bloom.copy(alpha = 0.55f * (1 - meet * 0.6f)), Color.Transparent), c, r * 2.2f), r * 2.2f, c)
            for (i in 0 until 10) {
                val a = i / 10f * 2 * PI.toFloat()
                val d = r * (0.8f + 1.6f * meet)
                drawCircle(Color.White.copy(alpha = 0.8f * (1 - meet)), 2.dp.toPx(), c + Offset(cos(a) * d, sin(a) * d))
            }
        }
        for ((side, colour, name) in listOf(Triple(-1f, Warm, me), Triple(1f, Cool, them))) {
            val o = at(side, e)
            drawCircle(Brush.radialGradient(listOf(colour.copy(alpha = 0.5f), Color.Transparent), o, r * 1.8f), r * 1.8f, o)
            drawCircle(Brush.linearGradient(listOf(colour, colour.copy(alpha = 0.75f)), o - Offset(r, r), o + Offset(r, r)), r, o)
            drawCircle(Color.White.copy(alpha = 0.55f), r, o, style = Stroke(1.5.dp.toPx()))
            val letter = name.trim().firstOrNull()?.uppercase() ?: "?"
            val text = measurer.measure(letter, TextStyle(color = Color(0xFF1B1430), fontSize = 26.sp, fontWeight = FontWeight.Black))
            drawText(text, topLeft = o - Offset(text.size.width / 2f, text.size.height / 2f))
        }
    }
}

@Composable
private fun Stat(value: Int, label: String, p: Float, delay: Float, modifier: Modifier) {
    val k = ((p - delay) / (1 - delay)).coerceIn(0f, 1f)
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(Color(0x1AFFFFFF))
        .border(1.dp, Brush.linearGradient(listOf(Warm.copy(alpha = 0.5f), Cool.copy(alpha = 0.5f))), RoundedCornerShape(20.dp))
        .padding(vertical = 14.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text((value * k).toInt().toString(), style = TextStyle(brush = Brush.linearGradient(listOf(Warm, Cool)), fontSize = 30.sp,
            fontWeight = FontWeight.Black), modifier = Modifier.graphicsLayer { val s = 0.8f + 0.2f * k; scaleX = s; scaleY = s })
        Text(label, color = Color(0xB3FFFFFF), style = MoriTypography.caption, textAlign = TextAlign.Center)
    }
}

/** The map card: the night map of their places, both trails up to [p] of the timeline, the blooms, a legend. */
@Composable
private fun DuoMapCard(journey: DuoJourney, me: String, them: String, p: Float) {
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(0.82f).clip(RoundedCornerShape(28.dp))
        .border(1.5.dp, Brush.linearGradient(listOf(Warm.copy(alpha = 0.7f), Cool.copy(alpha = 0.7f))), RoundedCornerShape(28.dp))
        .background(Brush.verticalGradient(listOf(Color(0xFF0E1A30), Color(0xFF070D1A))))) {
        val wDp = maxWidth.value
        val hDp = maxHeight.value
        val frame = remember(journey, wDp, hDp) {
            duoFrame((journey.mine + journey.theirs).map { it.latitude to it.longitude }, wDp / hDp)
        }
        val picture = rememberNightMap(frame, wDp.toInt(), hDp.toInt())
        val shown = remember { Animatable(0f) }
        LaunchedEffect(picture) { if (picture != null) shown.animateTo(1f, tween(700)) }
        // Before the picture comes (or without the network): a faint grid, so the trails still read as a map.
        Canvas(Modifier.fillMaxSize()) {
            val step = size.width / 8
            var x = 0f
            while (x < size.width) { drawLine(Color(0x14FFFFFF), Offset(x, 0f), Offset(x, size.height), 1f); x += step }
            var y = 0f
            while (y < size.height) { drawLine(Color(0x14FFFFFF), Offset(0f, y), Offset(size.width, y), 1f); y += step }
        }
        picture?.let {
            Image(it.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }, contentScale = ContentScale.FillBounds)
        }
        // A deep blue wash over the tiles so the lights glow.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x660B1430), Color(0x22000000), Color(0x880B1430)))))
        if (frame != null) Canvas(Modifier.fillMaxSize()) { drawJourney(journey, frame, p) }
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Legend(me, Warm)
            Legend(them, Cool)
        }
        Text("© Vietmap", Modifier.align(Alignment.BottomEnd).padding(8.dp), color = Color(0x88FFFFFF), fontSize = 9.sp)
    }
}

@Composable
private fun Legend(name: String, colour: Color) {
    Row(Modifier.clip(CircleShape).background(Color(0x66000000)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(colour))
        Text(name, color = Color.White, style = MoriTypography.caption, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Both trails up to [p], a light at each tip, and the blooms both have reached. */
private fun DrawScope.drawJourney(journey: DuoJourney, frame: DuoFrame, p: Float) {
    val now = journey.timeAt(p)
    fun point(s: DuoStop) = Offset(frame.x(s.longitude, size.width), frame.y(s.latitude, size.height))
    for ((stops, colour) in listOf(journey.mine to Warm, journey.theirs to Cool)) {
        val reached = stops.indexOfLast { it.at <= now }
        if (reached < 0) continue
        val path = Path()
        val first = point(stops[0])
        path.moveTo(first.x, first.y)
        var tip = first
        for (i in 1..reached) {
            val a = point(stops[i - 1])
            val b = point(stops[i])
            val mid = Offset((a.x + b.x) / 2, (a.y + b.y) / 2) + Offset(-(b.y - a.y), b.x - a.x) * 0.12f
            path.quadraticTo(mid.x, mid.y, b.x, b.y)
            tip = b
        }
        // The way to the next place, part of it, by time.
        if (reached + 1 < stops.size) {
            val a = stops[reached]
            val b = stops[reached + 1]
            val k = if (b.at > a.at) ((now - a.at).toFloat() / (b.at - a.at)).coerceIn(0f, 1f) else 0f
            val pa = point(a)
            val pb = point(b)
            tip = Offset(pa.x + (pb.x - pa.x) * k, pa.y + (pb.y - pa.y) * k)
            path.lineTo(tip.x, tip.y)
        }
        drawPath(path, colour.copy(alpha = 0.16f), style = Stroke(12.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, colour.copy(alpha = 0.38f), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, colour, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (i in 0..reached) drawCircle(Color.White.copy(alpha = 0.85f), 2.2.dp.toPx(), point(stops[i]))
        if (p < 1f) {
            drawCircle(Brush.radialGradient(listOf(Color.White, colour.copy(alpha = 0.5f), Color.Transparent), tip, 16.dp.toPx()), 16.dp.toPx(), tip)
        } else {
            drawCircle(colour, 4.dp.toPx(), tip)
            drawCircle(Color.White, 4.dp.toPx(), tip, style = Stroke(1.5.dp.toPx()))
        }
    }
    // A flower where both have stood, opening when the second one gets there.
    for (b in journey.blooms) {
        if (b.at > now) continue
        val age = ((p - journey.fraction(b.at)) / 0.06f).coerceIn(0f, 1f)
        val at = Offset(frame.x(b.longitude, size.width), frame.y(b.latitude, size.height))
        val s = 1 + 2.70158f * (age - 1) * (age - 1) * (age - 1) + 1.70158f * (age - 1) * (age - 1)
        val r = 9.dp.toPx() * s
        if (age < 1f) drawCircle(Bloom.copy(alpha = 0.7f * (1 - age)), r * (1.5f + 3f * age), at, style = Stroke(2.dp.toPx()))
        drawCircle(Brush.radialGradient(listOf(Bloom.copy(alpha = 0.5f), Color.Transparent), at, r * 2.6f), r * 2.6f, at)
        for (i in 0 until 6) {
            rotate(i * 60f + 15f * age, at) {
                drawOval(Petal.copy(alpha = 0.9f), Offset(at.x - r * 0.32f, at.y - r * 1.1f), Size(r * 0.64f, r * 0.95f))
            }
        }
        drawCircle(Bloom, r * 0.36f, at)
        drawCircle(Color.White, r * 0.16f, at)
    }
}

/** The shared timeline: both people's places as ticks (warm above, cool below), the blooms as gold diamonds, a thumb to drag. */
@Composable
private fun Timeline(journey: DuoJourney, p: Float, onSeek: (Float) -> Unit, onReplay: () -> Unit) {
    val measurer = rememberTextMeasurer()
    val zone = remember { ZoneId.systemDefault() }
    val name = stringResource(R.string.duo_timeline)
    val nowLabel = Month.format(Instant.ofEpochMilli(journey.timeAt(p)).atZone(zone))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(70.dp)
            .semantics {
                contentDescription = name
                stateDescription = nowLabel
                progressBarRangeInfo = ProgressBarRangeInfo(p, 0f..1f)
                setProgress { onSeek(it.coerceIn(0f, 1f)); true }
            }
            .pointerInput(journey) {
                val pad = 16.dp.toPx()
                fun at(x: Float) = ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f)
                detectTapGestures { onSeek(at(it.x)) }
            }
            .pointerInput(journey) {
                val pad = 16.dp.toPx()
                fun at(x: Float) = ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f)
                detectHorizontalDragGestures(onDragStart = { onSeek(at(it.x)) }) { change, _ -> change.consume(); onSeek(at(change.position.x)) }
            }) {
            val pad = 16.dp.toPx()
            val y = size.height * 0.62f
            val left = pad
            val right = size.width - pad
            fun x(f: Float) = left + (right - left) * f
            drawLine(Brush.horizontalGradient(listOf(Warm.copy(alpha = 0.35f), Cool.copy(alpha = 0.35f)), left, right), Offset(left, y), Offset(right, y),
                4.dp.toPx(), StrokeCap.Round)
            drawLine(Brush.horizontalGradient(listOf(Warm, Cool), left, right), Offset(left, y), Offset(x(p), y), 4.dp.toPx(), StrokeCap.Round)
            for (s in journey.mine) {
                val f = journey.fraction(s.at)
                drawLine(Warm.copy(alpha = if (f <= p) 0.9f else 0.3f), Offset(x(f), y - 6.dp.toPx()), Offset(x(f), y - 13.dp.toPx()), 1.5.dp.toPx())
            }
            for (s in journey.theirs) {
                val f = journey.fraction(s.at)
                drawLine(Cool.copy(alpha = if (f <= p) 0.9f else 0.3f), Offset(x(f), y + 6.dp.toPx()), Offset(x(f), y + 13.dp.toPx()), 1.5.dp.toPx())
            }
            for (b in journey.blooms) {
                val c = Offset(x(journey.fraction(b.at)), y)
                rotate(45f, c) { drawRect(Bloom, c - Offset(4.dp.toPx(), 4.dp.toPx()), Size(8.dp.toPx(), 8.dp.toPx())) }
            }
            val thumb = Offset(x(p), y)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.5f), Color.Transparent), thumb, 18.dp.toPx()), 18.dp.toPx(), thumb)
            drawCircle(Color.White, 8.dp.toPx(), thumb)
            drawCircle(Brush.linearGradient(listOf(Warm, Cool), thumb - Offset(6.dp.toPx(), 0f), thumb + Offset(6.dp.toPx(), 0f)), 5.5.dp.toPx(), thumb)
            val text = measurer.measure(nowLabel, TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold))
            val bx = (thumb.x - text.size.width / 2f - 8.dp.toPx()).coerceIn(0f, size.width - text.size.width - 16.dp.toPx())
            drawRoundRect(Color(0x55000000), Offset(bx, 0f), Size(text.size.width + 16.dp.toPx(), text.size.height + 4.dp.toPx()),
                androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()))
            drawText(text, topLeft = Offset(bx + 8.dp.toPx(), 2.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Day.format(Instant.ofEpochMilli(journey.start).atZone(zone)), color = Color(0x99FFFFFF), style = MoriTypography.caption)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.duo_replay), Modifier.clip(CircleShape).background(Color(0x22FFFFFF))
                    .clickable(role = Role.Button, onClick = onReplay).padding(horizontal = 14.dp, vertical = 6.dp),
                    color = Color.White, style = MoriTypography.caption, fontWeight = FontWeight.SemiBold)
            }
            Text(Day.format(Instant.ofEpochMilli(journey.end).atZone(zone)), color = Color(0x99FFFFFF), style = MoriTypography.caption)
        }
    }
}

/**
 * A night picture of [frame] from the same Vietmap tiles as the main map (dark, calm), made once by MapLibre's
 * snapshotter (no live map, no new service or key). Null until ready, or without a key or network.
 */
@Composable
private fun rememberNightMap(frame: DuoFrame?, widthDp: Int, heightDp: Int): Bitmap? {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    var picture by remember(frame) { mutableStateOf<Bitmap?>(null) }
    DisposableEffect(frame, widthDp, heightDp) {
        val key = BuildConfig.VIETMAP_TILEMAP_KEY
        if (frame == null || key.isBlank() || widthDp <= 0 || heightDp <= 0) return@DisposableEffect onDispose { }
        val snapshotter = runCatching {
            org.maplibre.android.MapLibre.getInstance(context.applicationContext)
            val options = org.maplibre.android.snapshotter.MapSnapshotter.Options(widthDp, heightDp)
                .withPixelRatio(density)
                .withRegion(org.maplibre.android.geometry.LatLngBounds.from(frame.north, frame.east, frame.south, frame.west))
                .withStyleBuilder(org.maplibre.android.maps.Style.Builder().fromJson(nightStyle(key)))
                .withLogo(false)
                .withAttribution(false)
            org.maplibre.android.snapshotter.MapSnapshotter(context, options).also { s ->
                s.start({ snapshot -> picture = snapshot.bitmap }, { _ -> })
            }
        }.getOrNull()
        onDispose { runCatching { snapshotter?.cancel() } }
    }
    return picture
}

/** The main map's raster style, made night: inverted light, hue turned back, colour calmed (same tiles and key). */
internal fun nightStyle(key: String): String = vietmapRasterStyle(key)
    .replace("\"background-color\":\"$MAP_BACKGROUND_COLOR\"", "\"background-color\":\"#0B1424\"")
    .replace("\"source\":\"raster_vm\"}", "\"source\":\"raster_vm\",\"paint\":{\"raster-brightness-min\":0.88," +
        "\"raster-brightness-max\":0.06,\"raster-hue-rotate\":180,\"raster-saturation\":-0.55,\"raster-contrast\":0.12}}")
