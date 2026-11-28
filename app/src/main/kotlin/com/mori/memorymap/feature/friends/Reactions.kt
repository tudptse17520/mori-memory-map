package com.mori.memorymap.feature.friends

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import kotlin.math.sin

/**
 * The reactions one picks with a tap (owner request 2026-11-12: "all the reactions of today's social networks, and new
 * ones"): the classics, then three of Mori's own that each move in their own way (🫶 thương, ✨ kỷ niệm, 📍 muốn tới
 * đây). "+" opens every emoji there is.
 */
internal val QuickReactions = listOf("❤️", "😂", "😮", "😢", "😡", "👍", "🔥", "🥹", "🫶", "✨", "📍")

/** Mori's own reactions: how each one flies when chosen. */
internal enum class BurstStyle { Float, Hearts, Sparkle, Pin }

internal fun burstStyleOf(emoji: String): BurstStyle = when (emoji) {
    "🫶", "❤️" -> BurstStyle.Hearts
    "✨" -> BurstStyle.Sparkle
    "📍" -> BurstStyle.Pin
    else -> BurstStyle.Float
}

/** Particle [index] of a burst [t] seconds in, in a [w] × [h] box from the bottom centre. Null when gone. Pure. */
internal fun burstParticle(style: BurstStyle, index: Int, t: Float, w: Float, h: Float): Triple<Offset, Float, Float>? {
    val start = index * 0.06f
    val life = 1.5f
    val p = (t - start) / life
    if (p < 0f || p > 1f) return null
    val lane = ((index * 0.618034f) % 1f) - 0.5f
    return when (style) {
        BurstStyle.Pin -> {
            // Pins fall from above and land with a bounce in a row.
            val x = w / 2f + lane * w * 0.8f
            val fall = (p / 0.45f).coerceAtMost(1f)
            val bounce = if (p > 0.45f) sin((p - 0.45f) / 0.55f * 3.14f * 2f) * (1f - p) * 24f else 0f
            Triple(Offset(x, h * 0.15f + fall * h * 0.55f - bounce), 1f, if (p > 0.8f) (1f - p) / 0.2f else 1f)
        }
        BurstStyle.Sparkle -> {
            // Sparkles burst out in a ring and twinkle away.
            val angle = index * 2.39996f
            val r = p * minOf(w, h) * 0.45f
            Triple(Offset(w / 2f + kotlin.math.cos(angle) * r, h * 0.6f + sin(angle) * r * 0.7f), 0.6f + 0.6f * sin(p * 9f + index),
                1f - p)
        }
        else -> {
            // Rising with a sway (hearts rise faster and grow).
            val rise = if (style == BurstStyle.Hearts) 1.15f else 1f
            val x = w / 2f + lane * w * 0.55f + sin(t * 3f + index) * 18f
            val y = h - p * h * 0.95f * rise
            Triple(Offset(x, y), 0.7f + p * (if (style == BurstStyle.Hearts) 0.8f else 0.4f), if (p > 0.7f) (1f - p) / 0.3f else 1f)
        }
    }
}

/**
 * The burst after choosing a reaction: copies of the emoji fly in Mori's way for it, over [modifier]'s box, for about
 * two seconds; nothing is drawn before or after. A new [burst] serial starts a new one.
 */
@Composable
internal fun ReactionBurst(burst: Pair<String, Int>?, modifier: Modifier) {
    if (burst == null || animatorScale() == 0f) return
    key(burst.second) {
        var seconds by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            val start = withFrameMillis { it }
            while (seconds < 2.4f) withFrameMillis { now -> seconds = (now - start) / 1000f }
        }
        val measurer = rememberTextMeasurer(cacheSize = 2)
        val glyph = remember(burst.first) { measurer.measure(burst.first, TextStyle(fontSize = 30.sp)) }
        val style = burstStyleOf(burst.first)
        Canvas(modifier.clearAndSetSemantics { }) {
            if (seconds >= 2.4f) return@Canvas
            for (i in 0 until 14) {
                val (at, size, alpha) = burstParticle(style, i, seconds, this.size.width, this.size.height) ?: continue
                scale(size, at) {
                    rotate(sin(seconds * 2f + i) * 12f, at) {
                        drawText(glyph, topLeft = Offset(at.x - glyph.size.width / 2f, at.y - glyph.size.height / 2f),
                            alpha = alpha.coerceIn(0f, 1f))
                    }
                }
            }
        }
    }
}

