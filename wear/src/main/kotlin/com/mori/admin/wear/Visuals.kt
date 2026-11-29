package com.mori.admin.wear

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The Mori+ gold logo as a coin with a soft glow that settles in with a spring the first time it is shown. */
@Composable
fun MoriPlusCoin(size: Dp, modifier: Modifier = Modifier, entrance: Boolean = true) {
    val grow = remember { Animatable(if (entrance) 0.6f else 1f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
    Box(
        modifier
            .size(size)
            .scale(grow.value)
            .drawBehind {
                drawCircle(
                    Brush.radialGradient(listOf(Gold.main.copy(alpha = 0.45f), Color.Transparent), radius = this.size.minDimension * 0.75f),
                    radius = this.size.minDimension * 0.75f,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.mori_plus_logo),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(CircleShape),
        )
    }
}

/**
 * The goal ring: a dim track and a gold sweep that draws itself to [fraction]. Drawn once per change, nothing runs
 * while it is still.
 */
@Composable
fun GoalRing(fraction: Float, modifier: Modifier = Modifier, stroke: Dp = 10.dp, content: @Composable () -> Unit) {
    val shown by animateFloatAsState(fraction, tween(1200, easing = FastOutSlowInEasing), label = "goal")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val w = stroke.toPx()
            val inset = w / 2
            val arcSize = Size(size.width - w, size.height - w)
            drawArc(Ocean.track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(w))
            rotate(-90f) {
                drawArc(
                    Brush.sweepGradient(listOf(Ocean.teal, Ocean.sapphire, Ocean.teal)),
                    0f, 360f * shown, false, Offset(inset, inset), arcSize, style = Stroke(w, cap = StrokeCap.Round),
                )
            }
        }
        content()
    }
}

/** The last days as a soft gold line with its area, drawn left to right once. */
@Composable
fun Sparkline(values: List<Int>, modifier: Modifier = Modifier) {
    val reveal = remember(values) { Animatable(0f) }
    LaunchedEffect(values) { reveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val min = values.min().toFloat()
        val span = (values.max() - min).coerceAtLeast(1f)
        val step = size.width / (values.size - 1)
        fun y(v: Int) = size.height - 4.dp.toPx() - (v - min) / span * (size.height - 10.dp.toPx())
        val line = Path().apply {
            values.forEachIndexed { i, v -> if (i == 0) moveTo(0f, y(v)) else lineTo(i * step, y(v)) }
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        val visible = size.width * reveal.value
        drawContext.canvas.save()
        drawContext.canvas.clipRect(0f, 0f, visible, size.height)
        drawPath(area, Brush.verticalGradient(listOf(Ocean.sapphire.copy(alpha = 0.35f), Color.Transparent)))
        drawPath(line, Ocean.sapphire, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        drawContext.canvas.restore()
        val last = values.last()
        if (reveal.value > 0.98f) drawCircle(Ocean.ink, 3.5.dp.toPx(), Offset(size.width - 1.dp.toPx(), y(last)))
    }
}

/** A coloured dot for a service state. */
fun stateColor(state: String): Color = when (state) {
    "ok" -> Ocean.good
    "warn" -> Ocean.warn
    else -> Ocean.bad
}
