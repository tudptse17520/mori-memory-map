package com.mori.memorymap.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The Mori+ colours: warm onyx and bronze under polished gold (the gold edition of the icon). */
object MoriPlusColours {
    val Night = Color(0xFF16110A)
    val Violet = Color(0xFF3E2C12)
    val GoldLight = Color(0xFFFFF1C9)
    val Gold = Color(0xFFF2C14E)
    val GoldDeep = Color(0xFFB8862B)
    val goldText = Brush.verticalGradient(listOf(Color(0xFFFFF6DA), Color(0xFFF7CF6A), Color(0xFFD99B2B)))
    val goldRim = Brush.linearGradient(listOf(Color(0xFFFFF1C9), Color(0xFFE0A93B), Color(0xFFFFE7A3), Color(0xFFB8862B)))
    val night = Brush.linearGradient(listOf(Color(0xFF1E170C), Color(0xFF3E2C12), Color(0xFF1E170C)))
}

/** The art-map pill's gold (MapArtSheet, before the upgrade): the badge uses it exactly. */
val MoriPlusPillGold = Brush.linearGradient(listOf(Color(0xFFFFE7A3), Color(0xFFE8B04A), Color(0xFFFFF4CF), Color(0xFFC98B2A)))

/**
 * The Mori+ badge (owner request 2026-11-13): exactly the "Mori+" pill of the art-map picker (gold, dark-amber bold
 * caption). With [celebrate] it arrives once like a medal: it pops in with a spring and a small turn, a gold halo rings
 * out, eight stars burst from it and fade, and a light sweeps across; then it rests (no frame is drawn after that).
 * With system animations off it is simply there.
 */
@Composable
fun MoriPlusBadge(modifier: Modifier = Modifier, celebrate: Boolean = false, description: String = "Mori+") {
    val moving = celebrate && animatorScale() != 0f
    val pop = remember { Animatable(if (moving) 0f else 1f) }
    val burst = remember { Animatable(if (moving) 0f else 1f) }
    val sweep = remember { Animatable(if (moving) 0f else 1f) }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        delay(MoriEntrance.FIRST_MILLIS.toLong() + 220)
        coroutineScope {
            launch { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 260f)) }
            launch { delay(120); burst.animateTo(1f, tween(1_100, easing = LinearEasing)) }
            launch { delay(520); sweep.animateTo(1f, tween(700, easing = LinearEasing)) }
        }
    }
    Text("Mori+", modifier.clearAndSetSemantics { contentDescription = description }
        // The burst and halo reach past the pill; drawn behind it, in the draw phase only.
        .drawBehind {
            val b = burst.value
            if (b > 0f && b < 1f) drawBurst(b, 9.dp.toPx())
        }
        .graphicsLayer {
            val p = pop.value
            alpha = p.coerceIn(0f, 1f)
            val sc = 0.35f + 0.65f * p
            scaleX = sc; scaleY = sc
            rotationZ = (1f - p) * -10f
        }
        .clip(CircleShape).background(MoriPlusPillGold)
        .drawWithContent {
            drawContent()
            val t = sweep.value
            if (t > 0f && t < 1f) {
                val band = size.width * 0.35f
                val x = -band + (size.width + band * 2) * t
                drawRect(Brush.linearGradient(listOf(Color.Transparent, Color(0xB3FFFFFF), Color.Transparent),
                    start = Offset(x - band, 0f), end = Offset(x + band, size.height)))
            }
        }
        .padding(horizontal = 8.dp, vertical = 2.dp),
        color = Color(0xFF4A2C00), style = MoriTypography.caption, fontWeight = FontWeight.Bold)
}

/** Places whose badge already arrived in this run of the app: the first screen celebrates once per opening. */
object PlusBadgeMoments {
    private val played = java.util.Collections.synchronizedSet(HashSet<String>())

    /** True the first time [place] asks in this run. */
    fun first(place: String): Boolean = played.add(place)
}

/** A four-point star (the Mori+ sparkle). */
fun DrawScope.drawStar(c: Offset, r: Float, colour: Color, turn: Float = 0f) {
    val path = Path()
    for (k in 0 until 8) {
        val a = (PI / 4 * k - PI / 2).toFloat() + turn
        val rr = if (k % 2 == 0) r else r * 0.22f
        val p = Offset(c.x + cos(a) * rr, c.y + sin(a) * rr)
        if (k == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    drawPath(path, colour)
}

/** The arrival: a gold halo ringing out and eight stars flying from the badge's middle, turning and fading. [b] 0…1. */
private fun DrawScope.drawBurst(b: Float, star: Float) {
    val c = center
    val fade = 1f - b
    val reach = size.width * 0.5f + star * 4f
    drawRoundRect(MoriPlusColours.Gold.copy(alpha = 0.55f * fade), Offset(-b * star * 3f, -b * star * 2f),
        androidx.compose.ui.geometry.Size(size.width + b * star * 6f, size.height + b * star * 4f),
        CornerRadius(size.height), style = Stroke(2.dp.toPx() * fade + 0.5f))
    for (k in 0 until 8) {
        val a = (PI * 2 * k / 8 + 0.3).toFloat()
        val d = reach * (0.35f + 0.65f * b) * if (k % 2 == 0) 1f else 0.72f
        val p = Offset(c.x + cos(a) * d, c.y + sin(a) * d * 0.62f)
        rotate(b * 160f, p) { drawStar(p, star * (0.55f + 0.45f * fade) * if (k % 2 == 0) 1f else 0.7f, MoriPlusColours.GoldLight.copy(alpha = fade)) }
    }
}
