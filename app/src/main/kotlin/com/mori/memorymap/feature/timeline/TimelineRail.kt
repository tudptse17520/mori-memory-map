package com.mori.memorymap.feature.timeline

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.designsystem.moriSharedPhoto
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.formatCaptureTime
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * The redesigned Timeline (owner 2026-12-03: "đẹp hơn, xịn hơn, nịnh mắt hơn và mượt hơn"): a warm rail down the left
 * with a day badge where each day begins and a dot per memory, and the memory as a cinematic photo card with its title
 * on the photo. Cards rise in once, the first time they come on screen, and press softly; nothing moves at rest.
 */
private val RailWidth = 54.dp
private val TimelinePhotoHeight = 214.dp
private val TimelineHeroHeight = 268.dp

/** Whether each memory of a month starts a new day (newest first), for the day badges. Pure. */
internal fun dayStarts(memories: List<Memory>, zone: ZoneId): List<Boolean> {
    var previous: LocalDate? = null
    return memories.map { memory ->
        val day = Instant.ofEpochMilli(memory.createdAtMillis).atZone(zone).toLocalDate()
        (day != previous).also { previous = day }
    }
}

/** The header line under the title: how many memories and places the list holds. */
@Composable
internal fun TimelineSummary(months: List<TimelineMonth>) {
    val all = remember(months) { months.flatMap { it.memories } }
    val places = remember(all) { all.mapNotNull { it.placeName?.takeIf(String::isNotBlank) }.distinct().size }
    Text(stringResource(R.string.timeline_summary, all.size, places), color = MoriColorPrimitives.globalSecondaryText,
        style = MoriTypography.secondary)
}

/** Year choices as pills; the chosen one fills warm (the colour eases over). */
@Composable
internal fun TimelineYears(state: TimelineContent.Ready, onSelect: (Int?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (year in listOf(null) + state.years) {
            val selected = year == state.selectedYear
            val fill by animateColorAsState(if (selected) MoriColorPrimitives.deepWarm else MoriColorPrimitives.surface.copy(alpha = .85f),
                tween(220), label = "yearFill")
            val ink by animateColorAsState(if (selected) Color.White else MoriColorPrimitives.globalText, tween(220), label = "yearInk")
            val press = remember { MutableInteractionSource() }
            Box(Modifier.heightIn(min = 40.dp).widthIn(min = 58.dp).moriPress(press).clip(CircleShape).background(fill)
                .selectable(selected, press, indication = null, role = Role.Tab) { if (!selected) onSelect(year) }
                .padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                Text(year?.toString() ?: stringResource(R.string.calendar_all_years), color = ink,
                    style = MoriTypography.secondary.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1)
            }
        }
    }
}

/** A month's heading: the month large, the year beside it when several years show, and its count in a pill. */
@Composable
internal fun TimelineMonthHeader(month: TimelineMonth, showYear: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val name = remember(month.month) {
            java.time.Month.of(month.month).getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
                .replaceFirstChar { it.titlecase(Locale.getDefault()) }
        }
        Text(name, color = MoriColorPrimitives.globalText,
            style = MoriTypography.h2)
        if (showYear) Text(month.year.toString(), color = MoriColorPrimitives.warm, style = MoriTypography.title)
        Spacer(Modifier.weight(1f))
        Text(stringResource(R.string.timeline_month_count, month.memories.size),
            Modifier.background(MoriColorPrimitives.softWarm, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
            color = MoriColorPrimitives.deepWarm, style = MoriTypography.caption)
    }
}

/**
 * One memory on the rail: the day badge when the day begins (number and weekday), the rail's dot, and the photo card.
 * [appear] is false once this card has been shown.
 */
