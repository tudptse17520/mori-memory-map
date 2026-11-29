package com.mori.memorymap.feature.plus.trips

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.moriEntrance
import com.mori.memorymap.feature.capture.rememberThumbnail
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.formatTimelineDay
import com.mori.memorymap.feature.passport.ABROAD
import java.time.Instant
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * "Chuyến đi tự động" (Mori+, owner request 2026-11-13): the trips Mori found in one's memories, each as a cover card;
 * open one and its route draws itself across, the stops light up in turn, then the days with their photos.
 */
@Composable
fun TripsScreen(repository: MemoryRepository, onOpen: (Memory) -> Unit, onBack: () -> Unit) {
    val all by repository.memories.collectAsState()
    val zone = remember { ZoneId.systemDefault() }
    val found = remember(all) { trips(all.orEmpty(), zone) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val open = found.firstOrNull { it.id == openId }
    BackHandler(open != null) { openId = null }
    AnimatedContent(open, transitionSpec = { (fadeIn(tween(260)) + scaleIn(tween(320), 0.96f)) togetherWith fadeOut(tween(160)) },
        label = "trip") { trip ->
        if (trip == null) TripList(found, repository, onBack) { openId = it.id }
        else TripDetail(trip, repository, zone, onOpen) { openId = null }
    }
}

@Composable
private fun Top(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val back = stringResource(R.string.detail_back)
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = back },
            contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.detail_icon_back), null, Modifier.size(24.dp),
                colorFilter = ColorFilter.tint(MoriColorPrimitives.globalText))
        }
        Text(title, Modifier.weight(1f).semantics { heading() }, color = MoriColorPrimitives.globalText, style = MoriTypography.title,
            fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TripList(found: List<Trip>, repository: MemoryRepository, onBack: () -> Unit, onPick: (Trip) -> Unit) {
    MoriEntranceHost {
        Column(Modifier.fillMaxSize().background(MoriColorPrimitives.background).statusBarsPadding().navigationBarsPadding()) {
            Top(stringResource(R.string.trips_title), onBack)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (found.isEmpty()) {
                    Text(stringResource(R.string.trips_empty), Modifier.padding(8.dp), color = MoriColorPrimitives.globalSecondaryText,
                        style = MoriTypography.body)
                }
                found.forEach { trip -> TripCard(trip, repository, Modifier.moriEntrance(EntranceStyle.Rise)) { onPick(trip) } }
            }
        }
    }
}

@Composable
private fun TripCard(trip: Trip, repository: MemoryRepository, modifier: Modifier, onClick: () -> Unit) {
    val px = with(LocalDensity.current) { 420.dp.roundToPx() }
    val photo = rememberThumbnail(repository.photo(trip.cover), px)
    Box(modifier.fillMaxWidth().aspectRatio(1.45f).clip(RoundedCornerShape(26.dp)).background(MoriColorPrimitives.softWarm)
        .clickable(role = Role.Button, onClick = onClick)) {
        photo?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xCC000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tripName(trip), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black, maxLines = 2)
            Text(tripDates(trip), color = Color(0xE6FFFFFF), style = MoriTypography.body)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(stringResource(R.string.trips_days, trip.days))
                Pill(stringResource(R.string.trips_memories, trip.memories.size))
                Pill(stringResource(R.string.trips_km, trip.km.roundToInt()))
            }
        }
    }
}

