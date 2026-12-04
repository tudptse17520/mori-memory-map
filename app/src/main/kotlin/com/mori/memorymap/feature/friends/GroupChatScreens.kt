package com.mori.memorymap.feature.friends

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.memory.rememberSharedPhoto
import com.mori.memorymap.feature.onboarding.windowAnchoredCalmBackground
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/**
 * The group inbox (owner 2026-12-03, after a messenger's chat list): a search pill, invitations, then every group with its
 * photo or its members' faces, the latest message and its time, bold with a dot while unread, pinned ones first. A hold
 * on a group offers pin, read/unread and leave; the pencil starts a new group.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GroupInboxScreen(vm: GroupChatViewModel, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val state by vm.state.collectAsState()
    var create by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    var held by remember { mutableStateOf<GroupRoom?>(null) }
    LaunchedEffect(state.opened) {
        state.opened?.let { room -> create = false; vm.opened(); onOpen(room) }
    }
    val startCreate = { vm.loadContacts(); create = true }
    Box(Modifier.fillMaxSize().windowAnchoredCalmBackground()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            GroupTopBar(stringResource(R.string.groups_title), onBack = onBack) {
                GroupRoundIcon(stringResource(R.string.groups_new), R.drawable.line_icon_users, startCreate, prominent = true)
            }
            when {
                state.loading -> GroupLoading()
                state.failure != null -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GroupStatus(stringResource(if (state.failure == CloudFailure.PermissionDenied)
                        R.string.groups_server_unavailable else friendsFailureText(checkNotNull(state.failure))))
                    MoriSheetButton(stringResource(R.string.friends_retry), vm::refresh, Modifier.fillMaxWidth())
                }
                else -> {
                    val sorted = remember(state.rooms, state.previews, state.pinnedRooms, search) {
                        state.rooms.filter { foldWords(search) in foldWords(groupTitle(it)) }
                            .sortedWith(compareByDescending<GroupRoom> { it.id in state.pinnedRooms }
                                .thenByDescending { state.previews[it.id]?.sentAt ?: it.createdAt })
                    }
                    LazyColumn(Modifier.fillMaxSize().widthIn(max = 720.dp).align(Alignment.CenterHorizontally),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        item(key = "search") { GroupSearchPill(search, { search = it }, R.string.groups_search_groups, Modifier.padding(4.dp, 4.dp, 4.dp, 10.dp)) }
                        if (state.invitations.isNotEmpty()) item(key = "invites-title") { GroupSection(R.string.groups_invitations) }
                        items(state.invitations, key = { "i" + it.id }) { invite ->
                            Row(Modifier.animateItem().fillMaxWidth().padding(vertical = 4.dp).groupCard(),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                GroupInitials(invite.roomName, 48.dp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(invite.roomName, style = MoriTypography.title, color = MoriColorPrimitives.globalText,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    GroupStatus(stringResource(R.string.groups_invited_by, invite.fromName))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        MoriSheetButton(stringResource(R.string.groups_decline), { vm.respond(invite, false) },
                                            Modifier.weight(1f), enabled = !state.busy)
                                        MoriSheetButton(stringResource(R.string.groups_join), { vm.respond(invite, true) },
                                            Modifier.weight(1f), enabled = !state.busy, prominent = true)
                                    }
                                }
                            }
                        }
                        if (state.writeFailure != null && !create) item(key = "failure") {
                            GroupStatus(stringResource(friendsFailureText(checkNotNull(state.writeFailure))), Modifier.padding(8.dp))
                        }
                        if (state.rooms.isEmpty()) item(key = "empty") { GroupEmptyInbox(startCreate) }
                        else if (sorted.isEmpty()) item(key = "nothing") { GroupStatus(stringResource(R.string.groups_search_none), Modifier.padding(12.dp)) }
                        items(sorted, key = { it.id }) { room ->
                            GroupRow(room, state, onClick = { onOpen(room.id) }, onHold = { held = room }, Modifier.animateItem())
                        }
                    }
                }
            }
        }
        GroupToast(state)
        AnimatedVisibility(create, enter = slideInVertically { it / 3 } + fadeIn(), exit = slideOutVertically { it / 3 } + fadeOut()) {
            GroupPeoplePicker(state, PickerMode.Create, vm::loadContacts, onClose = { vm.clearNotice(); create = false },
                onSubmit = vm::create)
        }
    }
    held?.let { room ->
        GroupRoomOptions(room, pinned = room.id in state.pinnedRooms,
            unread = groupUnread(state.previews[room.id], room.mine, state.readUpTo[room.id] ?: 0L, room.id in state.unreadMarks),
            onPin = { vm.togglePin(room) }, onUnread = { vm.markUnread(room, it) }, onLeave = { vm.leaveFromInbox(room) },
            close = { held = null })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupRow(room: GroupRoom, state: GroupChatUi, onClick: () -> Unit, onHold: () -> Unit, modifier: Modifier) {
    val latest = state.previews[room.id]
    val unread = groupUnread(latest, room.mine, state.readUpTo[room.id] ?: 0L, room.id in state.unreadMarks)
    val pinned = room.id in state.pinnedRooms
    val press = remember { MutableInteractionSource() }
    val view = LocalView.current
    val title = groupTitle(room)
    val preview = latest?.let { groupPreview(it, room, state) } ?: groupMemberLabel(room)
    val label = listOfNotNull(title, preview, if (unread) stringResource(R.string.groups_unread) else null).joinToString(". ")
    Row(modifier.fillMaxWidth().moriPress(press).clip(RoundedCornerShape(20.dp))
        .combinedClickable(press, indication = null, role = Role.Button, onLongClick = {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); onHold()
        }, onClick = onClick)
        .clearAndSetSemantics { contentDescription = label }
        .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        GroupAvatar(room, state.profiles, 56.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MoriTypography.title.copy(fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold),
                color = MoriColorPrimitives.globalText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(preview, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MoriTypography.secondary.copy(fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (unread) MoriColorPrimitives.globalText else MoriColorPrimitives.globalSecondaryText)
                latest?.let { Text(" · " + shortTime(it.sentAt), style = MoriTypography.secondary, maxLines = 1,
                    color = MoriColorPrimitives.globalSecondaryText) }
            }
        }
        if (pinned) Text("📌", style = MoriTypography.caption)
        val dot by animateFloatAsState(if (unread) 1f else 0f, MoriMotion.stiff(), label = "unreadDot")
        Box(Modifier.size(12.dp).graphicsLayer { scaleX = dot; scaleY = dot; alpha = dot }
            .background(MoriColorPrimitives.warm, CircleShape))
    }
}

/** One line for a message in the inbox: who sent it and what it is. */
@Composable
internal fun groupPreview(message: GroupMessage, room: GroupRoom, state: GroupChatUi): String {
    val what = when {
        message.poll != null -> stringResource(R.string.groups_preview_poll, message.body)
        message.photo != null -> stringResource(R.string.groups_preview_photo)
        else -> message.body.replace('\n', ' ')
    }
    return if (message.uid == room.mine) stringResource(R.string.groups_preview_mine, what)
    else stringResource(R.string.groups_preview_theirs, state.nicknames[message.uid]
        ?: room.members.firstOrNull { it.uid == message.uid }?.name ?: message.author, what)
}

