package com.mori.memorymap.feature.passport

import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.feature.onboarding.GuideKind
import android.os.SystemClock
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import com.mori.memorymap.feature.memory.awake
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.formatTimelineDay
import com.mori.memorymap.feature.settings.SettingsTopNavigation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@Immutable
internal data class PassportState(
    val stamps: List<Stamp> = emptyList(),
    val abroad: Int = 0,
    /** The world's page (owner 2026-11-17): a stamp per country. */
    val countries: List<CountryStamp> = emptyList(),
    /** Countries abroad can be named (the user allowed place names). */
    val worldAllowed: Boolean = true,
) {
    val provinces: List<Stamp> get() = stamps.filter { it.province != ABROAD }
}

internal class PassportViewModel(repository: MemoryRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), private val world: WorldPlaces? = null) : ViewModel(scope) {
    private val places = kotlinx.coroutines.flow.MutableStateFlow(world?.known().orEmpty())
    val state: StateFlow<PassportState> = kotlinx.coroutines.flow.combine(repository.memories, places) { list, known ->
        val awake = list.orEmpty().awake()
        val stamps = passportStamps(awake)
        PassportState(stamps, stamps.firstOrNull { it.province == ABROAD }?.count ?: 0, worldStamps(awake, known), world?.allowed() != false)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, PassportState())

    init {
        // Countries not known yet are looked up once (and kept), a few at a time, off the main thread.
        if (world != null) viewModelScope.launch {
            repository.memories.collect { list ->
                val todo = cellsToLookUp(list.orEmpty().awake(), places.value)
                if (todo.isNotEmpty() && world.allowed()) {
                    kotlinx.coroutines.withContext(Dispatchers.IO) { world.lookUp(todo) }
                    places.value = world.known()
                }
            }
        }
    }
}

private val Leather = Brush.linearGradient(listOf(Color(0xFF6E1A2A), Color(0xFF4A0F1C)))
private val Paper = Color(0xFFFBF4E6)
private val InkColours = listOf(Color(0xFFB83F2E), Color(0xFF2F6CC4), Color(0xFF1F8158), Color(0xFF6A4BD2), Color(0xFFAF6F12))

/**
 * "Hộ chiếu Mori" (Mori+, owner request 2026-11-12): every province one has saved a memory in becomes a stamp in a
 * passport. The cover swings open in 3D, the progress ring counts to "N/34", then each stamp thumps down in turn (it
 * lands large and settles with an ink ring and a tick under the hand); provinces not yet reached wait as dashed
 * outlines. Provinces come from the place name, else from the nearest former provincial centre (approximate near
 * borders).
 */
