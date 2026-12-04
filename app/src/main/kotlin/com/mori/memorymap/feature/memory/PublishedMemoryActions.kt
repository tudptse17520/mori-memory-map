package com.mori.memorymap.feature.memory

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import com.mori.memorymap.feature.friends.EmojiPickerSheet
import com.mori.memorymap.feature.friends.FriendAvatar
import com.mori.memorymap.feature.friends.MoriEmojiButton
import com.mori.memorymap.feature.friends.chatSendable
import com.mori.memorymap.feature.friends.friendsFailureText

internal val QuickMemoryEmoji = listOf("❤️", "😂", "🥹", "🔥")

@Composable
internal fun PublishedMemoryFooter(
    actions: PublicationActions,
    selected: String?,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onMap: (() -> Unit)?,
) {
    var picker by rememberSaveable { mutableStateOf(false) }
    val reactions = if (selected == null || selected in QuickMemoryEmoji) QuickMemoryEmoji
        else listOf(selected) + QuickMemoryEmoji.take(3)
    val accent = MoriColorPrimitives.deepWarm
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            reactions.forEach { emoji ->
                MoriEmojiButton(emoji, onReact, Modifier.size(48.dp),
                    enabled = !actions.reacting, checked = selected == emoji, ink = accent)
            }
            MoriSheetIcon(stringResource(R.string.map_reaction_pick), SheetGlyph.Plus, { picker = true },
                modifier = Modifier.size(48.dp), enabled = !actions.reacting,
                fill = MoriColorPrimitives.softWarm, ink = accent)
        }
        actions.reactionFailure?.let {
            Text(stringResource(friendsFailureText(it)), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MoriTypography.caption, color = MoriColorPrimitives.globalText)
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PublishedActionButton(
                stringResource(R.string.published_reply), R.drawable.line_icon_send, onReply,
                Modifier.weight(1f).fillMaxHeight(), primary = true,
            )
            if (onMap != null) PublishedActionButton(
                stringResource(R.string.published_map_short), R.drawable.line_icon_map_pin, onMap,
                Modifier.weight(1f).fillMaxHeight(), accessibilityLabel = stringResource(R.string.published_open_map),
            )
        }
    }
    if (picker) EmojiPickerSheet(onPick = { emoji -> picker = false; onReact(emoji) }, onDismiss = { picker = false },
        panel = MoriColorPrimitives.cream, inkOverride = MoriColorPrimitives.globalText)
}

@Composable
private fun PublishedActionButton(
    label: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    accessibilityLabel: String = label,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(17.dp)
    val fill = if (primary && enabled) MoriColorPrimitives.warmFill else MoriColorPrimitives.softWarm
    val ink = when {
        !enabled -> MoriColorPrimitives.globalSecondaryText
        primary -> Color.White
        else -> MoriColorPrimitives.deepWarm
    }
    Row(modifier.heightIn(min = 48.dp).moriPress(interaction).clip(shape).background(fill)
        .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = accessibilityLabel }
        .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(icon), null, Modifier.size(17.dp), colorFilter = ColorFilter.tint(ink))
        Text(label, Modifier.clearAndSetSemantics {}, color = ink, style = MoriTypography.button,
            maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun PublishedReplySheet(
    post: PublishedMemory,
    actions: PublicationActions,
    onDraft: (String) -> Unit,
    onSend: () -> Unit,
    onClose: () -> Unit,
) {
    val placeholder = stringResource(R.string.map_pin_reply_placeholder)
    val ink = MoriColorPrimitives.globalText
    MoriBottomSheet(onClose) {
        val focus = LocalFocusManager.current
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FriendAvatar(post.authorName, post.avatar, post.avatarAt, 40.dp)
                Text(stringResource(R.string.published_reply_to, post.authorName),
                    Modifier.weight(1f).semantics { heading() },
                    color = ink, style = MoriTypography.title, maxLines = 3, overflow = TextOverflow.Ellipsis)
                MoriSheetIcon(stringResource(R.string.map_pin_close), SheetGlyph.Close, onClose)
            }
            val shape = RoundedCornerShape(18.dp)
            BasicTextField(actions.draft, onDraft, Modifier.fillMaxWidth().semantics { contentDescription = placeholder },
                enabled = !actions.sending, maxLines = 4, textStyle = MoriTypography.body.copy(color = ink),
                cursorBrush = SolidColor(MoriColorPrimitives.deepWarm), decorationBox = { field ->
                    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape).background(MoriColorPrimitives.surface)
                        .border(1.dp, MoriColorPrimitives.deepWarm.copy(alpha = .20f), shape).padding(13.dp),
                        contentAlignment = Alignment.CenterStart) {
                        if (actions.draft.isEmpty()) Text(placeholder, style = MoriTypography.body,
                            color = MoriColorPrimitives.globalSecondaryText)
                        field()
                    }
                })
            val status = when {
                actions.sending -> R.string.chat_sending
                actions.sendFailure != null -> friendsFailureText(actions.sendFailure)
                actions.sent -> R.string.map_pin_reply_sent
                else -> null
            }
            if (status != null) Text(stringResource(status), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MoriTypography.caption, color = MoriColorPrimitives.globalSecondaryText)
            PublishedActionButton(stringResource(R.string.chat_send), R.drawable.line_icon_send,
                { focus.clearFocus(); onSend() }, Modifier.fillMaxWidth(), primary = true,
                enabled = !actions.sending && chatSendable(actions.draft) != null)
        }
    }
}
