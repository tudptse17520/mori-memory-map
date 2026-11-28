package com.mori.memorymap.feature.capture

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.animatorScale

private const val CameraRevealMillis = 380

/** True on entry from another screen, except when returning from a photo preview. */
val LocalCameraOpening = staticCompositionLocalOf { false }

/** A focus ring appears over the new Camera page. The outgoing page is never sampled as a backdrop. */
@Composable
internal fun CameraOpening(play: Boolean, onOpened: () -> Unit, content: @Composable () -> Unit) {
    val run = play && animatorScale() != 0f
    val progress = remember { Animatable(if (run) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) {
            withFrameNanos { }
            progress.animateTo(1f, tween(CameraRevealMillis, easing = MoriMotion.EmphasizedDecelerate))
        }
        // CameraX starts after the opening so camera initialization cannot stall the animation.
        onOpened()
    }
    Box(Modifier.fillMaxSize().background(MoriColorPrimitives.surface)) {
        content()
        if (run) {
            val highlight = MoriColorPrimitives.warm
            val glint = MoriColorPrimitives.gold
            Canvas(Modifier.matchParentSize()) {
                val t = progress.value
                if (t >= 1f) return@Canvas
                val origin = Offset(center.x, size.height * .38f)
                val alpha = (1f - t) * (t * 7f).coerceAtMost(1f)
                val radius = (22f + 42f * t).dp.toPx()
                drawCircle(Brush.sweepGradient(listOf(highlight, glint, highlight), origin), radius, origin,
                    alpha = alpha, style = Stroke(2.dp.toPx()))
                val reach = (46f - 14f * t).dp.toPx()
                val arm = 11.dp.toPx()
                for (x in listOf(-1, 1)) for (y in listOf(-1, 1)) {
                    val tip = origin + Offset(reach * x, reach * y)
                    drawLine(glint, tip, tip - Offset(arm * x, 0f), 2.dp.toPx(), cap = StrokeCap.Round, alpha = alpha)
                    drawLine(glint, tip, tip - Offset(0f, arm * y), 2.dp.toPx(), cap = StrokeCap.Round, alpha = alpha)
                }
            }
        }
    }
}
