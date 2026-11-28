package com.mori.memorymap.feature.capture

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.mori.memorymap.designsystem.MoriPalette
import com.mori.memorymap.designsystem.animatorScale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun studioStyle(): StudioStyle? {
    if (!com.mori.memorymap.feature.plus.rememberPlusOn()) return null
    val control = com.mori.memorymap.feature.control.AppControlStore.state.collectAsState().value
    if (!control.enabled(com.mori.memorymap.feature.plus.PlusDestination.CameraStudio)) return null
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = remember(context) { CameraStudioStore.of(context) }
    return store.style.collectStudioStyle()
}

@Composable
private fun kotlinx.coroutines.flow.StateFlow<StudioStyle>.collectStudioStyle(): StudioStyle? =
    collectAsState().value.takeIf { it.enabled }

@Composable
internal fun studioPhase(style: StudioStyle?, visible: Boolean = true): State<Float> {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (style == null || !style.moving || !visible || !lifecycle.isAtLeast(Lifecycle.State.RESUMED) || animatorScale() == 0f ||
        (style.backdrop == StudioBackdrop.Still && style.frame != StudioFrame.Halo &&
            style.ornament == StudioOrnament.None && style.particles == StudioOrnament.None)) {
        return remember { mutableFloatStateOf(0f) }
    }
    return rememberInfiniteTransition(label = "camera atmosphere").animateFloat(0f, 1f,
        infiniteRepeatable(tween(28000 - style.speed * 200, easing = LinearEasing), RepeatMode.Restart),
        label = "camera scene phase")
}

@Composable
internal fun StudioBackdropArt(style: StudioStyle, phase: State<Float>, modifier: Modifier = Modifier, preview: Boolean = false) {
    val dark = MoriPalette.dark || preview
    val fill = remember(dark, preview, style.top, style.bottom) {
        val base = if (dark) Color(0xFF141521) else Color(0xFFF5F5FC)
        val amount = if (preview) .81f else if (dark) .54f else .27f
        val first = lerp(base, Color(style.top), amount)
        val last = lerp(base, Color(style.bottom), amount)
        Brush.verticalGradient(listOf(first, lerp(first, last, .43f), last))
    }
    Canvas(modifier.graphicsLayer()) {
        val moves = style.backdrop != StudioBackdrop.Still || style.particles != StudioOrnament.None
        val progress = if (moves) phase.value else 0f
        val t = progress * (2 * PI).toFloat()
        drawRect(fill)
        if (style.backdrop != StudioBackdrop.Still) {
            val strength = style.intensity / 100f
            when (style.backdrop) {
                StudioBackdrop.Aurora -> {
                    val center = Offset(size.width * (.42f + .30f * sin(t)), size.height * (.3f + .14f * cos(t)))
                    drawCircle(Brush.radialGradient(listOf(Color(style.top).copy(alpha = .26f + .20f * strength),
                        Color.Transparent), center, size.maxDimension * .62f), size.maxDimension * .62f, center)
                    val second = Offset(size.width * (.72f + .24f * cos(t)), size.height * .8f)
                    drawCircle(Brush.radialGradient(listOf(Color(style.bottom).copy(alpha = .35f),
                        Color.Transparent), second, size.maxDimension * .55f), size.maxDimension * .55f, second)
                }
                StudioBackdrop.Silk -> {
                    repeat(3) { band ->
                        val y = size.height * (.25f + .25f * band)
                        val lift = size.height * .18f * cos(t + band)
                        val wave = Path().apply {
                            moveTo(-10f, y - lift)
                            cubicTo(size.width * .32f, y + lift, size.width * .65f, y - lift, size.width + 10f, y + lift / 2f)
                        }
                        drawPath(wave, Brush.horizontalGradient(listOf(Color(style.top).copy(alpha = .13f),
                            Color(style.accent).copy(alpha = .21f + strength * .08f), Color(style.bottom).copy(alpha = .16f))),
                            style = Stroke(size.height * .21f, cap = StrokeCap.Round))
                    }
                }
                StudioBackdrop.Ripples -> {
                    val origin = Offset(size.width * (.47f + .2f * cos(t)), size.height * .45f)
                    repeat(7) { ring ->
                        val fraction = (ring / 7f + progress) % 1f
                        drawCircle(Color(style.accent).copy(alpha = .20f * (1 - fraction)),
                            radius = fraction * size.maxDimension * .9f, center = origin, style = Stroke((1.4f + strength).dp.toPx()))
                    }
                    val glow = size.maxDimension * .5f
                    drawCircle(Brush.radialGradient(listOf(Color(style.bottom).copy(alpha = .2f), Color.Transparent), origin, glow),
                        glow, origin)
                }
                StudioBackdrop.Still -> Unit
            }
        }
        if (style.particles != StudioOrnament.None) {
            val count = 8 + style.intensity / 7
            for (index in 0 until count) {
                val seed = ((index * 37 + 17) % 97) / 97f
                val position = (seed + progress) % 1f
                val lane = ((index * 61 + 29) % 101) / 101f
                val x = size.width * (.025f + .95f * lane) + size.width * .025f * sin(t + index)
                val y = size.height * (if (style.particles == StudioOrnament.Bubbles || style.particles == StudioOrnament.Fireflies)
                    1f - position else position)
                val opacity = sin(PI.toFloat() * position) * (.16f + style.intensity / 250f)
                drawMotif(style.particles, Offset(x, y), (2.2f + seed * 4.8f).dp.toPx(),
                    Color(style.accent).copy(alpha = opacity.coerceIn(0f, 1f)), (t * 36 + index * 21))
            }
        }
    }
}

