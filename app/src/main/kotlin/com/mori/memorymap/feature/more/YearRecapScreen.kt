package com.mori.memorymap.feature.more

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.core.view.WindowCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriPalette
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.feature.capture.rememberMemoryThumbnail
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.formatCaptureDay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PAGE_MILLIS = 7_000

/** The story keeps a high-contrast background as its colours change between pages. */
private val PageSkies = listOf(
    listOf(Color(0xFF201334), Color(0xFF482B67), Color(0xFF753C65)),
    listOf(Color(0xFF201B4C), Color(0xFF344285), Color(0xFF403265)),
    listOf(Color(0xFF142F36), Color(0xFF175C58), Color(0xFF263E53)),
    listOf(Color(0xFF391C3C), Color(0xFF78364C), Color(0xFF612F44)),
    listOf(Color(0xFF1B1F4B), Color(0xFF3F3264), Color(0xFF623F59)),
)
private val PageAccents = listOf(Color(0xFFF7B9D7), Color(0xFFC1CDFF), Color(0xFFA2F0D2), Color(0xFFFFBCAE), Color(0xFFFFD29A))

/**
 * Yearly Recap (Figma 39–43): a story of the year from this device's memories. Segments at the top fill as each page
 * plays, a tap on the right / left half goes forward / back, a swipe works too; each page's text and photos
 * rise in when it opens. With animations off nothing plays by itself: the user taps through.
 */
@Composable
internal fun YearRecapScreen(vm: YearRecapViewModel, onClose: () -> Unit, onOpen: (Memory) -> Unit) {
    val recap by vm.recap.collectAsState()
    val pages = recapPages(recap)
    val pager = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val moving = animatorScale() != 0f
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val activity = LocalActivity.current
    val dark = MoriPalette.dark
    DisposableEffect(activity, dark) {
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = !MoriPalette.dark
            controller?.isAppearanceLightNavigationBars = !MoriPalette.dark
        }
    }
    var automatic by rememberSaveable { mutableStateOf(true) }
    val current = pager.settledPage.coerceIn(0, pages.lastIndex)
    val progress = remember(current) { Animatable(0f) }
    val go = { delta: Int -> scope.launch { pager.animateScrollToPage((pager.currentPage + delta).coerceIn(0, pages.lastIndex)) }; Unit }
    LaunchedEffect(current, automatic, lifecycle, pager.isScrollInProgress, moving, pages.size) {
        if (!moving || !automatic || lifecycle != Lifecycle.State.RESUMED || pager.isScrollInProgress) return@LaunchedEffect
        val remaining = ((1f - progress.value) * PAGE_MILLIS).toInt().coerceAtLeast(1)
        progress.animateTo(1f, tween(remaining, easing = LinearEasing))
        if (current < pages.lastIndex) go(1)
    }
    val tint = PageAccents[pages[current].ordinal]
    Box(Modifier.fillMaxSize().background(Color(0xFF19162D))) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            val position = stringResource(R.string.recap_page, current + 1, pages.size)
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = position },
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in pages.indices) {
                    Canvas(Modifier.weight(1f).height(4.dp).clip(CircleShape)) {
                        drawRect(Color.White.copy(alpha = .20f))
                        val fill = when {
                            i < current -> 1f
                            i == current -> if (moving) progress.value.coerceAtLeast(.06f) else 1f
                            else -> 0f
                        }
                        drawRect(tint, size = size.copy(width = size.width * fill))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.recap_title, vm.year), Modifier.weight(1f), color = MoriColorPrimitives.white,
                    style = MoriTypography.button)
                RecapControl(stringResource(R.string.recap_close), onClick = onClose) {
                    Image(painterResource(R.drawable.camera_icon_close), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(Color.White))
                }
            }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp), pageSpacing = 10.dp) { index ->
                val page = pages[index]
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(PageSkies[page.ordinal]))
                    .pointerInput(index, pages.size) {
                        detectTapGestures { offset -> if (offset.x > size.width / 2) go(1) else go(-1) }
                    }) {
                    YearOrbits(PageAccents[page.ordinal], Modifier.matchParentSize())
                    RecapPage(page, recap, vm, current = index == pager.currentPage, onOpen = onOpen)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                RecapControl(stringResource(R.string.recap_previous), enabled = current > 0, onClick = { go(-1) }) {
                    Image(painterResource(R.drawable.chat_arrow_back), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(Color.White))
                }
                Text(position, color = tint, style = MoriTypography.caption)
                if (moving) RecapControl(stringResource(if (automatic) R.string.recap_pause else R.string.recap_resume),
                    onClick = { automatic = !automatic }) { RecapPlayGlyph(automatic, tint) }
                RecapControl(stringResource(if (current < pages.lastIndex) R.string.recap_next else R.string.recap_close),
                    onClick = { if (current < pages.lastIndex) go(1) else onClose() }) {
                    Image(painterResource(if (current < pages.lastIndex) R.drawable.line_icon_chevron_right else R.drawable.camera_icon_close),
                        null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(Color.White))
                }
            }
        }
    }
}

