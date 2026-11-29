package com.mori.memorymap.feature.plus

import com.mori.memorymap.designsystem.SheetGlyph
import com.mori.memorymap.designsystem.MoriSheetButton
import com.mori.memorymap.designsystem.MoriBottomSheet
import com.mori.memorymap.designsystem.MoriColorPrimitives
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.capture.rememberThumbnail
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * "Chòm sao ký ức" (Mori+): each year a constellation in a night sky with nebulae. The lines draw themselves in the order
 * the memories were made, then the sky rests; dragging turns it (with a fling), a tap on a star shows its memory. The
 * user names each year's constellation. The sky and its stars are recorded once per year; turning moves one layer.
 */
@Composable
internal fun ConstellationScreen(repository: MemoryRepository, onOpen: (Memory) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    val all by repository.memories.collectAsState()
    val years = remember(all) { constellationYears(all.orEmpty(), zone) }
    var year by remember(years) { mutableStateOf(years.firstOrNull()) }
    val stars = remember(all, year) { year?.let { constellationStars(all.orEmpty(), it, zone) }.orEmpty() }
    val names = remember(context) { ConstellationNames.of(context) }
    var renamed by remember { mutableIntStateOf(0) }
    var renaming by remember { mutableStateOf(false) }
    var selected by remember(year) { mutableStateOf<StarPoint?>(null) }
    val moving = animatorScale() != 0f
    val draw = remember { Animatable(1f) }
    val turn = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    LaunchedEffect(year) {
        if (moving) { draw.snapTo(0f); draw.animateTo(1f, tween(1800, easing = FastOutSlowInEasing)) }
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B1030), Color(0xFF070818), Color(0xFF020208))))) {
        Nebula()
        val density = LocalDensity.current
        val hit = with(density) { 30.dp.toPx() }
        Canvas(Modifier.fillMaxSize()
            .pointerInput(stars) {
                detectDragGestures(onDragEnd = {
                    scope.launch { turn.animateDecay(0f, exponentialDecay()) }
                }) { change, drag ->
                    val c = Offset(size.width / 2f, size.height * 0.45f)
                    val before = change.position - drag - c
                    val after = change.position - c
                    val delta = Math.toDegrees((atan2(after.y, after.x) - atan2(before.y, before.x)).toDouble()).toFloat()
                    scope.launch { turn.snapTo(turn.value + delta) }
                }
            }
            .pointerInput(stars) {
                detectTapGestures { tap ->
                    val sky = skyRect(Size(size.width.toFloat(), size.height.toFloat()))
                    val c = Offset(size.width / 2f, size.height * 0.45f)
                    val a = Math.toRadians(-turn.value.toDouble())
                    val p = tap - c
                    val local = Offset((p.x * cos(a) - p.y * sin(a)).toFloat(), (p.x * sin(a) + p.y * cos(a)).toFloat()) + c
                    val found = stars.minByOrNull { hypot(sky.first.x + it.x * sky.second - local.x, sky.first.y + it.y * sky.second - local.y) }
                        ?.takeIf { hypot(sky.first.x + it.x * sky.second - local.x, sky.first.y + it.y * sky.second - local.y) < hit }
                    if (found != null) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    selected = found
                }
            }) {
            val (origin, side) = skyRect(size)
            val centre = Offset(size.width / 2, size.height * 0.45f)
            rotate(turn.value, centre) {
                val points = stars.map { Offset(origin.x + it.x * side, origin.y + it.y * side) }
                // The lines, drawn in the order the memories were made, up to [draw].
                val segments = (points.size - 1).coerceAtLeast(0)
                val reach = draw.value * segments
                for (i in 0 until segments) {
                    val k = (reach - i).coerceIn(0f, 1f)
                    if (k <= 0f) break
                    val end = points[i] + (points[i + 1] - points[i]) * k
                    drawLine(Color(0x66B8C6FF), points[i], end, 5.dp.toPx())
                    drawLine(Color(0xCCFFFFFF), points[i], end, 1.2.dp.toPx())
                }
                stars.forEachIndexed { i, star ->
                    val shown = (draw.value * stars.size - i).coerceIn(0f, 1f)
                    if (shown <= 0f) return@forEachIndexed
                    val tint = Color.hsv(star.hue, 0.35f, 1f)
                    val r = (3.5f + 5f * star.magnitude).dp.toPx() * shown
                    drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.7f), Color.Transparent), points[i], r * 4), r * 4, points[i])
                    drawCircle(Color.White, r * 0.55f, points[i])
                    if (star == selected) drawCircle(Color(0xFFFFD27A), r * 2.2f, points[i], style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                }
            }
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val back = stringResource(R.string.detail_back)
                Box(Modifier.size(44.dp).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = back },
                    contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.detail_icon_back), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(Color.White))
                }
                Text(stringResource(R.string.plus_constellation), Modifier.weight(1f).semantics { heading() }, color = Color.White,
                    style = MoriTypography.title)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                years.forEach { y ->
                    Text(y.toString(), Modifier.clip(CircleShape).background(if (y == year) Color(0xFFFFD27A) else Color(0x22FFFFFF))
                        .clickable(role = Role.Tab) { year = y }.padding(horizontal = 14.dp, vertical = 6.dp),
                        color = if (y == year) Color(0xFF3A2400) else Color.White, style = MoriTypography.caption)
                }
            }
            year?.let { y ->
                renamed
                val name = names.name(y) ?: stringResource(R.string.constellation_default, y)
                Text(name, Modifier.fillMaxWidth().padding(top = 18.dp).clickable(role = Role.Button) { renaming = true },
                    color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(pluralStringResource(R.plurals.constellation_stars, stars.size, stars.size) + " · " +
                    stringResource(R.string.constellation_rename), Modifier.fillMaxWidth(), color = Color(0x99FFFFFF),
                    style = MoriTypography.caption, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            } ?: Text(stringResource(R.string.constellation_empty), Modifier.padding(24.dp), color = Color(0xCCFFFFFF),
                style = MoriTypography.secondary)
            Box(Modifier.weight(1f))
            selected?.let { star -> all.orEmpty().firstOrNull { it.id == star.memoryId } }?.let { memory ->
                StarCard(memory, repository, onOpen)
            }
        }
    }
    if (renaming) year?.let { y ->
        var text by remember { mutableStateOf(names.name(y) ?: "") }
        MoriBottomSheet(onDismissRequest = { renaming = false }) {
            Column(Modifier.fillMaxWidth().padding(start = 17.dp, end = 17.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.constellation_rename), color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                val inputShape = RoundedCornerShape(16.dp)
                androidx.compose.foundation.text.BasicTextField(text, { text = it.take(40) },
                    modifier = Modifier.fillMaxWidth().clip(inputShape).background(MoriColorPrimitives.surface)
                        .padding(14.dp), singleLine = true, textStyle = MoriTypography.body.copy(color = MoriColorPrimitives.globalText),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(MoriColorPrimitives.deepWarm))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoriSheetButton(stringResource(R.string.capsule_keep), { renaming = false }, Modifier.weight(1f))
                    MoriSheetButton(stringResource(R.string.capsule_pick_ok), { names.rename(y, text); renamed++; renaming = false },
                        Modifier.weight(1f), prominent = true, glyph = SheetGlyph.Check)
                }
            }
        }
    }
}