@Composable
internal fun StudioFrameArt(style: StudioStyle, phase: State<Float>, modifier: Modifier = Modifier) {
    val line = Color(style.accent)
    val gradient = remember(style.accent, style.top, style.bottom) {
        Brush.sweepGradient(listOf(line, Color(style.bottom), Color(style.top), line))
    }
    Canvas(modifier.graphicsLayer()) {
        val moves = style.frame == StudioFrame.Halo || style.ornament != StudioOrnament.None
        val t = if (moves) phase.value * (2 * PI).toFloat() else 0f
        val edge = 3.dp.toPx()
        val w = size.width
        val h = size.height
        if (w < edge * 8 || h < edge * 8) return@Canvas
        val round = CornerRadius(minOf(25.dp.toPx(), w / 6, h / 6))
        val stroke = Stroke(2.2.dp.toPx())
        val bounds = Size(w - edge * 2, h - edge * 2)
        when (style.frame) {
            StudioFrame.Silk -> drawRoundRect(gradient, Offset(edge, edge), bounds, round, style = stroke)
            StudioFrame.Halo -> {
                drawRoundRect(line.copy(alpha = .24f + .10f * sin(t)), Offset(edge, edge), bounds, round,
                    style = Stroke(6.dp.toPx()))
                drawRoundRect(gradient, Offset(edge, edge), bounds, round, style = Stroke(1.7.dp.toPx()))
            }
            StudioFrame.Corners -> for (sx in listOf(-1, 1)) for (sy in listOf(-1, 1)) {
                val x = if (sx < 0) w - edge * 2 else edge * 2
                val y = if (sy < 0) h - edge * 2 else edge * 2
                val len = minOf(22.dp.toPx(), w * .13f, h * .13f)
                val r = len * .32f
                val path = Path().apply {
                    moveTo(x, y + sy * len)
                    lineTo(x, y + sy * r)
                    quadraticTo(x, y, x + sx * r, y)
                    lineTo(x + sx * len, y)
                }
                drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
            StudioFrame.Film -> {
                drawRoundRect(Color(0xD91D1822), Offset(edge, edge), bounds, round, style = Stroke(4.dp.toPx()))
                for (slot in 1..12) {
                    val y = h * (.10f + slot * .8f / 13)
                    for (x in listOf(edge * 1.4f, w - edge * 2.8f)) {
                        drawRoundRect(line.copy(alpha = .80f), Offset(x, y), Size(edge * 1.4f, edge * 1.15f),
                            CornerRadius(edge * .35f))
                    }
                }
            }
            StudioFrame.None -> Unit
        }
        if (style.ornament != StudioOrnament.None) {
            val anchors = when (style.placement) {
                StudioPlacement.Corners -> listOf(.12f to .04f, .89f to .96f)
                StudioPlacement.Sides -> listOf(.035f to .38f, .965f to .63f)
                StudioPlacement.Bottom -> listOf(.17f to .96f, .84f to .96f)
            }
            for ((index, point) in anchors.withIndex()) {
                val center = Offset(w * point.first, h * point.second + sin(t + index * PI.toFloat()) * 2.dp.toPx())
                for (petal in 0..2) {
                    val position = center + Offset((petal - 1) * 9.dp.toPx(), (petal % 2) * 4.dp.toPx())
                    drawMotif(style.ornament, position, (5f + style.intensity / 28f - petal).dp.toPx(),
                        line, 30f * petal + 15f * sin(t))
                }
            }
        }
    }
}

private fun DrawScope.drawMotif(type: StudioOrnament, center: Offset, radius: Float, color: Color, tilt: Float) {
    val x = center.x
    val y = center.y
    rotate(tilt, center) {
        when (type) {
            StudioOrnament.Petals, StudioOrnament.Leaves -> {
                val petal = Path().apply {
                    moveTo(x - radius, y + radius * .46f)
                    cubicTo(x - radius, y - radius, x + radius * .2f, y - radius, x + radius, y - radius * .64f)
                    cubicTo(x + radius * .88f, y + radius, x, y + radius, x - radius, y + radius * .46f)
                }
                drawPath(petal, color)
                if (type == StudioOrnament.Leaves) drawLine(Color.White.copy(alpha = color.alpha * .64f),
                    Offset(x - radius * .75f, y + radius * .3f), Offset(x + radius * .82f, y - radius * .58f),
                    radius * .15f, StrokeCap.Round)
            }
            StudioOrnament.Stars -> {
                val rays = Path().apply {
                    moveTo(x, y - radius)
                    lineTo(x + radius * .25f, y - radius * .25f)
                    lineTo(x + radius, y)
                    lineTo(x + radius * .25f, y + radius * .25f)
                    lineTo(x, y + radius)
                    lineTo(x - radius * .25f, y + radius * .25f)
                    lineTo(x - radius, y)
                    lineTo(x - radius * .25f, y - radius * .25f)
                    close()
                }
                drawPath(rays, color)
            }
            StudioOrnament.Bubbles -> {
                drawCircle(color, radius, center, style = Stroke(radius * .19f))
                drawCircle(color, radius * .19f, center - Offset(radius * .35f, radius * .35f))
            }
            StudioOrnament.Fireflies -> {
                drawCircle(color.copy(alpha = color.alpha * .37f), radius * 1.3f, center)
                drawCircle(color, radius * .47f, center)
            }
            StudioOrnament.Rain -> drawLine(color, Offset(x + radius * .19f, y - radius),
                Offset(x - radius * .19f, y + radius), radius * .24f, StrokeCap.Round)
            StudioOrnament.Snow -> for (angle in listOf(0f, 60f, 120f)) rotate(angle, center) {
                drawLine(color, Offset(x - radius, y), Offset(x + radius, y), radius * .18f, StrokeCap.Round)
            }
            StudioOrnament.None -> Unit
        }
    }
}

@Composable
internal fun StudioIconArt(style: StudioStyle, modifier: Modifier) {
    if (style.icon == StudioIcon.Camera || style.icon == StudioIcon.Spark) {
        androidx.compose.foundation.layout.Box(modifier) {
            androidx.compose.foundation.Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(
                com.mori.memorymap.designsystem.MoriIcons.Camera), null,
                Modifier.matchParentSize(), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White))
            if (style.icon == StudioIcon.Spark) Canvas(Modifier.matchParentSize()) {
                val point = Offset(size.width * .86f, size.height * .16f)
                drawMotif(StudioOrnament.Stars, point, size.minDimension * .13f, Color.White, 0f)
            }
        }
        return
    }
    Canvas(modifier) {
        val unit = size.minDimension / 24
        val white = Color.White
        when (style.icon) {
            StudioIcon.Lens -> {
                drawCircle(white, unit * 10, style = Stroke(unit * 1.55f))
                for (angle in 0..5) rotate(angle * 60f, center) {
                    drawLine(white, Offset(center.x, center.y - unit * 9f),
                        Offset(center.x + unit * 6.3f, center.y + unit * 3.7f), unit * 1.3f, StrokeCap.Round)
                }
            }
            StudioIcon.Spark -> Unit
            StudioIcon.Instant -> {
                drawRoundRect(white, Offset(unit * 3, unit * 2), Size(unit * 18, unit * 20), CornerRadius(unit * 3),
                    style = Stroke(unit * 1.6f))
                drawCircle(white, unit * 4, Offset(unit * 12, unit * 10), style = Stroke(unit * 1.4f))
                drawLine(white, Offset(unit * 8, unit * 17), Offset(unit * 16, unit * 17), unit * 1.5f, StrokeCap.Round)
            }
            StudioIcon.Camera -> Unit
        }
    }
}