@Composable
internal fun PassportScreen(viewModel: PassportViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val moving = animatorScale() != 0f
    val cover = remember { Animatable(if (moving) 0f else 1f) }
    val count = remember { Animatable(if (moving) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (cover.value < 1f) cover.animateTo(1f, tween(900))
        if (count.value < 1f) count.animateTo(1f, tween(900))
    }
    // When the screen opened: a stamp lands at its planned moment from here, so scrolling it out and back in (the grid
    // composes it again) never thumps it a second time (owner 2026-11-13: "chưa mượt").
    val opened = remember { SystemClock.uptimeMillis() }
    val visited = state.provinces.size
    var page by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().background(MoriColorPrimitives.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            SettingsTopNavigation(stringResource(R.string.passport_title), onBack)
            // Viet Nam's provinces, or the world's countries (owner 2026-11-17: travel anywhere, a stamp everywhere).
            Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PageChip(stringResource(R.string.passport_tab_vn, visited, Provinces34.size), page == 0) { page = 0 }
                PageChip(stringResource(R.string.passport_tab_world, state.countries.size), page == 1) { page = 1 }
            }
            if (page == 1) {
                WorldPage(state, opened)
                return@Column
            }
            Box(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                // The page under the cover.
                // The page, bound in the passport's leather.
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize().background(Leather, RoundedCornerShape(22.dp)).padding(6.dp)
                    .background(Paper, RoundedCornerShape(18.dp)).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item(span = { GridItemSpan(3) }) { Progress(visited, state.abroad) { count.value } }
                    itemsIndexed(state.provinces, key = { _, s -> s.province }) { i, stamp ->
                        StampView(stamp, i, landAt = if (moving) opened + 1_700L + i.coerceAtMost(12) * 140L else 0L)
                    }
                    items(Provinces34.size - visited) { EmptyStamp() }
                }
                // The cover swings open like a book's, hinged on the left.
                if (cover.value < 1f) {
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                        cameraDistance = 18f * density
                        rotationY = -170f * cover.value
                        alpha = if (cover.value > 0.55f) 0f else 1f
                    }.background(Leather, RoundedCornerShape(18.dp)).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Canvas(Modifier.size(88.dp)) {
                                drawCircle(Color(0xFFE8C77A), size.minDimension / 2f, style = Stroke(3.dp.toPx()))
                                drawCircle(Color(0xFFE8C77A), size.minDimension / 3.2f, style = Stroke(1.5.dp.toPx()))
                                for (k in 0 until 5) {
                                    val a = Math.toRadians(-90.0 + k * 72.0)
                                    drawLine(Color(0xFFE8C77A), center, Offset(center.x + (kotlin.math.cos(a) * size.width / 3.4).toFloat(),
                                        center.y + (kotlin.math.sin(a) * size.width / 3.4).toFloat()), 2.dp.toPx(), StrokeCap.Round)
                                }
                            }
                            Text(stringResource(R.string.passport_cover), color = Color(0xFFE8C77A), fontSize = 22.sp,
                                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, letterSpacing = 3.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Progress(visited: Int, abroad: Int, reveal: () -> Float) {
    val label = stringResource(R.string.passport_progress, visited, Provinces34.size)
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).semantics(mergeDescendants = true) { contentDescription = label; heading() },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(72.dp)) {
                drawCircle(Color(0x22000000), size.minDimension / 2f - 4.dp.toPx(), style = Stroke(7.dp.toPx()))
                drawArc(Brush.sweepGradient(listOf(MoriColorPrimitives.gold, MoriColorPrimitives.orange, MoriColorPrimitives.pink)),
                    -90f, 360f * visited / Provinces34.size * reveal(), false, Offset(4.dp.toPx(), 4.dp.toPx()),
                    androidx.compose.ui.geometry.Size(size.width - 8.dp.toPx(), size.height - 8.dp.toPx()),
                    style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
            }
            Text("$visited", color = Color(0xFF2B2023), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Column {
            Text(label, color = Color(0xFF2B2023), style = MoriTypography.title)
            Text(if (abroad > 0) androidx.compose.ui.res.pluralStringResource(R.plurals.passport_abroad, abroad, abroad)
                else stringResource(R.string.passport_hint),
                color = Color(0xFF716B78), style = MoriTypography.caption)
        }
    }
}

/** A province's stamp: a round ink stamp, its name, the first day and the count; it thumps down in its turn. */
@Composable
private fun StampView(stamp: Stamp, index: Int, landAt: Long) {
    val view = LocalView.current
    // Past its moment (or no motion): already down, still. Otherwise it waits only what is left of its turn.
    val wait = remember { landAt - SystemClock.uptimeMillis() }
    val land = remember { Animatable(if (wait <= 0L) 1f else 0f) }
    val ring = remember { Animatable(if (wait <= 0L) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (land.value >= 1f) return@LaunchedEffect
        delay(wait)
        land.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 700f))
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        ring.animateTo(1f, tween(500))
    }
    val ink = InkColours[index % InkColours.size]
    val tilt = ((index * 37) % 21 - 10).toFloat()
    val label = stringResource(R.string.passport_stamp, stamp.province, formatTimelineDay(stamp.firstMillis), stamp.count)
    Box(Modifier.size(100.dp).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(100.dp).clearAndSetSemantics { }) {
            val r = ring.value
            if (r in 0.01f..0.99f) drawCircle(ink.copy(alpha = 0.25f * (1f - r)), size.minDimension / 2f * (0.7f + 0.4f * r),
                style = Stroke(4.dp.toPx()))
        }
        Column(Modifier.graphicsLayer {
            val l = land.value
            alpha = (l * 3f).coerceAtMost(1f)
            val s = 1.7f - 0.7f * l
            scaleX = s
            scaleY = s
            rotationZ = tilt
        }.size(92.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Canvas(Modifier.size(92.dp)) {
                drawCircle(ink.copy(alpha = 0.9f), size.minDimension / 2f - 2.dp.toPx(), style = Stroke(2.5.dp.toPx()))
                drawCircle(ink.copy(alpha = 0.6f), size.minDimension / 2f - 7.dp.toPx(), style = Stroke(1.dp.toPx()))
            }
        }
        Column(Modifier.graphicsLayer {
            val l = land.value
            alpha = (l * 3f).coerceAtMost(1f)
            val s = 1.7f - 0.7f * l
            scaleX = s
            scaleY = s
            rotationZ = tilt
        }.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stamp.province.removePrefix("TP. ").uppercase(), color = ink, fontSize = 9.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                maxLines = 2, lineHeight = 11.sp, modifier = Modifier.padding(horizontal = 14.dp))
            Text(formatTimelineDay(stamp.firstMillis), color = ink.copy(alpha = 0.8f), fontSize = 9.sp)
            Text("×${stamp.count}", color = ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun EmptyStamp() {
    Canvas(Modifier.size(100.dp).padding(6.dp).clearAndSetSemantics { }) {
        drawCircle(Color(0x33000000), size.minDimension / 2f - 2.dp.toPx(),
            style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
    }
}

@Composable
private fun PageChip(text: String, chosen: Boolean, onClick: () -> Unit) {
    Text(text, Modifier.clip(androidx.compose.foundation.shape.CircleShape)
        .background(if (chosen) Color(0xFF6E1A2A) else MoriColorPrimitives.surface)
        .guideAnchor(text, GuideKind.Choice).clickable(role = androidx.compose.ui.semantics.Role.Tab, onClick = onClick)
        .semantics { selected = chosen }.padding(horizontal = 16.dp, vertical = 9.dp),
        color = if (chosen) Color(0xFFE8C77A) else MoriColorPrimitives.globalText, style = MoriTypography.caption, fontWeight = FontWeight.SemiBold)
}

/**
 * The world's page: a stamp per country, the most visited first; each lands like a real stamp (large and tilted, then
 * down with a thump) the first time it shows on this opening.
 */
@Composable
private fun WorldPage(state: PassportState, opened: Long) {
    val moving = animatorScale() != 0f
    val cities = state.countries.sumOf { it.cities.size }
    LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp)
        .background(Leather, RoundedCornerShape(22.dp)).padding(6.dp).background(Paper, RoundedCornerShape(18.dp)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { GridItemSpan(2) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.passport_world_count, state.countries.size, cities), Modifier.semantics { heading() },
                    color = Color(0xFF2B2023), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(if (!state.worldAllowed) R.string.passport_world_need else R.string.passport_world_hint),
                    color = Color(0xFF6B5A4E), style = MoriTypography.caption)
            }
        }
        itemsIndexed(state.countries, key = { _, c -> c.code }) { i, c ->
            WorldStampView(c, landAt = if (moving) opened + 300L + i.coerceAtMost(10) * 160L else 0L)
        }
    }
}

@Composable
private fun WorldStampView(stamp: CountryStamp, landAt: Long) {
    val view = LocalView.current
    val land = remember(stamp.code) { Animatable(if (landAt == 0L || SystemClock.uptimeMillis() > landAt + 400) 1f else 0f) }
    LaunchedEffect(stamp.code) {
        if (land.value >= 1f) return@LaunchedEffect
        delay((landAt - SystemClock.uptimeMillis()).coerceAtLeast(0L))
        land.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 520f))
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
    val ink = InkColours[(stamp.code.hashCode() and 0x7fffffff) % InkColours.size]
    val tilt = ((stamp.code.hashCode() % 7) - 3).toFloat()
    val label = stringResource(R.string.passport_world_stamp, stamp.country, stamp.count)
    Column(Modifier.fillMaxWidth().graphicsLayer {
        val p = land.value
        scaleX = 1.7f - 0.7f * p; scaleY = scaleX; alpha = (p * 1.6f).coerceAtMost(1f); rotationZ = tilt + (1f - p) * 14f
    }.clearAndSetSemantics { contentDescription = label }
        .background(ink.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
        .drawBehind {
            drawRoundRect(ink, style = Stroke(2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()))
        }.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(flagOf(stamp.code), fontSize = 38.sp)
        Text(stamp.country.uppercase(), color = ink, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp,
            textAlign = TextAlign.Center, maxLines = 2)
        if (stamp.cities.isNotEmpty()) Text(stamp.cities.take(3).joinToString(" · "), color = Color(0xFF6B5A4E), fontSize = 11.sp,
            textAlign = TextAlign.Center, maxLines = 2)
        Text(pluralStringResource(R.plurals.passport_world_since, stamp.count, stamp.count, formatTimelineDay(stamp.firstMillis)), color = ink.copy(alpha = 0.85f),
            fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}