@Composable
private fun Pill(text: String) {
    Text(text, Modifier.clip(CircleShape).background(Color(0x40FFFFFF)).padding(horizontal = 10.dp, vertical = 4.dp),
        color = Color.White, style = MoriTypography.caption, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun tripName(trip: Trip): String {
    val abroad = stringResource(R.string.trips_abroad)
    return trip.places.map { if (it == ABROAD) abroad else it }.ifEmpty { listOf(stringResource(R.string.trips_unnamed)) }.joinToString(" · ")
}

private fun tripDates(trip: Trip): String {
    val year = Instant.ofEpochMilli(trip.endMillis).atZone(ZoneId.systemDefault()).year
    val a = formatTimelineDay(trip.startMillis)
    val b = formatTimelineDay(trip.endMillis)
    return if (a == b) "$a, $year" else "$a – $b, $year"
}

@Composable
private fun TripDetail(trip: Trip, repository: MemoryRepository, zone: ZoneId, onOpen: (Memory) -> Unit, onBack: () -> Unit) {
    val moving = animatorScale() != 0f
    val draw = remember(trip.id) { Animatable(if (moving) 0f else 1f) }
    LaunchedEffect(trip.id) { draw.animateTo(1f, tween(1_800, easing = FastOutSlowInEasing)) }
    Column(Modifier.fillMaxSize().background(MoriColorPrimitives.background).statusBarsPadding().navigationBarsPadding()
        .verticalScroll(rememberScrollState())) {
        Top(tripName(trip), onBack)
        Text(tripDates(trip) + " · " + stringResource(R.string.trips_days, trip.days) + " · " +
            stringResource(R.string.trips_km, trip.km.roundToInt()), Modifier.padding(horizontal = 20.dp),
            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        // The route: the stops placed by their coordinates, the line drawing itself, each stop lighting up as it is reached.
        val measurer = rememberTextMeasurer()
        val routeLabel = stringResource(R.string.trips_route)
        Box(Modifier.padding(16.dp).fillMaxWidth().aspectRatio(1.3f).clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFE8F1F8), Color(0xFFF7EEDD))))
            .semantics { contentDescription = routeLabel }) {
            Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
                val pts = trip.memories.map { it.location!! }
                val minLat = pts.minOf { it.latitude }; val maxLat = pts.maxOf { it.latitude }
                val minLon = pts.minOf { it.longitude }; val maxLon = pts.maxOf { it.longitude }
                val spanLat = max(0.01, maxLat - minLat); val spanLon = max(0.01, maxLon - minLon)
                val pad = 36.dp.toPx()
                val scale = minOf((size.width - pad * 2) / spanLon, (size.height - pad * 2) / spanLat).toFloat()
                val cx = size.width / 2f; val cy = size.height / 2f
                val midLat = (minLat + maxLat) / 2; val midLon = (minLon + maxLon) / 2
                val xy = pts.map { Offset(cx + ((it.longitude - midLon) * scale).toFloat(), cy - ((it.latitude - midLat) * scale).toFloat()) }
                // A faint grid like a chart.
                for (k in 1 until 6) {
                    drawLine(Color(0x14000000), Offset(size.width * k / 6f, 0f), Offset(size.width * k / 6f, size.height), 1f)
                    drawLine(Color(0x14000000), Offset(0f, size.height * k / 6f), Offset(size.width, size.height * k / 6f), 1f)
                }
                val path = Path().apply {
                    moveTo(xy.first().x, xy.first().y)
                    for (i in 1 until xy.size) {
                        val a = xy[i - 1]; val b = xy[i]
                        val mid = (a + b) / 2f
                        val bend = Offset(-(b.y - a.y), b.x - a.x) * 0.18f
                        quadraticTo(mid.x + bend.x, mid.y + bend.y, b.x, b.y)
                    }
                }
                val measure = PathMeasure().apply { setPath(path, false) }
                val drawn = Path()
                measure.getSegment(0f, measure.length * draw.value, drawn, true)
                drawPath(path, Color(0x22000000), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f))))
                drawPath(drawn, MoriColorPrimitives.warm, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                // Stops: numbered, lit once the line has passed them.
                var along = 0f
                xy.forEachIndexed { i, p ->
                    if (i > 0) along += (p - xy[i - 1]).getDistance()
                    val total = xy.zipWithNext { a, b -> (b - a).getDistance() }.sum().coerceAtLeast(1f)
                    val lit = draw.value >= (along / total) - 0.001f
                    drawCircle(Color.White, 13.dp.toPx(), p)
                    drawCircle(if (lit) MoriColorPrimitives.warm else Color(0x33000000), 10.dp.toPx(), p)
                    val n = measurer.measure("${i + 1}", TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold))
                    drawText(n, topLeft = p - Offset(n.size.width / 2f, n.size.height / 2f))
                }
            }
        }
        tripDays(trip, zone).forEachIndexed { i, (day, list) ->
            Text(stringResource(R.string.trips_day, i + 1, formatTimelineDay(list.first().createdAtMillis)),
                Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp).semantics { heading() }, color = MoriColorPrimitives.globalText,
                style = MoriTypography.title)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                list.forEach { m ->
                    val thumb = rememberThumbnail(repository.photo(m), with(LocalDensity.current) { 160.dp.roundToPx() })
                    Column(Modifier.clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { onOpen(m) }) {
                        Box(Modifier.size(150.dp, 190.dp).clip(RoundedCornerShape(18.dp)).background(MoriColorPrimitives.softWarm)) {
                            thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                        }
                        Text(m.placeName?.split(',')?.firstOrNull() ?: m.title ?: "", Modifier.padding(top = 6.dp).size(150.dp, 20.dp),
                            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption, maxLines = 1)
                    }
                }
            }
        }
        Box(Modifier.height(24.dp))
    }
}
