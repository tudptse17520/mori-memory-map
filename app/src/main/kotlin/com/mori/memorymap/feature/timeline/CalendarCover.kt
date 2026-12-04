package com.mori.memorymap.feature.timeline

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.feature.capture.rememberMemoryThumbnail
import com.mori.memorymap.feature.memory.Memory
import java.io.File
import java.time.YearMonth
import kotlin.math.sin

private data class CalendarPalette(val deep: Color, val middle: Color, val light: Color)

private fun paletteFor(month: YearMonth) = when (month.monthValue) {
    in 3..5 -> CalendarPalette(Color(0xFF393654), Color(0xFF8F4E72), Color(0xFFFFBFBB))
    in 6..8 -> CalendarPalette(Color(0xFF16394A), Color(0xFF386D78), Color(0xFFA8EBD5))
    in 9..11 -> CalendarPalette(Color(0xFF4D2A3D), Color(0xFF9D574C), Color(0xFFF9B68F))
    else -> CalendarPalette(Color(0xFF26294D), Color(0xFF59579A), Color(0xFFD7CFFF))
}

/** The month's memories that can show on the cover: newest day first, photos only, sleeping capsules left out. Pure. */
internal fun coverMemories(days: Map<java.time.LocalDate, List<Memory>>, max: Int = 8): List<Memory> =
    days.entries.sortedByDescending { it.key }.flatMap { it.value }
        .filter { it.capsule == null || it.capsule.openedAtMillis != null }.take(max)

/**
 * The month's cover (owner 2026-12-03: "các ký ức sẽ thay đổi liên tục ở nền tím"): the month's memories play one after
 * another under a violet veil — each crossfades in over 0.9 s and slowly zooms while it shows (about 4 s) — with dots
 * for where the show is; a tap opens the memory shown. It plays only while the cover is on screen and not scrolling,
 * and rests on one photo otherwise. The photo button turns the photos off for the drawn artwork.
 */
@Composable
internal fun CalendarCover(month: YearMonth, label: String, memories: List<Memory>, coverPhoto: Boolean,
    photo: (Memory) -> File?, animate: Boolean, onOpen: (Memory) -> Unit, onTogglePhoto: () -> Unit) {
    val palette = remember(month.monthValue) { paletteFor(month) }
    val background = remember(palette) { Brush.horizontalGradient(listOf(palette.deep, palette.middle, palette.light)) }
    val veil = remember(palette) {
        Brush.horizontalGradient(listOf(palette.deep.copy(alpha = .92f), palette.middle.copy(alpha = .62f), palette.deep.copy(alpha = .28f)))
    }
    val shows = coverPhoto && memories.isNotEmpty()
    var index by remember(memories) { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(memories, animate, shows) {
        if (!animate || !shows || memories.size < 2) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(4_200)
            index = (index + 1) % memories.size
        }
    }
    val current = memories.getOrNull(index)
    val open = stringResource(R.string.calendar_cover_open)
    Box(Modifier.fillMaxWidth().height(176.dp).clip(RoundedCornerShape(28.dp)).background(background)
        .then(if (shows && current != null) Modifier.clickable(role = Role.Button) { onOpen(current) }
            .semantics { contentDescription = open } else Modifier)) {
        if (shows) {
            androidx.compose.animation.Crossfade(index, Modifier.matchParentSize(), tween(900), label = "coverShow") { i ->
                val memory = memories.getOrNull(i)
                val bitmap = memory?.let { rememberMemoryThumbnail(it, photo, 720).bitmap }
                val zoom = remember(i) { androidx.compose.animation.core.Animatable(1f) }
                androidx.compose.runtime.LaunchedEffect(i, animate) {
                    if (animate) zoom.animateTo(1.1f, tween(5_200, easing = LinearEasing))
                }
                if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoom.value; scaleY = zoom.value; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (i % 2 == 0) .3f else .7f, .5f)
                }, contentScale = ContentScale.Crop)
            }
            Box(Modifier.matchParentSize().background(veil))
            CalendarCoverArtwork(palette.light, false, Modifier.matchParentSize())
        } else CalendarCoverArtwork(palette.light, animate, Modifier.matchParentSize())
        Row(Modifier.fillMaxWidth().align(Alignment.TopStart).padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.calendar_month_marker), color = Color.White.copy(alpha = .88f),
                    style = MoriTypography.caption)
                Text(label, Modifier.semantics { heading() }, color = Color.White, style = MoriTypography.h1)
            }
            if (memories.isNotEmpty()) {
                val action = stringResource(if (coverPhoto) R.string.calendar_photo_off else R.string.calendar_photo_on)
                val interaction = remember { MutableInteractionSource() }
                Box(Modifier.size(46.dp).moriPress(interaction).clip(CircleShape)
                    .background(Color.White.copy(alpha = .18f)).border(1.dp, Color.White.copy(alpha = .3f), CircleShape)
                    .clickable(interaction, indication = null, role = Role.Button, onClick = onTogglePhoto)
                    .semantics { contentDescription = action; selected = coverPhoto }, contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.permission_glyph_photos), null, Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(Color.White))
                }
            }
        }
        if (shows) Row(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            current?.let { memory ->
                Text(memory.title ?: stringResource(R.string.timeline_untitled), Modifier.weight(1f, fill = false),
                    color = Color.White, style = MoriTypography.secondary.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            if (memories.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                memories.indices.forEach { i ->
                    val width by androidx.compose.animation.core.animateDpAsState(if (i == index) 16.dp else 6.dp, tween(300), label = "coverDot")
                    Box(Modifier.height(6.dp).width(width).clip(CircleShape)
                        .background(Color.White.copy(alpha = if (i == index) .95f else .45f)))
                }
            }
        }
    }
}

@Composable
private fun CalendarCoverArtwork(tint: Color, animate: Boolean, modifier: Modifier) {
    val phase = if (animate) {
        rememberInfiniteTransition(label = "calendarCover").animateFloat(
            0f, 6.283185f, infiniteRepeatable(tween(9_600, easing = LinearEasing), RepeatMode.Restart),
            label = "calendarCoverPhase",
        )
    } else null
    Canvas(modifier) {
        val tick = phase?.value ?: 0f
        val scale = size.height
        val at = Offset(size.width - scale * .51f, scale * .44f)
        val shift = sin(tick) * scale * .05f
        drawCircle(tint.copy(alpha = .26f), scale * .49f, at.copy(y = at.y + shift))
        drawCircle(Color.White.copy(alpha = .48f), scale * .22f, at.copy(y = at.y + shift))
        drawCircle(Color.White.copy(alpha = .40f), scale * .38f, at, style = Stroke(1.dp.toPx()))
        for (i in 0..5) {
            val angle = i * 1.12f + tick
            val dot = Offset(at.x - i * scale * .10f + sin(angle) * scale * .032f,
                scale * (.18f + (i * 3 % 7) * .10f) + sin(angle + 1.7f) * scale * .045f)
            drawCircle(Color.White.copy(alpha = .38f + .22f * sin(angle)), scale * (.012f + (i % 3) * .008f), dot)
        }
    }
}
