package com.mori.memorymap.feature.friends

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*

/** One row of the Friends chat list (owner 2026-12-03: groups sit among the one-to-one chats, as in a messenger). */
@Immutable
internal sealed interface InboxEntry {
    val at: Long?
    val pinned: Boolean
    data class OneToOne(val row: ConversationRow) : InboxEntry {
        override val at get() = row.atMillis
        override val pinned get() = row.options.pinned
    }
    data class Group(val room: GroupRoom, override val at: Long?, override val pinned: Boolean) : InboxEntry
}

/** Friends' chats and groups together: pinned first, then the newest activity (a group with no message counts from its creation). Pure. */
internal fun inboxEntries(rows: List<ConversationRow>, rooms: List<GroupRoom>, latest: Map<String, GroupMessage>, pinnedRooms: Set<String>,
    query: String): List<InboxEntry> {
    val needle = foldWords(query)
    val groups = rooms.filter { needle.isEmpty() || needle in foldWords(groupTitle(it)) }
        .map { InboxEntry.Group(it, latest[it.id]?.sentAt ?: it.createdAt, it.id in pinnedRooms) }
    return (rows.map { InboxEntry.OneToOne(it) } + groups)
        .sortedWith(compareByDescending<InboxEntry> { it.pinned }.thenByDescending { it.at ?: Long.MIN_VALUE })
}

/** A group in the Friends list: its face, name, the last message with who sent it, the time, and a dot while unread. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GroupInboxItem(room: GroupRoom, groups: GroupChatUi, time: String, onOpen: () -> Unit, onOptions: () -> Unit) {
    val latest = groups.previews[room.id]
    val unread = groupUnread(latest, room.mine, groups.readUpTo[room.id] ?: 0L, room.id in groups.unreadMarks)
    val title = groupTitle(room)
    val preview = latest?.let { groupPreview(it, room, groups) } ?: stringResource(R.string.groups_say_hi)
    val optionsLabel = stringResource(R.string.chat_inbox_options)
    val label = listOfNotNull(title, preview, time.takeIf(String::isNotEmpty), if (unread) stringResource(R.string.groups_unread) else null)
        .joinToString(". ")
    val press = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().moriPress(press)
        .combinedClickable(press, indication = null, role = Role.Button, onClick = onOpen, onLongClickLabel = optionsLabel, onLongClick = onOptions)
        .semantics { contentDescription = label; customActions = listOf(CustomAccessibilityAction(optionsLabel) { onOptions(); true }) }
        .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GroupAvatar(room, groups.profiles, 54.dp, ring = MoriColorPrimitives.surface)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, Modifier.weight(1f, fill = false), color = MoriColorPrimitives.globalText, style = MoriTypography.title,
                    fontWeight = if (unread) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (room.id in groups.pinnedRooms) Text("📌", style = MoriTypography.caption)
            }
            Text(preview, color = if (unread) MoriColorPrimitives.globalText else MoriColorPrimitives.globalSecondaryText,
                style = MoriTypography.secondary, fontWeight = if (unread) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.align(Alignment.Top), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            if (time.isNotEmpty()) Text(time, color = MoriColorPrimitives.globalSecondaryText,
                style = MoriTypography.caption.copy(fontFeatureSettings = "tnum"), textAlign = TextAlign.End, maxLines = 1)
            val dot by animateFloatAsState(if (unread) 1f else 0f, MoriMotion.stiff(), label = "groupUnread")
            Box(Modifier.size(9.dp).graphicsLayer { scaleX = dot; scaleY = dot; alpha = dot }.background(InboxAccent, CircleShape))
        }
    }
}

/** A group invitation at the top of the Friends list: the group, who invited me, and join or decline. */
@Composable
internal fun GroupInviteCard(invite: GroupInvitation, busy: Boolean, onAnswer: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MoriColorPrimitives.surface)
        .border(1.dp, MoriColorPrimitives.warm.copy(alpha = .18f), RoundedCornerShape(22.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GroupInitials(invite.roomName, 46.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(invite.roomName, color = MoriColorPrimitives.globalText, style = MoriTypography.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.groups_invited_by, invite.fromName), color = MoriColorPrimitives.globalSecondaryText,
                style = MoriTypography.caption)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoriSheetButton(stringResource(R.string.groups_decline), { onAnswer(false) }, Modifier.weight(1f), enabled = !busy)
                MoriSheetButton(stringResource(R.string.groups_join), { onAnswer(true) }, Modifier.weight(1f), enabled = !busy, prominent = true)
            }
        }
    }
}

/**
 * The row of faces under the header (a messenger's top row): "Nhóm mới" first, then the people I talk with most
 * recently; a tap opens the chat.
 */
@Composable
internal fun FriendsFacesRow(rows: List<ConversationRow>, onNewGroup: (() -> Unit)?, unread: (ConversationRow) -> Boolean = { false },
    onFriend: (ConversationRow) -> Unit) {
    if (rows.isEmpty()) return
    LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
        if (onNewGroup != null) item(key = "new-group") {
            val press = remember { MutableInteractionSource() }
            val label = stringResource(R.string.groups_new)
            Column(Modifier.width(66.dp).moriPress(press).clickable(press, indication = null, role = Role.Button, onClick = onNewGroup)
                .semantics { contentDescription = label }, horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(64.dp).background(Brush.linearGradient(listOf(MoriColorPrimitives.gold, MoriColorPrimitives.orange,
                    MoriColorPrimitives.pink)), CircleShape), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.line_icon_users), null,
                        Modifier.size(26.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White))
                }
                Text(label, color = MoriColorPrimitives.globalText, style = MoriTypography.caption, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
        items(rows.take(12), key = { it.friend.pairId }) { row ->
            val press = remember { MutableInteractionSource() }
            Column(Modifier.width(68.dp).moriPress(press).clickable(press, indication = null, role = Role.Button) { onFriend(row) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                RingedFace(row.name, row.avatar, row.avatarAt, 56.dp, unread(row), row.birthdayToday)
                Text(row.name.trim().substringAfterLast(' ').ifEmpty { row.name }, color = MoriColorPrimitives.globalText, style = MoriTypography.caption,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}
