package com.mori.memorymap.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.feature.onboarding.calmBackground
import kotlin.math.sin

private val PhotoColor = Color(0xFFFF8A5C)
private val VideoColor = Color(0xFF9B6BFF)
private val DataColor = Color(0xFF3FB6E8)
private val CacheColor = Color(0xFFFFC23D)
private val OthersColor = Color(0xFF9AA3B5)

/**
 * "Dung lượng" redesigned (owner 2026-12-03: "thể hiện trực quan nhất, kèm hiệu ứng… thêm hiệu ứng khi dọn dẹp"): a donut
 * of what Mori keeps that sweeps in, the total in its middle; the phone's space as one bar (other apps, Mori, free); each
 * kind with its share growing in; clean-up suggestions — clearing the temporary files counts their size down to zero
 * while bubbles rise, then says how much was freed — and tips. Everything plays once and then rests.
 */
@Composable
internal fun StoragePage(state: SettingsUiState, onClear: () -> Unit, close: () -> Unit) {
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().calmBackground()) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                SettingsTopNavigation(stringResource(R.string.settings_storage), close)
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 640.dp).align(Alignment.CenterHorizontally)
                    .navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    val b = state.breakdown
                    val cache = state.cacheBytes ?: 0L
                    val moving = animatorScale() != 0f
                    val sweep = remember { Animatable(if (moving) 0f else 1f) }
                    LaunchedEffect(b != null) { if (b != null) sweep.animateTo(1f, tween(1_100, easing = FastOutSlowInEasing)) }
                    val parts = if (b == null) emptyList() else listOf(
                        Part(R.string.storage_photos, b.photos, PhotoColor, "🖼️"),
                        Part(R.string.storage_videos, b.videos, VideoColor, "🎬"),
                        Part(R.string.storage_data, b.data, DataColor, "🗂️"),
                        Part(R.string.storage_cache, cache, CacheColor, "🧹"))
                    val total = parts.sumOf { it.bytes }.coerceAtLeast(1L)
                    Donut(parts, total, b == null, sweep.value)
                    if (b != null && b.deviceTotal > 0) DeviceBar(b, b.memories + cache, sweep.value)
                    Section(R.string.storage_by_kind) {
                        parts.forEach { part -> KindRow(part, total, sweep.value) }
                    }
                    Section(R.string.storage_cleanup) {
                        CleanupCard(state.cacheBytes, state.freedBytes, onClear)
                    }
                    Section(R.string.storage_tips) {
                        Tip("📸", R.string.storage_tip_photos)
                        Tip("🎞️", R.string.storage_tip_videos)
                        Tip("☁️", R.string.storage_tip_sync)
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

private data class Part(val label: Int, val bytes: Long, val color: Color, val glyph: String)

@Composable
private fun Donut(parts: List<Part>, total: Long, loading: Boolean, sweep: Float) {
    val label = stringResource(R.string.storage_total_label, formatStorage(total))
    Box(Modifier.fillMaxWidth().height(230.dp).clearAndSetSemantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(210.dp)) {
            val stroke = 26.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(OthersColor.copy(alpha = .18f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            var start = -90f
            for (p in parts) {
                val angle = 360f * p.bytes / total * sweep
                if (angle > .5f) drawArc(p.color, start, (angle - 1.5f).coerceAtLeast(.5f), false, Offset(inset, inset), arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round))
                start += 360f * p.bytes / total * sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (loading) "…" else formatStorage((total * sweep).toLong()), color = MoriColorPrimitives.globalText,
                style = MoriTypography.h1.copy(fontWeight = FontWeight.Bold))
            Text(stringResource(R.string.storage_of_mori), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
    }
}

@Composable
private fun DeviceBar(b: StorageBreakdown, mori: Long, sweep: Float) {
    val used = (b.deviceTotal - b.deviceFree).coerceAtLeast(0L)
    val others = (used - mori).coerceAtLeast(0L)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MoriColorPrimitives.surface.copy(alpha = .92f))
        .border(1.dp, MoriColorPrimitives.hairline, RoundedCornerShape(24.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.storage_device), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText,
            style = MoriTypography.title)
        Canvas(Modifier.fillMaxWidth().height(16.dp).clip(CircleShape)) {
            drawRect(Color(0xFF31C76A).copy(alpha = .25f))
            val w = size.width * sweep
            val o = w * others / b.deviceTotal.coerceAtLeast(1L)
            val m = (w * mori / b.deviceTotal.coerceAtLeast(1L)).coerceAtLeast(if (mori > 0) 4.dp.toPx() else 0f)
            drawRect(OthersColor, size = Size(o, size.height))
            drawRect(Brush.horizontalGradient(listOf(PhotoColor, VideoColor), startX = o, endX = o + m), topLeft = Offset(o, 0f), size = Size(m, size.height))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Legend(OthersColor, stringResource(R.string.storage_other_apps))
            Legend(PhotoColor, "Mori")
            Legend(Color(0xFF31C76A), stringResource(R.string.storage_free))
        }
        Text(stringResource(R.string.storage_device_line, formatStorage(b.deviceFree), formatStorage(b.deviceTotal)),
            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(label, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
    }
}

@Composable
private fun Section(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(title).uppercase(), Modifier.padding(start = 6.dp).semantics { heading() },
            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption.copy(fontWeight = FontWeight.SemiBold))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MoriColorPrimitives.surface.copy(alpha = .92f))
            .border(1.dp, MoriColorPrimitives.hairline, RoundedCornerShape(24.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun KindRow(part: Part, total: Long, sweep: Float) {
    val share = part.bytes.toFloat() / total
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).background(part.color.copy(alpha = .16f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
            Text(part.glyph, fontSize = 18.sp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row {
                Text(stringResource(part.label), Modifier.weight(1f), color = MoriColorPrimitives.globalText, style = MoriTypography.body)
                Text(formatStorage(part.bytes), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary.copy(fontFeatureSettings = "tnum"))
            }
            Canvas(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)) {
                drawRect(part.color.copy(alpha = .15f))
                drawRect(part.color, size = Size(size.width * share * sweep, size.height))
            }
        }
    }
}

/** Clearing the temporary files: the size counts down while bubbles rise, then a tick and what was freed. */
@Composable
private fun CleanupCard(cacheBytes: Long?, freedBytes: Long?, onClear: () -> Unit) {
    var cleaning by remember { mutableStateOf(false) }
    val shown = remember { Animatable((cacheBytes ?: 0L).toFloat()) }
    val bubbles = remember { Animatable(1f) }
    LaunchedEffect(cacheBytes, cleaning) {
        if (cleaning && cacheBytes == null) return@LaunchedEffect
        if (cacheBytes != null) {
            if (cleaning) {
                shown.animateTo(cacheBytes.toFloat(), tween(900, easing = FastOutSlowInEasing))
                cleaning = false
            } else shown.snapTo(cacheBytes.toFloat())
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(44.dp).background(CacheColor.copy(alpha = .18f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Text("🧹", fontSize = 20.sp)
            }
            Canvas(Modifier.size(52.dp).clearAndSetSemantics { }) {
                val p = bubbles.value
                if (p < 1f) for (i in 0 until 7) {
                    val x = size.width * (.2f + (i * .13f) % .7f) + sin(p * 6f + i) * 4.dp.toPx()
                    val y = size.height * (1f - p * (1.2f + (i % 3) * .3f))
                    drawCircle(CacheColor.copy(alpha = (1f - p) * .8f), (2.5f + i % 3).dp.toPx(), Offset(x, y))
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.settings_storage_cache), color = MoriColorPrimitives.globalText, style = MoriTypography.body)
            AnimatedContent(freedBytes != null && !cleaning && (cacheBytes ?: 0L) == 0L,
                transitionSpec = { (fadeIn(tween(220)) + scaleIn(spring(dampingRatio = .6f), initialScale = .9f)).togetherWith(fadeOut(tween(120))) },
                label = "cleanState") { done ->
                Text(if (done) stringResource(R.string.storage_freed, formatStorage(freedBytes ?: 0L))
                    else formatStorage(shown.value.toLong()), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = if (done) Color(0xFF2E9E5B) else MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary.copy(fontFeatureSettings = "tnum", fontWeight = if (done) FontWeight.SemiBold else FontWeight.Normal))
            }
        }
        val enabled = !cleaning && (cacheBytes ?: 0L) > 0L
        val press = remember { MutableInteractionSource() }
        val dim by animateFloatAsState(if (enabled) 1f else .45f, tween(200), label = "cleanDim")
        Text(stringResource(R.string.storage_clean), Modifier.moriPress(press).clip(CircleShape)
            .background(Brush.linearGradient(listOf(CacheColor, Color(0xFFFF8A5C))), alpha = dim)
            .clickable(press, indication = null, enabled = enabled, role = Role.Button) {
                cleaning = true
                onClear()
            }.padding(horizontal = 16.dp, vertical = 9.dp), color = Color.White, style = MoriTypography.button)
        LaunchedEffect(cleaning) { if (cleaning) { bubbles.snapTo(0f); bubbles.animateTo(1f, tween(1_200, easing = LinearEasing)) } }
    }
    Text(stringResource(R.string.settings_storage_explain), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
}

@Composable
private fun Tip(glyph: String, text: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Text(glyph, fontSize = 18.sp)
        Text(stringResource(text), Modifier.weight(1f), color = MoriColorPrimitives.globalText, style = MoriTypography.secondary,
            textAlign = TextAlign.Start)
    }
}
