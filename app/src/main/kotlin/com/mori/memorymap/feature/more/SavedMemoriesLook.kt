package com.mori.memorymap.feature.more

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.formatTimelineDay
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.settings.SettingsTopNavigation
import com.mori.memorymap.feature.timeline.MemoryCardPhoto
import kotlinx.coroutines.delay

/**
 * "Ký ức đã lưu" redesigned (owner 2026-12-03: "giao diện UI/UX thật đẹp, nổi bật và mượt mà"): a collage cover of the
 * newest favourites under a rose–violet veil with the count and a heart that pops in; newest/oldest chips; then a
 * two-column staggered grid of photo cards (heart badge, title and day on the photo) that rise in once. Empty: a big
 * heart and how to save one. Nothing moves at rest.
 */
@Composable
internal fun SavedMemoriesLook(memories: List<Memory>, repository: MemoryRepository, onBack: () -> Unit, onOpen: (Memory) -> Unit) {
    var oldestFirst by rememberSaveable { mutableStateOf(false) }
    val shown = remember(memories, oldestFirst) { if (oldestFirst) memories.asReversed() else memories }
    val risen = remember { HashSet<String>() }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            SettingsTopNavigation(stringResource(R.string.saved_title), onBack)
            LazyVerticalStaggeredGrid(StaggeredGridCells.Adaptive(160.dp), Modifier.fillMaxSize().widthIn(max = 900.dp).align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalItemSpacing = 12.dp) {
                item(key = "cover", span = StaggeredGridItemSpan.FullLine) { SavedCover(memories, repository) }
                if (memories.isNotEmpty()) item(key = "sort", span = StaggeredGridItemSpan.FullLine) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SortChip(stringResource(R.string.saved_newest), !oldestFirst) { oldestFirst = false }
                        SortChip(stringResource(R.string.saved_oldest), oldestFirst) { oldestFirst = true }
                    }
                }
                if (memories.isEmpty()) item(key = "empty", span = StaggeredGridItemSpan.FullLine) { SavedEmpty() }
                itemsIndexed(shown, key = { _, m -> m.id }) { index, memory ->
                    SavedCard(memory, repository, tall = index % 3 == 0, appear = memory.id !in risen, order = index,
                        onShown = { risen += memory.id }, onOpen = onOpen, modifier = Modifier.animateItem())
                }
            }
        }
    }
}

@Composable
private fun SavedCover(memories: List<Memory>, repository: MemoryRepository) {
    val moving = animatorScale() != 0f
    val heart = remember { Animatable(if (moving) 0f else 1f) }
    LaunchedEffect(Unit) { heart.animateTo(1f, spring(dampingRatio = .4f, stiffness = 300f)) }
    val picks = memories.take(3)
    Box(Modifier.fillMaxWidth().height(190.dp).shadow(14.dp, RoundedCornerShape(28.dp), ambientColor = MoriColorPrimitives.pink.copy(alpha = .3f),
        spotColor = MoriColorPrimitives.pink.copy(alpha = .3f)).clip(RoundedCornerShape(28.dp))
        .background(Brush.linearGradient(listOf(Color(0xFFFF8FB1), Color(0xFFB98CFF))))) {
        if (picks.isNotEmpty()) Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            MemoryCardPhoto(picks[0], repository::photo, Modifier.weight(1.3f).fillMaxHeight())
            if (picks.size > 1) Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MemoryCardPhoto(picks[1], repository::photo, Modifier.weight(1f).fillMaxWidth())
                if (picks.size > 2) MemoryCardPhoto(picks[2], repository::photo, Modifier.weight(1f).fillMaxWidth())
            }
        }
        Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color(0xE6D9467A), Color(0x99A35CFF), Color(0x33A35CFF)))))
        Column(Modifier.align(Alignment.BottomStart).padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("❤", Modifier.graphicsLayer { scaleX = heart.value; scaleY = heart.value; alpha = heart.value.coerceIn(0f, 1f) },
                color = Color.White, fontSize = 30.sp)
            Text(stringResource(R.string.saved_title), Modifier.semantics { heading() }, color = Color.White, style = MoriTypography.h1)
            Text(stringResource(R.string.saved_count, memories.size), color = Color.White.copy(alpha = .9f), style = MoriTypography.secondary)
        }
    }
}

@Composable
private fun SortChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val fill by animateColorAsState(if (selected) MoriColorPrimitives.globalText else MoriColorPrimitives.surface.copy(alpha = .85f), tween(220), label = "sortFill")
    val ink by animateColorAsState(if (selected) MoriColorPrimitives.cream else MoriColorPrimitives.globalText, tween(220), label = "sortInk")
    val press = remember { MutableInteractionSource() }
    Text(label, Modifier.heightIn(min = 38.dp).moriPress(press).clip(CircleShape).background(fill)
        .then(if (selected) Modifier else Modifier.border(1.dp, MoriColorPrimitives.hairline, CircleShape))
        .selectable(selected, press, indication = null, role = Role.Tab, onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp),
        color = ink, style = MoriTypography.secondary.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium))
}

@Composable
private fun SavedCard(memory: Memory, repository: MemoryRepository, tall: Boolean, appear: Boolean, order: Int, onShown: () -> Unit,
    onOpen: (Memory) -> Unit, modifier: Modifier) {
    val moving = animatorScale() != 0f
    val rise = remember { Animatable(if (appear && moving) 0f else 1f) }
    LaunchedEffect(Unit) {
        onShown()
        if (rise.value < 1f) { delay((order % 8) * 35L); rise.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }
    }
    val title = memory.title ?: stringResource(R.string.timeline_untitled)
    val day = formatTimelineDay(memory.createdAtMillis)
    val label = "$title, $day"
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(22.dp)
    Box(modifier.fillMaxWidth().height(if (tall) 250.dp else 190.dp)
        .graphicsLayer { alpha = rise.value; translationY = (1f - rise.value) * 24.dp.toPx(); scaleX = .95f + .05f * rise.value; scaleY = scaleX }
        .moriPress(press).shadow(8.dp, shape, ambientColor = MoriColorPrimitives.deepWarm.copy(alpha = .2f), spotColor = MoriColorPrimitives.deepWarm.copy(alpha = .25f))
        .clip(shape).background(MoriColorPrimitives.softWarm)
        .clickable(press, indication = null, role = Role.Button) { onOpen(memory) }.clearAndSetSemantics { contentDescription = label }) {
        MemoryCardPhoto(memory, repository::photo, Modifier.matchParentSize())
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.55f)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .72f)))))
        Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(30.dp).background(Color.White.copy(alpha = .9f), CircleShape),
            contentAlignment = Alignment.Center) { Text("❤", color = Color(0xFFE5446D), fontSize = 14.sp) }
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, style = MoriTypography.body.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(day, color = Color.White.copy(alpha = .85f), style = MoriTypography.caption)
        }
        Box(Modifier.matchParentSize().border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .3f), Color.White.copy(alpha = .05f))), shape))
    }
}

@Composable
private fun SavedEmpty() {
    val moving = animatorScale() != 0f
    val pop = remember { Animatable(if (moving) .6f else 1f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 260f)) }
    Column(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(96.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            .background(Brush.linearGradient(listOf(Color(0xFFFF8FB1), Color(0xFFB98CFF))), CircleShape), contentAlignment = Alignment.Center) {
            Text("❤", color = Color.White, fontSize = 44.sp)
        }
        Text(stringResource(R.string.saved_empty_title), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText,
            style = MoriTypography.h2, textAlign = TextAlign.Center)
        Text(stringResource(R.string.saved_empty_body), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary,
            textAlign = TextAlign.Center)
    }
}