@Composable
private fun GroupEmptyInbox(onCreate: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp, start = 24.dp, end = 24.dp).moriEntranceSafe(),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(96.dp).background(Brush.linearGradient(listOf(MoriColorPrimitives.softWarm, MoriColorPrimitives.surface)), CircleShape),
            contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.line_icon_users), null, Modifier.size(44.dp), colorFilter = ColorFilter.tint(MoriColorPrimitives.warm))
        }
        Text(stringResource(R.string.groups_empty), style = MoriTypography.h2, color = MoriColorPrimitives.globalText)
        GroupStatus(stringResource(R.string.groups_intro))
        MoriPrimaryAction(stringResource(R.string.groups_create), onCreate, Modifier.fillMaxWidth(), icon = R.drawable.line_icon_users)
    }
}

@Composable
private fun Modifier.moriEntranceSafe(): Modifier = this

@Composable
internal fun GroupRoomOptions(room: GroupRoom, pinned: Boolean, unread: Boolean, onPin: () -> Unit, onUnread: (Boolean) -> Unit,
    onLeave: () -> Unit, close: () -> Unit) {
    var leaving by remember { mutableStateOf(false) }
    ChatPanel(close, "group-room-options") {
        Text(groupTitle(room), color = LocalChatTheme.current.panelInk, style = MoriTypography.h2, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        if (!leaving) {
            ChatAction(stringResource(if (pinned) R.string.groups_unpin_chat else R.string.groups_pin_chat)) { onPin(); close() }
            ChatAction(stringResource(if (unread) R.string.groups_mark_read else R.string.groups_mark_unread)) { onUnread(!unread); close() }
            if (room.mine != room.owner) ChatAction(stringResource(R.string.groups_leave), danger = true) { leaving = true }
        } else {
            Text(stringResource(R.string.groups_leave_detail), color = LocalChatTheme.current.panelInk, style = MoriTypography.body)
            ChatAction(stringResource(R.string.groups_leave), danger = true) { onLeave(); close() }
        }
        ChatAction(stringResource(android.R.string.cancel), onClick = close)
    }
}

internal enum class PickerMode { Create, Add, Invite }

/**
 * Choosing people (a messenger's "new group" screen): the name (optional when creating), the chosen ones as chips that
 * spring in and out, a search, and every friend with a round check. Used to create, to add and to invite.
 */
@Composable
internal fun GroupPeoplePicker(state: GroupChatUi, mode: PickerMode, retry: () -> Unit, onClose: () -> Unit,
    onSubmit: (String, Set<String>) -> Unit, exclude: Set<String> = emptySet()) {
    var title by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    BackHandler(enabled = !state.busy, onBack = onClose)
    val contacts = state.contacts.orEmpty().filter { it.uid !in exclude }
    val byId = contacts.associateBy { it.uid }
    val chosen = selected.mapNotNull(byId::get)
    val heading = when (mode) {
        PickerMode.Create -> R.string.groups_new
        PickerMode.Add -> R.string.groups_add_members
        PickerMode.Invite -> R.string.groups_invite
    }
    val canSubmit = chosen.isNotEmpty() && !state.busy && (mode != PickerMode.Create || state.failure == null)
    Box(Modifier.fillMaxSize().background(MoriColorPrimitives.cream).clickable(remember { MutableInteractionSource() }, null) { }) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            GroupTopBar(stringResource(heading), onBack = { if (!state.busy) onClose() }, closeGlyph = true) {
                val submit = stringResource(if (state.busy) R.string.chat_sending else when (mode) {
                    PickerMode.Create -> R.string.groups_create_short
                    PickerMode.Add -> R.string.groups_add_short
                    PickerMode.Invite -> R.string.groups_invite_short
                })
                MoriSheetButton(submit, { onSubmit(title, chosen.mapTo(linkedSetOf()) { it.uid }) }, enabled = canSubmit, prominent = true)
            }
            Column(Modifier.fillMaxWidth().widthIn(max = 720.dp).align(Alignment.CenterHorizontally).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (mode == PickerMode.Create) GroupTextField(title, { if (it.length <= 60) title = it }, R.string.groups_name_optional,
                    enabled = !state.busy)
                AnimatedVisibility(chosen.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                        items(chosen, key = { it.uid }) { friend ->
                            Column(Modifier.animateItem().width(64.dp).clickable(role = Role.Button) { selected = selected - friend.uid },
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Box {
                                    FriendAvatar(friend.name, state.profiles[friend.uid]?.avatar, state.profiles[friend.uid]?.avatarAt ?: 0L, 52.dp)
                                    Box(Modifier.align(Alignment.TopEnd).size(20.dp).background(MoriColorPrimitives.globalText, CircleShape)
                                        .border(2.dp, MoriColorPrimitives.cream, CircleShape), contentAlignment = Alignment.Center) {
                                        MoriSheetGlyph(SheetGlyph.Close, Color.White, Modifier.size(11.dp))
                                    }
                                }
                                Text(friend.name, style = MoriTypography.caption, color = MoriColorPrimitives.globalText,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                GroupSearchPill(query, { query = it }, R.string.friends_search_name)
                if (mode == PickerMode.Create) GroupStatus(stringResource(R.string.groups_minimum_members))
                if (mode == PickerMode.Create && state.failure != null) GroupStatus(stringResource(R.string.groups_server_unavailable))
                state.sentInvitations?.let { GroupStatus(pluralStringResource(R.plurals.groups_sent, it, it), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                state.addedMembers?.let { GroupStatus(pluralStringResource(R.plurals.groups_added, it, it), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                state.writeFailure?.let { failure ->
                    GroupStatus(stringResource(friendsFailureText(failure)), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    if (state.contacts == null) MoriSheetButton(stringResource(R.string.friends_retry), retry)
                }
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f).widthIn(max = 720.dp).align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 24.dp)) {
                item { GroupSection(R.string.groups_suggested) }
                if (state.contacts == null && state.writeFailure == null) item { GroupLoading() }
                if (state.contacts != null && contacts.isEmpty()) item { GroupStatus(stringResource(R.string.groups_no_contacts), Modifier.padding(8.dp)) }
                items(contacts.filter { foldWords(query) in foldWords(it.name) }, key = { it.uid }) { friend ->
                    val checked = friend.uid in selected
                    val usable = mode == PickerMode.Invite || friend.chatAccess == ChatAccess.Open
                    val fill by animateFloatAsState(if (checked) 1f else 0f, MoriMotion.stiff(), label = "pick")
                    Row(Modifier.animateItem().fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .toggleable(checked, enabled = !state.busy && usable, role = Role.Checkbox) {
                            selected = if (checked) selected - friend.uid else selected + friend.uid
                        }.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FriendAvatar(friend.name, state.profiles[friend.uid]?.avatar, state.profiles[friend.uid]?.avatarAt ?: 0L, 48.dp)
                        Text(friend.name, Modifier.weight(1f), color = MoriColorPrimitives.globalText.copy(alpha = if (usable) 1f else .45f),
                            style = MoriTypography.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.size(26.dp).border(2.dp, if (checked) MoriColorPrimitives.warm else MoriColorPrimitives.hairline, CircleShape),
                            contentAlignment = Alignment.Center) {
                            Box(Modifier.size(26.dp).graphicsLayer { scaleX = fill; scaleY = fill; alpha = fill }
                                .background(MoriColorPrimitives.warm, CircleShape), contentAlignment = Alignment.Center) {
                                MoriSheetGlyph(SheetGlyph.Check, Color.White, Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
            if (mode == PickerMode.Create && chosen.isNotEmpty()) {
                val total = chosen.size + 1
                GroupStatus(pluralStringResource(R.plurals.groups_member_count, total, total),
                    Modifier.align(Alignment.CenterHorizontally).padding(10.dp).semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
    }
}

// ---------- Shared pieces ----------

/** A group's face: its photo, else its first two other members overlapping (one in front, ringed), else initials. */
@Composable
internal fun GroupAvatar(room: GroupRoom, profiles: Map<String, FriendProfile>, size: Dp, ring: Color = MoriColorPrimitives.cream) {
    val photo = room.photo?.let { rememberSharedPhoto(it) }
    if (photo != null) {
        Image(photo, null, Modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)
        return
    }
    val others = room.members.filter { it.uid != room.mine }.take(2)
    if (others.size < 2) {
        val one = others.firstOrNull()
        if (one == null) GroupInitials(groupTitle(room), size)
        else FriendAvatar(one.name, profiles[one.uid]?.avatar, profiles[one.uid]?.avatarAt ?: 0L, size)
        return
    }
    val small = size * .68f
    Box(Modifier.size(size).clearAndSetSemantics { }) {
        FriendAvatar(others[1].name, profiles[others[1].uid]?.avatar, profiles[others[1].uid]?.avatarAt ?: 0L, small,
            Modifier.align(Alignment.TopEnd))
        Box(Modifier.align(Alignment.BottomStart).size(small + 4.dp).background(ring, CircleShape), contentAlignment = Alignment.Center) {
            FriendAvatar(others[0].name, profiles[others[0].uid]?.avatar, profiles[others[0].uid]?.avatarAt ?: 0L, small)
        }
    }
}

@Composable
internal fun GroupInitials(name: String, size: Dp) {
    val (a, b) = avatarHues(name)
    Box(Modifier.size(size).background(Brush.linearGradient(listOf(a, b)), CircleShape).clearAndSetSemantics { },
        contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.line_icon_users), null, Modifier.size(size * .45f), colorFilter = ColorFilter.tint(Color.White))
    }
}

/** The top bar of the group screens: back (or close), the title, then [trailing]. */
@Composable
internal fun GroupTopBar(title: String, onBack: () -> Unit, closeGlyph: Boolean = false, ink: Color = MoriColorPrimitives.globalText,
    trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val back = stringResource(if (closeGlyph) R.string.recipient_cancel else R.string.action_back)
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = back },
            contentAlignment = Alignment.Center) {
            if (closeGlyph) MoriSheetGlyph(SheetGlyph.Close, ink)
            else Image(painterResource(R.drawable.chat_arrow_back), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(ink))
        }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MoriTypography.h2, color = ink,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

@Composable
internal fun GroupRoundIcon(label: String, icon: Int, onClick: () -> Unit, prominent: Boolean = false, ink: Color = MoriColorPrimitives.warm,
    fill: Color = if (prominent) MoriColorPrimitives.softWarm else Color.Transparent, enabled: Boolean = true, rotation: Float = 0f) {
    val press = remember { MutableInteractionSource() }
    Box(Modifier.size(44.dp).moriPress(press).clip(CircleShape).background(fill)
        .clickable(press, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Image(painterResource(icon), null, Modifier.size(21.dp).graphicsLayer { rotationZ = rotation },
            colorFilter = ColorFilter.tint(ink.copy(alpha = if (enabled) 1f else .4f)))
    }
}

@Composable
internal fun GroupSearchPill(value: String, change: (String) -> Unit, label: Int, modifier: Modifier = Modifier,
    fill: Color = MoriColorPrimitives.surface.copy(alpha = .92f), ink: Color = MoriColorPrimitives.globalText) {
    val hint = stringResource(label)
    Row(modifier.fillMaxWidth().heightIn(min = 46.dp).background(fill, RoundedCornerShape(23.dp)).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Image(painterResource(R.drawable.line_icon_search), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(ink.copy(alpha = .55f)))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = ink.copy(alpha = .55f), style = MoriTypography.body, maxLines = 1)
            BasicTextField(value, change, Modifier.fillMaxWidth().semantics { contentDescription = hint }, singleLine = true,
                textStyle = MoriTypography.body.copy(color = ink), cursorBrush = SolidColor(MoriColorPrimitives.warm),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search))
        }
        AnimatedVisibility(value.isNotEmpty(), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
            Box(Modifier.size(32.dp).clip(CircleShape).clickable(role = Role.Button) { change("") }, contentAlignment = Alignment.Center) {
                MoriSheetGlyph(SheetGlyph.Close, ink.copy(alpha = .6f), Modifier.size(14.dp))
            }
        }
    }
}

@Composable
internal fun GroupTextField(value: String, change: (String) -> Unit, label: Int, modifier: Modifier = Modifier, enabled: Boolean = true,
    ink: Color = MoriColorPrimitives.globalText, fill: Color = MoriColorPrimitives.surface) {
    val hint = stringResource(label)
    Box(modifier.fillMaxWidth().heightIn(min = 50.dp).background(fill, RoundedCornerShape(16.dp))
        .border(1.dp, ink.copy(alpha = .12f), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 14.dp)) {
        if (value.isEmpty()) Text(hint, color = ink.copy(alpha = .5f), style = MoriTypography.body)
        BasicTextField(value, change, Modifier.fillMaxWidth().semantics { contentDescription = hint }, enabled = enabled, singleLine = true,
            textStyle = MoriTypography.body.copy(color = ink), cursorBrush = SolidColor(MoriColorPrimitives.warm),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done))
    }
}

@Composable
internal fun GroupSection(id: Int, ink: Color = MoriColorPrimitives.globalSecondaryText, modifier: Modifier = Modifier) {
    Text(stringResource(id), modifier.padding(start = 8.dp, top = 10.dp, bottom = 4.dp).semantics { heading() },
        style = MoriTypography.caption.copy(fontWeight = FontWeight.SemiBold), color = ink)
}

@Composable
internal fun GroupStatus(value: String, modifier: Modifier = Modifier, ink: Color = MoriColorPrimitives.globalSecondaryText) {
    Text(value, modifier, color = ink, style = MoriTypography.secondary)
}

@Composable
internal fun groupMemberLabel(room: GroupRoom): String = if (room.awaitingMember) {
    stringResource(R.string.groups_awaiting_member)
} else {
    pluralStringResource(R.plurals.groups_member_count, room.members.size, room.members.size)
}

@Composable
internal fun GroupLoading() {
    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MoriColorPrimitives.warm) }
}

@Composable
internal fun Modifier.groupCard(): Modifier {
    val shape = RoundedCornerShape(20.dp)
    return fillMaxWidth().background(MoriColorPrimitives.surface, shape)
        .border(1.dp, MoriColorPrimitives.warm.copy(alpha = .12f), shape).padding(12.dp)
}

@Composable
internal fun GroupSwitch(label: Int, checked: Boolean, enabled: Boolean, ink: Color = MoriColorPrimitives.globalText, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = change)
        .padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(label), Modifier.weight(1f), style = MoriTypography.body, color = ink)
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

/** A short notice that rises at the bottom for two seconds (copied, forwarded, waiting for the server…). */
@Composable
internal fun BoxScope.GroupToast(state: GroupChatUi) {
    var shown by remember { mutableStateOf<GroupNotice?>(null) }
    LaunchedEffect(state.noticeSerial) {
        if (state.notice == null) return@LaunchedEffect
        shown = state.notice
        delay(if (state.notice == GroupNotice.NeedsServer) 3_500 else 2_000)
        shown = null
    }
    val text = when (shown ?: state.notice) {
        GroupNotice.Copied -> R.string.groups_copied
        GroupNotice.Forwarded -> R.string.groups_forwarded
        GroupNotice.NeedsServer -> R.string.groups_needs_server
        GroupNotice.PhotoUnreadable -> R.string.groups_photo_failed
        GroupNotice.Saved -> R.string.groups_saved
        null -> null
    }
    AnimatedVisibility(shown != null, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp),
        enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        if (text != null) Text(stringResource(text), Modifier.padding(horizontal = 24.dp).background(Color(0xEE2B2530), RoundedCornerShape(22.dp))
            .padding(horizontal = 18.dp, vertical = 11.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = Color.White, style = MoriTypography.secondary)
    }
}

/** "14:05" today, "T2" this week, else "3/12". */
internal fun shortTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val at = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    return when {
        at.toLocalDate() == today -> at.format(DateTimeFormatter.ofPattern("HH:mm"))
        at.toLocalDate().isAfter(today.minusDays(6)) -> at.format(DateTimeFormatter.ofPattern("EEE"))
        else -> at.format(DateTimeFormatter.ofPattern("d/M"))
    }
}
