package com.mori.memorymap.feature.map

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.PublishedMemoryRef
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

internal data class MapActivity(
    val account: String? = null,
    val reactions: MapReactionFeed = MapReactionFeed(),
    val unreadPins: Set<String> = emptySet(),
    val openPin: com.mori.memorymap.feature.control.SocialNoticeTarget? = null,
    val markPinSeen: (String) -> Unit = {},
    val react: (suspend (PublishedMemoryRef, String?) -> FriendsResult<Unit>)? = null,
    val reply: (suspend (PublishedMemoryRef, String, String) -> FriendsResult<Unit>)? = null,
    val feed: com.mori.memorymap.feature.memory.PublishedFeed = com.mori.memorymap.feature.memory.PublishedFeed(),
    val viewers: ((String) -> kotlinx.coroutines.flow.Flow<FriendsResult<List<com.mori.memorymap.feature.memory.MemoryViewer>>>)? = null,
)

internal val LocalMapActivity = compositionLocalOf { MapActivity() }

private fun Context.reactionPrefs() = getSharedPreferences("map-reaction-seen", Context.MODE_PRIVATE)

@Composable
internal fun MemoryReactionBurst(memoryId: String, modifier: Modifier = Modifier, active: Boolean = true) {
    val activity = LocalMapActivity.current
    val account = activity.account ?: return
    val context = LocalContext.current
    val key = "$account/$memoryId"
    val rows = activity.reactions.received[memoryId].orEmpty()
    val newest = rows.firstOrNull()?.at ?: 0L
    val prefs = remember(context) { context.reactionPrefs() }
    var burst by remember(key, active) { mutableStateOf<List<MapMemoryReaction>>(emptyList()) }
    LaunchedEffect(key, newest, active) {
        if (!active || newest <= prefs.getLong(key, 0L)) return@LaunchedEffect
        burst = rows.filter { it.at > prefs.getLong(key, 0L) }.take(3)
        prefs.edit().putLong(key, newest).apply()
        delay(1_520)
        burst = emptyList()
    }
    if (burst.isNotEmpty()) key(burst.first().actorUid, burst.first().at) {
        MemoryEmojiFlight(burst.map { it.emoji }, modifier)
    }
}

private enum class MemoryFlightStyle(val lift: Float, val bounce: Float, val sway: Float, val colors: List<Color>) {
    Hearts(61f, .32f, 0f, listOf(Color(0xFFF477A8), Color(0xFFFFC2DA))),
    Laughter(57f, .36f, 14f, listOf(Color(0xFFFFCC68), Color(0xFFC9ABFF), Color(0xFF75DCD2))),
    Embers(85f, .16f, 4f, listOf(Color(0xFFFF7149), Color(0xFFFFAF56), Color(0xFFFFE6A4))),
    Glimmer(67f, .24f, 7f, listOf(Color(0xFFFFD87F), Color(0xFFBFD1FF), Color(0xFFF491C4)));

    companion object {
        fun forEmoji(emoji: String) = when (emoji.replace("\uFE0F", "")) {
            "❤", "💗", "🫶", "💕", "💖" -> Hearts
            "😂", "🤣", "😆" -> Laughter
            "🔥", "💥", "⚡" -> Embers
            else -> Glimmer
        }
    }
}

private fun DrawScope.reactionParticles(style: MemoryFlightStyle, t: Float) {
    val fade = (1f - t / .80f) * minOf(1f, t * 12f)
    if (style == MemoryFlightStyle.Hearts) {
        drawCircle(style.colors[0].copy(alpha = fade * .75f), radius = (27f + 25f * t).dp.toPx(),
            style = Stroke(1.8f.dp.toPx()))
    }
    repeat(7) { spark ->
        val angle = spark * .8976f + .16f
        val direction = Offset(cos(angle), sin(angle))
        val radius = if (style == MemoryFlightStyle.Laughter) 29f + 29f * t else 30f + 16f * t
        val point = center + if (style == MemoryFlightStyle.Embers) {
            Offset(((spark - 3) * (7f + 4f * t)).dp.toPx(), (-26f - t * (30f + (spark % 3) * 9f)).dp.toPx())
        } else direction * radius.dp.toPx()
        val ink = style.colors[spark % style.colors.size].copy(alpha = fade)
        when (style) {
            MemoryFlightStyle.Laughter -> drawLine(ink, point, point + Offset(4.dp.toPx(), (-4).dp.toPx()), 2.3f.dp.toPx())
            MemoryFlightStyle.Glimmer -> {
                val d = (2.2f + 2f * t).dp.toPx()
                drawLine(ink, point - Offset(d, 0f), point + Offset(d, 0f), 1.4f.dp.toPx())
                drawLine(ink, point - Offset(0f, d), point + Offset(0f, d), 1.4f.dp.toPx())
            }
            MemoryFlightStyle.Hearts, MemoryFlightStyle.Embers -> drawCircle(ink, (1.5f + (spark % 3) * .65f).dp.toPx(), point)
        }
    }
}

