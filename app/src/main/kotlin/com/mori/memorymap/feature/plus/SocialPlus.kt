package com.mori.memorymap.feature.plus

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.capture.rememberThumbnail
import com.mori.memorymap.feature.friends.FriendsOverview
import com.mori.memorymap.feature.friends.FriendsRepository
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.plus.PlusGold
import com.mori.memorymap.feature.plus.PlusPill
import com.mori.memorymap.feature.plus.PlusScaffold
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The friends overview for "Dấu chân giao nhau" and "Bản đồ đôi" (null while loading, empty on failure). */
class SocialPlusViewModel(friends: FriendsRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) : ViewModel(scope) {
    private val local = MutableStateFlow<FriendsOverview?>(null)
    val overview: StateFlow<FriendsOverview?> = local.asStateFlow()
    init {
        viewModelScope.launch { local.value = (friends.overview() as? FriendsResult.Ok)?.value ?: FriendsOverview() }
    }
}

private val Warm = Color(0xFFFFB25E)
private val Cool = Color(0xFF5EC8FF)
private val Day = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/**
 * "Dấu chân giao nhau" (Mori+): two trails, warm and cool, run in from either side and meet with a ring of light; below,
 * each place the user and a friend both stood, days or years apart, with both photos. Plays once, then rests.
 */
@Composable
internal fun CrossingsScreen(viewModel: SocialPlusViewModel, memories: MemoryRepository, onOpen: (Memory) -> Unit, onBack: () -> Unit) {
    val overview by viewModel.overview.collectAsState()
    val mine by memories.memories.collectAsState()
    val zone = remember { ZoneId.systemDefault() }
    val list = remember(overview, mine) { overview?.let { crossings(mine.orEmpty(), it.received, zone) }.orEmpty() }
    PlusScaffold(stringResource(R.string.plus_crossings), onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MeetingTrails(Modifier.fillMaxWidth().height(170.dp))
            Text(if (overview == null) stringResource(R.string.crossings_loading) else
                pluralStringResource(R.plurals.crossings_count, list.size, list.size), Modifier.fillMaxWidth(),
                color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (overview != null && list.isEmpty()) Text(stringResource(R.string.crossings_empty), color = Color(0xB3FFFFFF),
                style = MoriTypography.secondary)
            list.forEach { c -> CrossingCard(c, memories) { onOpen(c.mine) } }
        }
    }
}

@Composable
private fun MeetingTrails(modifier: Modifier) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(1800, easing = FastOutSlowInEasing)) }
    Canvas(modifier) {
        val t = p.value
        val c = Offset(size.width / 2, size.height / 2)
        fun trail(from: Offset, bend: Float, colour: Color) {
            val path = Path()
            val steps = 40
            path.moveTo(from.x, from.y)
            for (i in 1..(steps * (t / 0.7f).coerceAtMost(1f)).toInt()) {
                val k = i / steps.toFloat()
                val x = from.x + (c.x - from.x) * k
                val y = from.y + (c.y - from.y) * k + kotlin.math.sin(k * Math.PI.toFloat()) * bend
                path.lineTo(x, y)
            }
            drawPath(path, colour.copy(alpha = 0.35f), style = Stroke(10.dp.toPx()))
            drawPath(path, colour, style = Stroke(3.dp.toPx()))
        }
        trail(Offset(0f, size.height * 0.8f), -size.height * 0.4f, Warm)
        trail(Offset(size.width, size.height * 0.2f), size.height * 0.4f, Cool)
        val meet = ((t - 0.7f) / 0.3f).coerceIn(0f, 1f)
        if (meet > 0f) {
            drawCircle(Color.White.copy(alpha = 1f - meet), size.height * 0.5f * meet, c, style = Stroke(3.dp.toPx()))
            drawCircle(Brush.radialGradient(listOf(Color.White, PlusGold.copy(alpha = 0.4f), Color.Transparent), c, 22.dp.toPx()), 22.dp.toPx(), c)
        }
    }
}

@Composable
private fun CrossingCard(c: Crossing, memories: MemoryRepository, onClick: () -> Unit) {
    val px = with(LocalDensity.current) { 120.dp.roundToPx() }
    val mineThumb = rememberThumbnail(memories.photo(c.mine), px)
    val theirThumb = remember(c.theirs.id) { c.theirs.thumbnail?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    val (years, months, days) = gapParts(c.daysApart)
    val gap = listOfNotNull(
        years.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.gap_years, it.toInt(), it.toInt()) },
        months.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.gap_months, it.toInt(), it.toInt()) },
        days.takeIf { years == 0L && (it > 0 || months == 0L) }?.let { pluralStringResource(R.plurals.gap_days, it.toInt(), it.toInt()) },
    ).joinToString(" ")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0x1FFFFFFF)).clickable(role = Role.Button, onClick = onClick)
        .padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Photo(mineThumb?.asImageBitmap(), Warm, Modifier.weight(1f))
            Box(Modifier.size(14.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color.White, PlusGold))))
            Photo(theirThumb?.asImageBitmap(), Cool, Modifier.weight(1f))
        }
        Text(stringResource(R.string.crossing_line, c.theirs.otherName.ifEmpty { "?" }, gap), color = Color.White,
            style = MoriTypography.body, fontWeight = FontWeight.SemiBold)
        Text(listOfNotNull(c.mine.placeName ?: c.theirs.placeName,
            Day.format(Instant.ofEpochMilli(c.mine.createdAtMillis).atZone(ZoneId.systemDefault())) + " · " +
                Day.format(Instant.ofEpochMilli(c.theirs.capturedAt).atZone(ZoneId.systemDefault()))).joinToString(" · "),
            color = Color(0xB3FFFFFF), style = MoriTypography.caption)
    }
}

@Composable
private fun Photo(image: androidx.compose.ui.graphics.ImageBitmap?, edge: Color, modifier: Modifier) {
    Box(modifier.height(110.dp).clip(RoundedCornerShape(16.dp)).background(edge.copy(alpha = 0.25f))) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