@Composable
private fun RecapControl(label: String, enabled: Boolean = true, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(Modifier.size(48.dp).moriPress(interaction, enabled).clip(RoundedCornerShape(16.dp))
        .background(Color.White.copy(alpha = if (enabled) .13f else .06f))
        .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer { alpha = if (enabled) 1f else .37f }) { icon() }
    }
}

@Composable
private fun RecapPlayGlyph(pause: Boolean, ink: Color) {
    Canvas(Modifier.size(20.dp)) {
        if (pause) {
            for (x in listOf(.33f, .67f)) drawLine(ink, Offset(size.width * x, size.height * .18f),
                Offset(size.width * x, size.height * .82f), 2.5.dp.toPx(), StrokeCap.Round)
        } else drawPath(Path().apply {
            moveTo(size.width * .28f, size.height * .12f)
            lineTo(size.width * .86f, size.height * .50f)
            lineTo(size.width * .28f, size.height * .88f)
            close()
        }, ink)
    }
}

/** One page; its content rises in (soft spring) each time it becomes the current page. */
@Composable
private fun BoxScope.RecapPage(page: RecapPage, recap: YearRecap, vm: YearRecapViewModel, current: Boolean,
    onOpen: (Memory) -> Unit) {
    val moving = animatorScale() != 0f
    val rise = remember { Animatable(if (moving && current) 0f else 1f) }
    LaunchedEffect(current, moving) { if (current && moving) { rise.snapTo(0f); rise.animateTo(1f, MoriMotion.soft()) } }
    val stats = recap.stats
    Column(Modifier.align(Alignment.Center).widthIn(max = 520.dp).fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp, vertical = 18.dp)
        .graphicsLayer { translationY = (1f - rise.value) * 22.dp.toPx(); alpha = rise.value.coerceIn(0f, 1f) },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
        when (page) {
            RecapPage.Cover -> {
                PhotoFan(recap.highlights.take(3), vm, rise.value)
                Big(stringResource(R.string.recap_cover_heading, vm.year))
                Line(if (stats.memories == 0) stringResource(R.string.recap_closing_empty, vm.year)
                    else stringResource(R.string.recap_cover_line, pluralStringResource(R.plurals.count_memories, stats.memories, stats.memories), pluralStringResource(R.plurals.count_photos, stats.photos, stats.photos)))
            }
            RecapPage.Months -> {
                Big(stringResource(R.string.recap_months_heading))
                MonthChart(stats.perMonth, stats.busiestMonth, rise.value)
                stats.busiestMonth?.let { month ->
                    Line(stringResource(R.string.recap_months_line, month, stats.perMonth[month - 1]))
                }
            }
            RecapPage.Places -> {
                Image(painterResource(R.drawable.memory_icon_pin), null, Modifier.size(56.dp),
                    colorFilter = ColorFilter.tint(MoriColorPrimitives.white))
                Big(recap.topPlace ?: stringResource(R.string.recap_places_heading))
                Line(if (recap.topPlace != null) stringResource(R.string.recap_places_line, pluralStringResource(R.plurals.count_memories, recap.topPlaceCount, recap.topPlaceCount), pluralStringResource(R.plurals.count_places, stats.places, stats.places))
                    else pluralStringResource(R.plurals.recap_places_unnamed, stats.places, stats.places))
            }
            RecapPage.Favorites -> {
                Big(stringResource(R.string.recap_favorites_heading))
                Line(if (stats.favorites > 0) pluralStringResource(R.plurals.recap_favorites_line, stats.favorites, stats.favorites)
                    else stringResource(R.string.recap_highlights_line))
                PhotoGrid(recap.highlights, vm, onOpen)
            }
            RecapPage.Closing -> {
                Big(stringResource(R.string.recap_closing_heading))
                val first = recap.first
                val last = recap.last
                Line(if (first != null && last != null) stringResource(R.string.recap_closing_line,
                    formatCaptureDay(first.createdAtMillis, true), formatCaptureDay(last.createdAtMillis, true), stats.memories)
                    else stringResource(R.string.recap_closing_empty, vm.year))
            }
        }
    }
}

