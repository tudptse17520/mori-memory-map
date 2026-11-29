package com.mori.memorymap.feature.map

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
private val SwatchPainter = Dispatchers.Default.limitedParallelism(1)
private const val SWATCH_DELAY_MILLIS = 380L

private val Gold = Brush.linearGradient(listOf(Color(0xFFFFE7A3), Color(0xFFE8B04A), Color(0xFFFFF4CF), Color(0xFFC98B2A)))

/**
 * "Bản đồ nghệ thuật" picker (Mori+): a sheet rising over the map with a large card per style, each a miniature map
 * painted in that style. Choosing one repaints the real map behind, revealed in a circle from the card itself
 * ([onChoose] gets the card's centre as a fraction of the screen), while the card lifts, a gold light runs round its
 * edge and the description slides in.
 */
@Composable
internal fun MapArtSheet(current: MapArt, bottomClearance: Dp, onChoose: (MapArt, Offset) -> Unit, onClose: () -> Unit) {
    val moving = animatorScale() != 0f
    val rise = remember { Animatable(if (moving) 1f else 0f) }
    LaunchedEffect(Unit) { rise.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 380f)) }
    val view = LocalView.current
    val tint by animateColorAsState(current.swatch[1], tween(600), label = "artSheetTint")
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = onClose)) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = bottomClearance)
            .graphicsLayer { translationY = rise.value * 320.dp.toPx(); alpha = 1f - rise.value * 0.6f }
            .clip(RoundedCornerShape(30.dp))
            .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.22f), MoriColorPrimitives.surface.copy(alpha = 0.98f)),
                endY = 420f))
            .background(MoriColorPrimitives.surface.copy(alpha = 0.9f))
            .clickable(remember { MutableInteractionSource() }, null) { }.padding(top = 18.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.art_title), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText,
                    style = MoriTypography.title)
                val status = com.mori.memorymap.feature.plus.MoriPlusStatus.of(androidx.compose.ui.platform.LocalContext.current)
                val plus by status.active.collectAsState()
                if (plus) com.mori.memorymap.designsystem.MoriPlusBadge(celebrate = true)
                else Text("Mori+", Modifier.clip(CircleShape).background(Gold).padding(horizontal = 8.dp, vertical = 2.dp),
                    color = Color(0xFF4A2C00), style = MoriTypography.caption, fontWeight = FontWeight.Bold)
            }

            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MapArt.entries.forEach { art ->
                    ArtCard(art, art == current) { origin ->
                        if (art != current) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        onChoose(art, origin)
                    }
                }
            }
            AnimatedContent(current, Modifier.padding(horizontal = 20.dp), transitionSpec = {
                (fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 3 }) togetherWith fadeOut(tween(160))
            }, label = "artDescription") { art ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(art.label), color = MoriColorPrimitives.globalText, style = MoriTypography.body,
                        fontWeight = FontWeight.SemiBold)
                    Text(stringResource(art.description), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                }
            }
            // "Tự tạo": presets, sliders, background and texture, live on the map (owner 2026-11-17).
            if (current == MapArt.Custom) CustomArtEditor()
        }
    }
}

@Composable
private fun ArtCard(art: MapArt, selected: Boolean, onClick: (Offset) -> Unit) {
    val density = LocalDensity.current
    val view = LocalView.current
    // Painted one card at a time on one background thread, once the sheet has risen: no burst of work under its motion.
    val swatch by produceState<ImageBitmap?>(null, art) {
        delay(SWATCH_DELAY_MILLIS)
        val w = with(density) { 104.dp.roundToPx() }
        val h = with(density) { 132.dp.roundToPx() }
        value = withContext(SwatchPainter) { paintArtSwatch(art, w, h) }
    }
    val appear by animateFloatAsState(if (swatch != null) 1f else 0f, tween(260), label = "artSwatch")
    val lift by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 520f), label = "artLift")
    val shine = remember { Animatable(1f) }
    LaunchedEffect(selected) { if (selected) { shine.snapTo(0f); shine.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) } }
    val centre = remember { floatArrayOf(0.5f, 0.85f) }
    Box(Modifier.size(104.dp, 132.dp)
        .onGloballyPositioned {
            val b = it.boundsInRoot()
            centre[0] = b.center.x / view.width.coerceAtLeast(1); centre[1] = b.center.y / view.height.coerceAtLeast(1)
        }
        .graphicsLayer {
            val s = 1f + 0.06f * lift
            scaleX = s; scaleY = s; translationY = -8.dp.toPx() * lift
            shadowElevation = 2.dp.toPx() + 10.dp.toPx() * lift; shape = RoundedCornerShape(20.dp); clip = true
        }
        .selectable(selected, role = Role.RadioButton) { onClick(Offset(centre[0], centre[1])) }
        .drawWithContent {
            drawContent()
            val r = CornerRadius(20.dp.toPx())
            if (selected) {
                drawRoundRect(Gold, cornerRadius = r, style = Stroke(3.dp.toPx()))
                // One pass of light around the edge when chosen.
                val t = shine.value
                if (t < 1f) {
                    val x = -size.width + t * size.width * 3
                    drawRoundRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.9f), Color.Transparent),
                        Offset(x, 0f), Offset(x + size.width * 0.6f, size.height)), cornerRadius = r, style = Stroke(3.5.dp.toPx()))
                }
            } else drawRoundRect(Color(0x26000000), cornerRadius = r, style = Stroke(1.dp.toPx()))
        }) {
        val image = swatch
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(art.swatch)))
        if (image != null) Image(image, null, Modifier.fillMaxSize().graphicsLayer { alpha = appear }, contentScale = ContentScale.Crop)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
            .padding(start = 8.dp, end = 8.dp, top = 18.dp, bottom = 8.dp)) {
            Text(stringResource(art.label), color = Color.White, style = MoriTypography.caption, fontWeight = FontWeight.SemiBold,
                maxLines = 2)
        }
        if (selected) {
            val pop = remember { Animatable(0f) }
            LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 700f)) }
            Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(22.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .clip(CircleShape).background(Gold), contentAlignment = Alignment.Center) {
                Text("✓", color = Color(0xFF4A2C00), style = MoriTypography.caption, fontWeight = FontWeight.Black)
            }
        }
    }
}
