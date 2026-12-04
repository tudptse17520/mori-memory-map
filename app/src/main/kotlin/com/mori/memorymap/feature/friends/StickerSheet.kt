package com.mori.memorymap.feature.friends

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import kotlinx.coroutines.delay

/** Sticker packs (owner 2026-12-03, a messenger's stickers): one to three emoji sent as one big sticker. No service. */
internal val StickerPacks: List<Pair<Int, List<String>>> = listOf(
    R.string.sticker_pack_love to listOf("🥰", "😘", "💕", "🫶", "💖", "😍", "💌", "🌹", "💘", "❤️‍🔥", "🤗", "💐"),
    R.string.sticker_pack_fun to listOf("😂", "🤣", "😜", "🤪", "😎", "🥳", "🎉", "🙈", "🤭", "😆", "🤡", "👻"),
    R.string.sticker_pack_mood to listOf("🥺", "😭", "😴", "😤", "😱", "🤯", "😇", "🙃", "😮‍💨", "🫠", "😶‍🌫️", "🤔"),
    R.string.sticker_pack_hi to listOf("👋", "🙌", "👍", "👏", "🤝", "✌️", "🫡", "💪", "🙏", "🤞", "👌", "🤙"),
    R.string.sticker_pack_food to listOf("🧋", "🍜", "🍕", "🍰", "🍦", "☕", "🍩", "🍓", "🥟", "🍣", "🍔", "🥤"),
    R.string.sticker_pack_animals to listOf("🐶", "🐱", "🐼", "🦊", "🐰", "🐻", "🐥", "🐸", "🦄", "🐧", "🐹", "🐨"),
    R.string.sticker_pack_combo to listOf("🥳🎉🎂", "😂👍", "🥺👉👈", "💤😴", "🌙✨", "☀️🌈", "🎮🔥", "📸✨", "🍀🤞", "💯🔥", "🎁🎈", "🙏💖"),
)

/** The sticker sheet: a pack per tab, a big grid; a tapped sticker pops and is sent. */
@Composable
internal fun StickerSheet(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var pack by remember { mutableIntStateOf(0) }
    val theme = LocalChatTheme.current
    ChatPanel(onDismiss, "chat-stickers") {
        Text(stringResource(R.string.sticker_title), color = theme.panelInk, style = MoriTypography.h2)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StickerPacks.forEachIndexed { i, (title, items) ->
                val on = i == pack
                Text(items.first() + " " + stringResource(title), Modifier.clip(CircleShape)
                    .background(if (on) theme.panelAccent.copy(alpha = .22f) else theme.panelInk.copy(alpha = .06f))
                    .selectable(on, role = Role.Tab) { pack = i }.padding(horizontal = 12.dp, vertical = 7.dp),
                    color = theme.panelInk, style = MoriTypography.secondary)
            }
        }
        val stickers = StickerPacks[pack].second
        val moving = animatorScale() != 0f
        LazyVerticalGrid(GridCells.Adaptive(76.dp), Modifier.fillMaxWidth().heightIn(max = 360.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(stickers, key = { _, s -> "$pack/$s" }) { i, sticker ->
                val pop = remember { Animatable(if (moving) 0f else 1f) }
                LaunchedEffect(Unit) { delay(i * 18L); pop.animateTo(1f, spring(dampingRatio = .5f, stiffness = 500f)) }
                val label = stringResource(R.string.sticker_send, sticker)
                Box(Modifier.aspectRatio(1f).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(RoundedCornerShape(18.dp))
                    .background(theme.panelInk.copy(alpha = .05f))
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onPick(sticker); onDismiss() }
                    .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                    Text(sticker, fontSize = if (sticker.codePointCount(0, sticker.length) > 2) 22.sp else 38.sp)
                }
            }
        }
    }
}