@Composable
internal fun TimelineEntry(
    memory: Memory,
    photo: (Memory) -> File?,
    dayStart: Boolean,
    appear: Boolean,
    onShown: () -> Unit,
    onOpen: (Memory) -> Unit,
    modifier: Modifier = Modifier,
) {
    val zone = remember { ZoneId.systemDefault() }
    val at = remember(memory.createdAtMillis) { Instant.ofEpochMilli(memory.createdAtMillis).atZone(zone) }
    val moving = animatorScale() != 0f
    val rise = remember { Animatable(if (appear && moving) 0f else 1f) }
    LaunchedEffect(Unit) {
        onShown()
        if (rise.value < 1f) rise.animateTo(1f, tween(360, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    val rail = MoriColorPrimitives.warm
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        // A badge where a day starts, a dot otherwise; the line itself is drawn once for the list ([timelineRail]).
        Box(Modifier.width(RailWidth).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            if (dayStart) Column(Modifier.padding(top = 4.dp).width(44.dp).clip(RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(listOf(MoriColorPrimitives.surface, MoriColorPrimitives.softWarm)))
                .border(1.dp, rail.copy(alpha = .25f), RoundedCornerShape(14.dp)).padding(vertical = 5.dp)
                .clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(at.dayOfMonth.toString(), color = MoriColorPrimitives.globalText, fontSize = 18.sp,
                    style = MoriTypography.title.copy(fontWeight = FontWeight.Bold))
                Text(at.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), color = MoriColorPrimitives.warm,
                    style = MoriTypography.caption, maxLines = 1)
            } else Box(Modifier.padding(top = 22.dp).size(11.dp).background(MoriColorPrimitives.surface, CircleShape)
                .border(3.dp, rail.copy(alpha = .7f), CircleShape))
        }
        TimelinePhotoCard(memory, photo, onOpen, hero = dayStart, modifier = Modifier.weight(1f).padding(bottom = 20.dp).graphicsLayer {
            val v = rise.value
            alpha = v
            translationY = (1f - v) * 28.dp.toPx()
            scaleX = .96f + .04f * v
            scaleY = scaleX
        })
    }
}

/**
 * The memory as an editorial photo card (owner 2026-12-03: "đẹp mắt, sang và nịnh mắt hơn"): the photo fills the card
 * (taller for the first memory of a day), rounded 24 with a soft tinted shadow and a hairline of light; a deep fade at
 * its foot carries the title in bold and the time and place as frosted pills. No per-frame work while scrolling.
 */
@Composable
internal fun TimelinePhotoCard(memory: Memory, photo: (Memory) -> File?, onOpen: (Memory) -> Unit, modifier: Modifier, hero: Boolean) {
    val sleeping = memory.capsule != null && memory.capsule.openedAtMillis == null
    val title = if (sleeping) stringResource(R.string.capsule_card) else memory.title ?: stringResource(R.string.timeline_untitled)
    val time = formatCaptureTime(memory.createdAtMillis)
    val place = if (memory.location != null) com.mori.memorymap.feature.memory.placeLabel(memory.placeDetail, memory.placeName) else null
    val label = memoryCardLabel(title, listOfNotNull(time, place).joinToString(" · "))
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(24.dp)
    Box(modifier.fillMaxWidth().height(if (hero) TimelineHeroHeight else TimelinePhotoHeight).moriPress(press)
        .shadow(if (hero) 14.dp else 9.dp, shape, ambientColor = MoriColorPrimitives.deepWarm.copy(alpha = .25f),
            spotColor = MoriColorPrimitives.deepWarm.copy(alpha = .30f))
        .clip(shape).background(MoriColorPrimitives.softWarm)
        .clickable(press, indication = null, role = Role.Button) { onOpen(memory) }
        .clearAndSetSemantics {
            contentDescription = label
            role = Role.Button
            onClick { onOpen(memory); true }
        }) {
        if (sleeping) com.mori.memorymap.feature.plus.CapsuleCardArt(memory, Modifier.matchParentSize())
        else MemoryCardPhoto(memory, photo, Modifier.matchParentSize().moriSharedPhoto(memory.id))
        // A light top fade so the chips read on bright skies; a deep foot for the title.
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(64.dp)
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .28f), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.62f)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .35f), Color.Black.copy(alpha = .78f)))))
        Row(Modifier.align(Alignment.TopStart).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GlassPill("🕒 $time")
            if (memory.videoFile != null) GlassPill("▶ " + (memory.videoMillis?.let { com.mori.memorymap.feature.capture.clipLabel(it) } ?: ""))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = Color.White, fontSize = if (hero) 22.sp else 19.sp, lineHeight = if (hero) 27.sp else 24.sp,
                style = MoriTypography.title.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (place != null) GlassPill("📍 $place", Modifier.fillMaxWidth(fraction = 1f))
        }
        Box(Modifier.matchParentSize().border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .35f), Color.White.copy(alpha = .06f))), shape))
    }
}

