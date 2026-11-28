package com.mori.memorymap.feature.map

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.capture.rememberThumbnail
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.formatTimelineDay
import java.io.File
import kotlinx.coroutines.delay

/**
 * "Bay qua ký ức" while it plays (owner request 2026-11-12: a map moment unlike any other app). The map flies from the
 * oldest memory to the newest, tilted and turning; at each stop a polaroid of that memory drops in with a spring and a
 * tick under the hand; dots show the way; "Dừng" ends it. The screen's own controls step aside meanwhile.
 */
@Composable
internal fun TourOverlay(tour: TourState, photo: (Memory) -> File?, onStep: (Int) -> Unit, onStop: () -> Unit, onOpen: (Memory) -> Unit) {
    val view = LocalView.current
    val step by rememberUpdatedState(onStep)
    LaunchedEffect(tour.stops) {
        for (i in tour.stops.indices) {
            step(i)
            delay(TOUR_FLIGHT_MILLIS - 300L)
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            delay(TOUR_HOLD_MILLIS + 300L)
        }
        step(tour.stops.size)
    }
    Box(Modifier.fillMaxSize()) {
        // A sky over the tilted map's horizon (the map has none of its own), fading into the land; a soft vignette below.
        Box(Modifier.fillMaxWidth().height(300.dp).background(Brush.verticalGradient(
            0f to Color(0xFF7FB2EA), 0.35f to Color(0xE6A9CDF2), 0.7f to Color(0x66DCEBF9), 1f to Color.Transparent)))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(220.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99241232)))))
        val current = tour.stops.getOrNull(tour.index)
        AnimatedContent(current, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 24.dp), transitionSpec = {
            (slideInVertically(spring(dampingRatio = 0.62f, stiffness = 320f)) { -it } + fadeIn() + scaleIn(initialScale = 0.85f)) togetherWith
                (slideOutVertically(tween(260)) { -it / 2 } + fadeOut(tween(200)))
        }, label = "tourCard") { memory ->
            if (memory != null) Polaroid(memory, photo, tilt = if (tour.index % 2 == 0) -4f else 4f, width = 220.dp,
                modifier = Modifier.clickable(role = Role.Button) { onOpen(memory) })
            else Spacer(Modifier.height(1.dp))
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                tour.stops.indices.forEach { i ->
                    val on by animateFloatAsState(if (i == tour.index) 1f else if (i < tour.index) 0.6f else 0.25f,
                        spring(dampingRatio = 0.6f, stiffness = 500f), label = "tourDot")
                    Box(Modifier.height(8.dp).width(8.dp + 14.dp * (if (i == tour.index) 1f else 0f))
                        .graphicsLayer { alpha = 0.4f + 0.6f * on }
                        .background(if (i <= tour.index) MoriColorPrimitives.gold else Color.White, CircleShape))
                }
            }
            val stop = stringResource(R.string.map_tour_stop)
            Text(stop, Modifier.background(Color.White.copy(alpha = 0.92f), CircleShape).clickable(role = Role.Button, onClick = onStop)
                .padding(horizontal = 26.dp, vertical = 12.dp), color = MoriColorPrimitives.globalText, style = MoriTypography.button)
        }
        Text(stringResource(R.string.map_tour_progress, (tour.index + 1).coerceAtLeast(1), tour.stops.size),
            Modifier.align(Alignment.TopStart).statusBarsPadding().padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = Color.White, style = MoriTypography.caption)
    }
}

/** A polaroid of [memory]: its photo, the day, and the place or title, a little tilted. */
@Composable
internal fun Polaroid(memory: Memory, photo: (Memory) -> File?, tilt: Float, width: Dp, modifier: Modifier = Modifier,
                      caption: Boolean = true) {
    val file = remember(memory.id) { photo(memory) }
    val bitmap = rememberThumbnail(file, 520)
    val place = memory.placeName ?: memory.title
    Column(modifier.graphicsLayer { rotationZ = tilt }.shadow(14.dp, RoundedCornerShape(6.dp))
        .background(Color.White, RoundedCornerShape(6.dp)).padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 14.dp)
        .width(width).semantics(mergeDescendants = true) { }) {
        Box(Modifier.fillMaxWidth().height(width * 0.82f).clip(RoundedCornerShape(3.dp)).background(MoriColorPrimitives.softWarm)) {
            if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (caption) {
            Spacer(Modifier.height(10.dp))
            // The day with its year: the flight crosses years.
            val year = java.time.Instant.ofEpochMilli(memory.createdAtMillis).atZone(java.time.ZoneId.systemDefault()).year
            Text(stringResource(R.string.map_tour_day, formatTimelineDay(memory.createdAtMillis), year), color = Color(0xFF2B2023),
                style = MoriTypography.button)
            if (place != null) Text(place, color = Color(0xFF716B78), style = MoriTypography.caption, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * "Ngày này năm xưa" (owner request 2026-11-12): memories made on this day in earlier years arrive as a little stack of
 * polaroids that fans open with a spring, "N năm trước" over them. A tap opens the nearest year's memory; × closes it.
 * Once a day (the view model remembers).
 */
@Composable
internal fun OnThisDayCard(items: List<Pair<Memory, Int>>, photo: (Memory) -> File?, onOpen: (Memory) -> Unit, onClose: () -> Unit,
                           modifier: Modifier) {
    if (items.isEmpty()) return
    val moving = animatorScale() != 0f
    val fan = remember { Animatable(if (moving) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (fan.value < 1f) {
            delay(900)
            fan.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f))
        }
    }
    val (lead, years) = items.first()
    val title = stringResource(R.string.map_on_this_day)
    val ago = androidx.compose.ui.res.pluralStringResource(R.plurals.map_on_this_day_years, years, years)
    Box(modifier.graphicsLayer {
        alpha = fan.value.coerceIn(0f, 1f)
        translationY = (1f - fan.value) * 40f * density
    }.semantics(mergeDescendants = true) { contentDescription = "$title, $ago" }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(96.dp, 104.dp).clickable(role = Role.Button) { onOpen(lead) }, contentAlignment = Alignment.Center) {
                items.take(3).reversed().forEachIndexed { i, (memory, _) ->
                    val depth = items.take(3).size - 1 - i
                    Polaroid(memory, photo, tilt = 0f, width = 64.dp, caption = false, modifier = Modifier.graphicsLayer {
                        rotationZ = fan.value * (depth * 9f - 4f)
                        translationX = fan.value * depth * 9f * density
                        translationY = -fan.value * depth * 3f * density
                    })
                }
            }
            Column(Modifier.background(Color.White.copy(alpha = 0.94f), RoundedCornerShape(16.dp)).padding(12.dp)) {
                Text(title, color = MoriColorPrimitives.warm, style = MoriTypography.caption)
                Text(ago, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                lead.placeName?.let { Text(it, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption, maxLines = 1) }
            }
            Box(Modifier.size(36.dp).background(Color.White.copy(alpha = 0.9f), CircleShape)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.map_on_this_day_close), onClick = onClose),
                contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.line_icon_x), null, Modifier.size(18.dp),
                    colorFilter = ColorFilter.tint(MoriColorPrimitives.globalSecondaryText))
            }
        }
    }
}