@Composable
internal fun MemoryEmojiFlight(emojis: List<String>, modifier: Modifier = Modifier) {
    val motion = animatorScale() > 0f
    val disc = MoriColorPrimitives.cream
    Box(modifier, contentAlignment = Alignment.Center) {
        emojis.forEachIndexed { index, emoji ->
            val style = remember(emoji) { MemoryFlightStyle.forEmoji(emoji) }
            val progress = remember(index) { Animatable(if (motion) 0f else 1f) }
            if (motion) LaunchedEffect(Unit) {
                delay(index * 85L)
                progress.animateTo(1f, tween(1_095, easing = MoriMotion.EmphasizedDecelerate))
            }
            Box(Modifier.offset(x = ((index - (emojis.size - 1) / 2f) * 50).dp).graphicsLayer {
                val t = progress.value
                alpha = if (motion) minOf(1f, t * 10f, (1f - t) * 5f) else 1f
                translationY = if (motion) (5f - style.lift * t).dp.toPx() else 0f
                translationX = if (motion) (sin(t * 5f) * t * style.sway).dp.toPx() else 0f
                val bounce = if (motion) sin(t.coerceIn(0f, .38f) / .38f * Math.PI).toFloat() * style.bounce else 0f
                scaleX = .79f + .19f * t + bounce
                scaleY = scaleX
                rotationZ = if (motion) (index - (emojis.size - 1) / 2f) * 8f +
                    sin(t * 7f) * style.sway * (1f - t) else 0f
            }.size(54.dp).drawBehind {
                val t = progress.value
                if (t < .80f && motion) reactionParticles(style, t)
                drawCircle(disc)
            }, contentAlignment = Alignment.Center) {
                Text(emoji, fontSize = 29.sp)
            }
        }
    }
}

@Composable
internal fun MapReactionBanner(
    activity: MapActivity, memories: List<Memory>, startedAt: Long, enabled: Boolean,
    onOpen: (String) -> Unit,
) {
    val context = LocalContext.current
    var shown by remember(activity.account, startedAt) { mutableStateOf<MapMemoryReaction?>(null) }
    var last by remember(activity.account, startedAt) { mutableLongStateOf(startedAt) }
    val indexed = remember(memories) { memories.associateBy { it.id } }
    val latest = remember(activity.reactions.received, indexed) {
        activity.reactions.received.asSequence().filter { it.key in indexed }.flatMap { it.value.asSequence() }
            .filter { it.actorName != null }.maxByOrNull { it.at }
    }
    LaunchedEffect(latest, enabled, startedAt) {
        if (!enabled) {
            last = maxOf(last, System.currentTimeMillis())
            shown = null
            return@LaunchedEffect
        }
        if (latest != null && latest.at > last) {
            last = latest.at
            val key = com.mori.memorymap.feature.control.reactionNoticeKey(
                "${latest.ownerUid}:${latest.memoryId}:${latest.actorUid}", latest.at)
            if (com.mori.memorymap.feature.control.SocialNoticeReceipts.claim(context, latest.ownerUid, key)) shown = latest
        }
    }
    LaunchedEffect(shown) {
        if (shown != null) {
            delay(3_600)
            shown = null
        }
    }
    val motion = animatorScale() > 0f
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.TopCenter) {
        AnimatedContent(shown, transitionSpec = {
            if (motion) (fadeIn() + slideInVertically { -it / 2 }) togetherWith
                (fadeOut() + slideOutVertically { -it / 3 })
            else fadeIn(tween(0)) togetherWith fadeOut(tween(0))
        }, label = "mapReaction") { reaction ->
            if (reaction == null) return@AnimatedContent
            val shape = RoundedCornerShape(23.dp)
            Row(Modifier.widthIn(max = 470.dp).fillMaxWidth().clip(shape)
                .background(MoriColorPrimitives.cream).border(1.dp, MoriColorPrimitives.warm.copy(alpha = .40f), shape)
                .clickable(role = Role.Button) { shown = null; onOpen(reaction.memoryId) }
                .semantics { liveRegion = LiveRegionMode.Polite }.padding(11.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(44.dp).background(MoriColorPrimitives.softWarm, CircleShape), contentAlignment = Alignment.Center) {
                    Text(reaction.emoji, fontSize = 24.sp)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.map_reaction_notice, reaction.actorName.orEmpty()),
                        color = MoriColorPrimitives.globalText, style = MoriTypography.button, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(indexed[reaction.memoryId]?.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.map_pin_memory),
                        color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("›", color = MoriColorPrimitives.deepWarm, fontSize = 24.sp)
            }
        }
    }
}
