package com.mori.memorymap.feature.memory

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.animatorScale
import kotlinx.coroutines.delay

internal const val SwipeGuideSurface = "friend-memory-swipe"

/** A fingertip follows the same direction as the pager. Only the pager receives touch input. */
@Composable
internal fun MemorySwipeHand(onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val motion = animatorScale() > 0f
    val finished by rememberUpdatedState(onFinished)
    val travel = remember { Animatable(0f) }
    LaunchedEffect(motion) {
        if (motion) {
            repeat(2) {
                travel.snapTo(0f)
                delay(260)
                travel.animateTo(1f, tween(720, easing = MoriMotion.EmphasizedDecelerate))
                delay(250)
            }
        } else {
            travel.snapTo(.55f)
            delay(2_460)
        }
        finished()
    }
    val ink = MoriColorPrimitives.deepWarm
    Box(modifier.size(61.dp, 103.dp).background(MoriColorPrimitives.cream.copy(alpha = .95f), RoundedCornerShape(20.dp))
        .clearAndSetSemantics {}) {
        Canvas(Modifier.size(61.dp, 103.dp)) {
            val x = 27.dp.toPx()
            val arrow = Offset(x, 13.dp.toPx())
            val stroke = 2.dp.toPx()
            drawLine(ink, arrow, Offset(x - 5.dp.toPx(), 19.dp.toPx()), stroke, StrokeCap.Round)
            drawLine(ink, arrow, Offset(x + 5.dp.toPx(), 19.dp.toPx()), stroke, StrokeCap.Round)
            repeat(5) { dot ->
                drawCircle(ink.copy(alpha = .38f), 1.dp.toPx(), Offset(x, (26 + 6 * dot).dp.toPx()))
            }
            if (motion) {
                val t = travel.value
                drawCircle(ink.copy(alpha = .24f * (1f - t)), (5 + 7 * t).dp.toPx(),
                    Offset(x, (54f - 32f * t).dp.toPx()), style = Stroke(1.dp.toPx()))
            }
        }
        Image(painterResource(R.drawable.published_swipe_hand), null, Modifier.offset(x = 12.dp, y = 54.dp)
            .size(40.dp).graphicsLayer { translationY = (-32f * travel.value).dp.toPx() })
    }
}