/** The square the stars live in: centred a little above the middle, as wide as the screen allows. */
private fun skyRect(size: Size): Pair<Offset, Float> {
    val side = min(size.width, size.height * 0.62f) * 0.92f
    return Offset(size.width / 2 - side / 2, size.height * 0.45f - side / 2) to side
}

/** Nebulae, a milky way and far stars, from fixed seeds, recorded once. */
@Composable
private fun Nebula() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        for ((x, y, c) in listOf(Triple(0.2f, 0.3f, Color(0x553A2C8F)), Triple(0.85f, 0.55f, Color(0x40227A8F)), Triple(0.5f, 0.8f, Color(0x35802A6E)))) {
            drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), Offset(w * x, h * y), w * 0.6f), w * 0.6f, Offset(w * x, h * y))
        }
        rotate(-28f, Offset(w / 2, h / 2)) {
            drawOval(Brush.verticalGradient(listOf(Color.Transparent, Color(0x22E8E4FF), Color.Transparent), h * 0.38f, h * 0.62f),
                Offset(-w * 0.4f, h * 0.38f), Size(w * 1.8f, h * 0.24f))
        }
        val r = Random(42)
        repeat(220) {
            drawCircle(Color.White.copy(alpha = 0.08f + r.nextFloat() * 0.45f), 0.6f + r.nextFloat() * 1.6f,
                Offset(r.nextFloat() * w, r.nextFloat() * h))
        }
    }
}

@Composable
private fun StarCard(memory: Memory, repository: MemoryRepository, onOpen: (Memory) -> Unit) {
    val rise = remember(memory.id) { Animatable(0f) }
    LaunchedEffect(memory.id) { rise.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 420f)) }
    val px = with(LocalDensity.current) { 64.dp.roundToPx() }
    val thumb = rememberThumbnail(repository.photo(memory), px)
    Row(Modifier.padding(16.dp).graphicsLayer { translationY = (1f - rise.value) * 80.dp.toPx(); alpha = rise.value }
        .fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0x33FFFFFF)).clickable(role = Role.Button) { onOpen(memory) }
        .padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x33FFFFFF))) {
            thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Column(Modifier.weight(1f)) {
            Text(memory.title ?: stringResource(R.string.timeline_untitled), color = Color.White, style = MoriTypography.body,
                fontWeight = FontWeight.SemiBold, maxLines = 1)
            val day = DateTimeFormatter.ofPattern("dd/MM/yyyy").format(Instant.ofEpochMilli(memory.createdAtMillis).atZone(ZoneId.systemDefault()))
            Text(listOfNotNull(day, memory.placeName).joinToString(" · "), color = Color(0xB3FFFFFF), style = MoriTypography.caption, maxLines = 1)
        }
        Text(stringResource(R.string.constellation_open), Modifier.clip(CircleShape).background(Color(0xFFFFD27A))
            .padding(horizontal = 12.dp, vertical = 6.dp), color = Color(0xFF3A2400), style = MoriTypography.caption, fontWeight = FontWeight.Bold)
    }
}
