package com.mori.memorymap.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * A playful switch (owner 2026-12-03, "Tên địa điểm" in Settings): the track warms from grey into an orange–pink gradient,
 * the knob springs across with a little stretch and bounce, its pin [glyph] pops, and turning it on sends a short burst of
 * sparks from the knob. Everything plays once per change and then rests. Decorative only: the row carries the semantics.
 */
@Composable
fun MoriFunSwitch(checked: Boolean, modifier: Modifier = Modifier, glyph: String = "📍") {
    val moving = animatorScale() != 0f
    val knob = remember { Animatable(if (checked) 1f else 0f) }
    val stretch = remember { Animatable(1f) }
    val pop = remember { Animatable(if (checked) 1f else .75f) }
    val burst = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(checked) {
        if (first || !moving) {
            first = false
            knob.snapTo(if (checked) 1f else 0f); pop.snapTo(if (checked) 1f else .75f)
            return@LaunchedEffect
        }
        launch { stretch.snapTo(1.35f); stretch.animateTo(1f, spring(dampingRatio = .45f, stiffness = 520f)) }
        launch { pop.snapTo(.55f); pop.animateTo(if (checked) 1f else .75f, spring(dampingRatio = .4f, stiffness = 420f)) }
        if (checked) launch { burst.snapTo(0f); burst.animateTo(1f, tween(620)) }
        knob.animateTo(if (checked) 1f else 0f, spring(dampingRatio = .58f, stiffness = 420f))
    }
    val trackOff = MoriColorPrimitives.globalSecondaryText.copy(alpha = .28f)
    val glow by animateColorAsState(if (checked) MoriColorPrimitives.pink.copy(alpha = .35f) else Color.Transparent, tween(300), label = "switchGlow")
    Box(modifier.size(58.dp, 34.dp).clearAndSetSemantics { }) {
        // Track: grey underneath, the gradient fading in with the knob's travel; a soft glow when on.
        Canvas(Modifier.matchParentSizeCompat()) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(glow, topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()),
                size = size.copy(width = size.width + 6.dp.toPx(), height = size.height + 6.dp.toPx()), cornerRadius = CornerRadius(size.height))
            drawRoundRect(trackOff, cornerRadius = r)
            drawRoundRect(Brush.horizontalGradient(listOf(MoriColorPrimitives.orange, MoriColorPrimitives.pink)), cornerRadius = r, alpha = knob.value.coerceIn(0f, 1f))
            // Sparks from the knob's resting place when it turns on.
            val b = burst.value
            if (b < 1f) {
                val c = Offset(size.width - size.height / 2, size.height / 2)
                for (i in 0 until 8) {
                    val a = i * 0.785f
                    val d = size.height * (.45f + .75f * b)
                    drawCircle(Color.White.copy(alpha = (1f - b) * .9f), radius = 2.4.dp.toPx() * (1f - b * .6f),
                        center = Offset(c.x + cos(a) * d, c.y + sin(a) * d))
                }
            }
        }
        Box(Modifier.align(Alignment.CenterStart).offset(x = 3.dp)
            .graphicsLayer {
                translationX = knob.value * 24.dp.toPx()
                scaleX = stretch.value; scaleY = 1f - (stretch.value - 1f) * .45f
                transformOrigin = TransformOrigin(if (checked) 0f else 1f, .5f)
            }
            .size(28.dp).shadow(4.dp, CircleShape).clip(CircleShape).drawBehind { drawCircle(Color.White) },
            contentAlignment = Alignment.Center) {
            Text(glyph, Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = .45f + .55f * knob.value }, fontSize = 14.sp)
        }
    }
}

private fun Modifier.matchParentSizeCompat(): Modifier = this.then(Modifier.size(58.dp, 34.dp))