/** A small frosted pill on the photo (a translucent light fill, no blur: smooth while scrolling). */
@Composable
private fun GlassPill(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.wrapContentWidth(Alignment.Start).background(Color.White.copy(alpha = .18f), CircleShape)
        .border(1.dp, Color.White.copy(alpha = .22f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
        color = Color.White, style = MoriTypography.caption.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/**
 * The timeline's rail (owner 2026-12-04, replacing the LED beads: "đẹp hơn, chuyên nghiệp hơn… mượt mà"): one fine
 * track down the memories, the part already scrolled past filled with a sapphire → pink → violet gradient, and a
 * glowing head at the reading line (a third down the screen). While the list moves the head brightens and draws a
 * short comet tail behind it in the direction of travel; when it stops, the tail draws in and the glow settles.
 * Drawn behind the list from the scroll position only: nothing runs while the list is still.
 */
@Composable
internal fun Modifier.timelineRail(list: androidx.compose.foundation.lazy.LazyListState, railX: androidx.compose.ui.unit.Dp): Modifier {
    val moving = list.isScrollInProgress && animatorScale() != 0f
    val energy by androidx.compose.animation.core.animateFloatAsState(if (moving) 1f else 0f,
        if (moving) tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing) else tween(520), label = "railEnergy")
    // Which way the list travels (1 = towards older memories), for the tail.
    val direction = remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    LaunchedEffect(list) {
        var last = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
        androidx.compose.runtime.snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { now ->
            val forward = now.first > last.first || (now.first == last.first && now.second > last.second)
            if (now != last) direction.floatValue = if (forward) 1f else -1f
            last = now
        }
    }
    val track = MoriColorPrimitives.globalText.copy(alpha = .10f)
    val start = MoriColorPrimitives.warm
    val middle = MoriColorPrimitives.pink
    val end = Color(0xFF8B6CFF)
    return drawBehind { clipRect {
        val x = railX.toPx()
        // The memories' stretches of the list, joined where cards follow each other (gaps at month titles).
        val spans = ArrayList<FloatArray>()
        for (item in list.layoutInfo.visibleItemsInfo) {
            if (item.contentType != "memory") continue
            val a = item.offset.toFloat(); val b = (item.offset + item.size).toFloat()
            val open = spans.lastOrNull()
            if (open != null && a - open[1] < 1f) open[1] = b else spans += floatArrayOf(a, b)
        }
        if (spans.isEmpty()) return@clipRect
        val head = size.height * .36f
        val e = energy
        val width = 2.dp.toPx()
        var headOn = false
        for (span in spans) {
            // Soft ends where a month's memories begin and end on screen (under the first badge, above the last gap);
            // never above or below the list itself (the title and buttons sit above it).
            val top = if (span[0] > 0f) span[0] + 26.dp.toPx() else 0f
            val bottom = if (span[1] < size.height) span[1] - 26.dp.toPx() else size.height
            if (bottom <= top) continue
            drawLine(track, Offset(x, top), Offset(x, bottom), width, androidx.compose.ui.graphics.StrokeCap.Round)
            val filled = head.coerceIn(top, bottom)
            // The colours run along the filled part, so the brightest end is always at the head.
            if (filled > top) drawLine(Brush.verticalGradient(listOf(start, middle, end), top, filled),
                Offset(x, top), Offset(x, filled), width + .6.dp.toPx() * e,
                androidx.compose.ui.graphics.StrokeCap.Round)
            if (head in top..bottom) headOn = true
        }
        if (!headOn) return@clipRect
        val color = androidx.compose.ui.graphics.lerp(middle, end, .35f)
        // The comet tail: behind the head, opposite the travel, only while moving.
        if (e > .02f) {
            val tail = 34.dp.toPx() * e
            val dir = -direction.floatValue
            val from = head + dir * tail
            drawLine(Brush.verticalGradient(listOf(color.copy(alpha = 0f), color.copy(alpha = .75f * e)),
                startY = from, endY = head), Offset(x, from), Offset(x, head), 5.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
        }
        drawCircle(color.copy(alpha = .10f + .16f * e), radius = (11f + 6f * e).dp.toPx(), center = Offset(x, head))
        drawCircle(color.copy(alpha = .22f + .2f * e), radius = 6.5.dp.toPx(), center = Offset(x, head))
        drawCircle(Color.White, radius = 3.8.dp.toPx(), center = Offset(x, head))
        drawCircle(color, radius = 2.2.dp.toPx(), center = Offset(x, head))
    } }
}