/**
 * The reaction bar: each emoji in a soft capsule that rises under the finger and springs; the chosen one sits on a
 * warm disc. The bar waves in when it first shows. "+" opens every emoji. A tick under the hand on each choice.
 */
@Composable
internal fun ReactionBar(selected: String?, onPick: (String) -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val moving = animatorScale() != 0f
    val wave = remember { Animatable(if (moving) 0f else 1f) }
    LaunchedEffect(Unit) { if (wave.value < 1f) wave.animateTo(1f, tween(700)) }
    Row(modifier.fillMaxWidth().background(MoriColorPrimitives.surface.copy(alpha = 0.92f), CircleShape)
        .border(1.dp, MoriColorPrimitives.hairline, CircleShape).horizontalScroll(rememberScrollState())
        .padding(horizontal = 6.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically) {
        QuickReactions.forEachIndexed { i, emoji ->
            ReactionKey(emoji, emoji == selected, appear = { ((wave.value * 1.6f - i * 0.07f) / 0.5f).coerceIn(0f, 1f) }) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onPick(emoji)
            }
        }
        val more = stringResource(R.string.reaction_more)
        Box(Modifier.size(44.dp).clickable(role = Role.Button, onClickLabel = more, onClick = onMore)
            .semantics { contentDescription = more }, contentAlignment = Alignment.Center) {
            Text("+", color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.title)
        }
    }
}

@Composable
private fun ReactionKey(emoji: String, chosen: Boolean, appear: () -> Float, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lift by animateFloatAsState(when {
        pressed -> 1.45f
        chosen -> 1.18f
        else -> 1f
    }, spring(dampingRatio = 0.42f, stiffness = 520f), label = "reactionLift")
    Box(Modifier.size(44.dp).graphicsLayer {
        val a = appear()
        val u = a - 1f
        val back = 1f + 2.4f * u * u * u + 1.4f * u * u
        alpha = a
        scaleX = lift * (0.4f + 0.6f * back)
        scaleY = scaleX
        translationY = (1f - lift) * 10f * density
    }.background(if (chosen) MoriColorPrimitives.softWarm else Color.Transparent, CircleShape)
        .clickable(interaction, null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = emoji; selected = chosen }, contentAlignment = Alignment.Center) {
        Text(emoji, fontSize = 24.sp)
    }
}

/** The reactions so far: one chip per emoji with its count, mine outlined; counts roll when they change. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReactionSummary(reactions: List<ShareReaction>, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val summary = reactionSummary(reactions)
    if (summary.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        summary.forEach { (emoji, count, mine) ->
            val label = stringResource(R.string.reaction_count, emoji, count)
            Row(Modifier.background(if (mine) MoriColorPrimitives.softWarm else MoriColorPrimitives.surface, CircleShape)
                .border(1.dp, if (mine) MoriColorPrimitives.warm else MoriColorPrimitives.hairline, CircleShape)
                .clickable(role = Role.Button) { onPick(emoji) }.semantics(mergeDescendants = true) { contentDescription = label }
                .padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(emoji, fontSize = 16.sp)
                AnimatedContent(count, transitionSpec = {
                    (slideInVertically { if (targetState > initialState) it else -it } + fadeIn()) togetherWith
                        (slideOutVertically { if (targetState > initialState) -it else it } + fadeOut())
                }, label = "reactionCount") { n ->
                    Text(n.toString(), color = MoriColorPrimitives.globalText, style = MoriTypography.caption)
                }
            }
        }
    }
}