@Composable
private fun Big(text: String) {
    Text(text, Modifier.semantics { heading() }, color = MoriColorPrimitives.white, style = MoriTypography.h1, textAlign = TextAlign.Center)
}

@Composable
private fun Line(text: String) {
    Text(text, color = MoriColorPrimitives.white.copy(alpha = 0.88f), style = MoriTypography.body, textAlign = TextAlign.Center)
}

/** Up to three photos fanned like prints on a table; they spread out as the page opens. */
@Composable
private fun PhotoFan(memories: List<Memory>, vm: YearRecapViewModel, spread: Float) {
    if (memories.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth().height(206.dp), contentAlignment = Alignment.Center) {
        val fanWidth = minOf(144.dp, maxWidth * .52f)
        val separation = minOf(63.dp, maxWidth * .21f)
        memories.forEachIndexed { i, memory ->
            val side = i - (memories.size - 1) / 2f
            val photo = rememberMemoryThumbnail(memory, vm.repository::photo, 480).bitmap
            Box(Modifier.width(fanWidth).aspectRatio(3f / 4f)
                .graphicsLayer {
                    rotationZ = side * 9f * spread
                    translationX = side * separation.toPx() * spread
                    translationY = kotlin.math.abs(side) * 12.dp.toPx() * spread
                }
                .shadow(16.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))
                .border(3.dp, MoriColorPrimitives.white, RoundedCornerShape(18.dp))
                .background(MoriColorPrimitives.softWarm)) {
                if (photo != null) Image(photo.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}

/** Twelve bars that grow as the page opens; the busiest month is solid white, the rest translucent. */
@Composable
private fun MonthChart(perMonth: List<Int>, busiest: Int?, grow: Float) {
    val top = (perMonth.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(160.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom) {
        perMonth.forEachIndexed { i, count ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height((128f * count / top * grow).coerceAtLeast(4f).dp).clip(RoundedCornerShape(6.dp))
                    .background(MoriColorPrimitives.white.copy(alpha = if (i + 1 == busiest) 1f else 0.4f)))
                Text((i + 1).toString(), Modifier.offset(y = 4.dp), color = MoriColorPrimitives.white.copy(alpha = 0.8f),
                    style = MoriTypography.caption)
            }
        }
    }
}

/** Up to four highlights in a 2 × 2 grid; each opens its memory. */
@Composable
private fun PhotoGrid(memories: List<Memory>, vm: YearRecapViewModel, onOpen: (Memory) -> Unit) {
    Column(Modifier.widthIn(max = 306.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in memories.chunked(2)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (memory in row) {
                val photo = rememberMemoryThumbnail(memory, vm.repository::photo, 360).bitmap
                val label = memory.title ?: formatCaptureDay(memory.createdAtMillis, true)
                val interaction = remember { MutableInteractionSource() }
                Box(Modifier.weight(1f).aspectRatio(1.22f).moriPress(interaction).clip(RoundedCornerShape(18.dp))
                    .background(MoriColorPrimitives.softWarm).border(2.dp, Color.White.copy(alpha = .72f), RoundedCornerShape(18.dp))
                    .clickable(interaction, indication = null, role = Role.Button) { onOpen(memory) }
                    .semantics { contentDescription = label }) {
                    if (photo != null) Image(photo.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}
