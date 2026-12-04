package com.mori.memorymap.feature.friends

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import com.mori.memorymap.feature.memory.rememberSharedPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The group's own pages (owner 2026-12-03, after a messenger's group info): its face, name and quick actions; customise
 * (name, photo, theme, quick reaction, nicknames); members and their roles; photos sent; who may do what; leave.
 */
@Composable
internal fun GroupInfoPages(vm: GroupChatViewModel, state: GroupChatUi, room: GroupRoom, page: GroupPage, open: (GroupPage) -> Unit,
    onAdd: (Boolean) -> Unit) {
    val theme = LocalChatTheme.current
    val ink = if (theme.dark) Color.White else MoriColorPrimitives.globalText
    val title = when (page) {
        GroupPage.Members -> stringResource(R.string.groups_members)
        GroupPage.Media -> stringResource(R.string.groups_media)
        GroupPage.Nicknames -> stringResource(R.string.groups_nicknames)
        else -> ""
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        GroupTopBar(title, onBack = { open(if (page == GroupPage.Info) GroupPage.Chat else GroupPage.Info) }, ink = ink)
        Box(Modifier.weight(1f).fillMaxWidth().widthIn(max = 720.dp).align(Alignment.CenterHorizontally)) {
            when (page) {
                GroupPage.Members -> GroupMembersPage(vm, state, room, ink, onAdd)
                GroupPage.Media -> GroupMediaPage(state, ink)
                GroupPage.Nicknames -> GroupNicknamesPage(vm, state, room, ink)
                else -> GroupInfoPage(vm, state, room, ink, open, onAdd)
            }
        }
    }
}

@Composable
private fun GroupInfoPage(vm: GroupChatViewModel, state: GroupChatUi, room: GroupRoom, ink: Color, open: (GroupPage) -> Unit,
    onAdd: (Boolean) -> Unit) {
    val theme = LocalChatTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var panel by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val bytes = withContext(Dispatchers.IO) { groupPhotoBytes(context, uri) }
            if (bytes != null) vm.photo(bytes) else vm.photoFailed()
        }
    }
    val appear = remember { Animatable(.85f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, MoriMotion.soft()) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.graphicsLayer { scaleX = appear.value; scaleY = appear.value }
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.groups_photo)) { panel = "photo" }) {
                    GroupAvatar(room, state.profiles, 104.dp, ring = theme.panelSurface)
                    Box(Modifier.align(Alignment.BottomEnd).size(34.dp).background(theme.panelSurface, CircleShape)
                        .border(2.dp, theme.panelAccent.copy(alpha = .4f), CircleShape), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.line_icon_camera), null, Modifier.size(17.dp), colorFilter = ColorFilter.tint(theme.panelInk))
                    }
                }
                Text(groupTitle(room) { state.nameOf(it.uid) }, color = ink, style = MoriTypography.h2, textAlign = TextAlign.Center)
                Text(groupMemberLabel(room), color = ink.copy(alpha = .65f), style = MoriTypography.secondary)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    if (room.canInvite) QuickCircle(R.string.groups_add_short, R.drawable.line_icon_users, ink) { onAdd(true) }
                    QuickCircle(R.string.groups_theme, R.drawable.line_icon_palette, ink) { panel = "theme" }
                    QuickCircle(R.string.groups_media_short, R.drawable.line_icon_image_plus, ink) { open(GroupPage.Media) }
                    QuickCircle(R.string.groups_members, R.drawable.line_icon_user_round, ink) { open(GroupPage.Members) }
                }
            }
        }
        item { GroupSection(R.string.groups_customize, ink.copy(alpha = .62f)) }
        item {
            InfoCard {
                if (room.manages) InfoRow(R.drawable.line_icon_user_round_pen, stringResource(R.string.groups_rename), room.name) { panel = "rename" }
                InfoRow(R.drawable.line_icon_camera, stringResource(R.string.groups_photo)) { panel = "photo" }
                InfoRow(R.drawable.line_icon_palette, stringResource(R.string.groups_theme), stringResource(themeName(room.theme))) { panel = "theme" }
                InfoRow(null, stringResource(R.string.groups_quick), glyph = room.quick) { panel = "quick" }
                InfoRow(R.drawable.line_icon_user_round_pen, stringResource(R.string.groups_nicknames)) { open(GroupPage.Nicknames) }
            }
        }
        item { GroupSection(R.string.groups_about_chat, ink.copy(alpha = .62f)) }
        item {
            InfoCard {
                InfoRow(R.drawable.line_icon_users, stringResource(R.string.groups_members), room.members.size.toString()) { open(GroupPage.Members) }
                InfoRow(R.drawable.line_icon_image_plus, stringResource(R.string.groups_media)) { open(GroupPage.Media) }
                if (room.canInvite) {
                    InfoRow(R.drawable.line_icon_users, stringResource(R.string.groups_add_members)) { onAdd(true) }
                    InfoRow(R.drawable.line_icon_send, stringResource(R.string.groups_invite)) { onAdd(false) }
                }
            }
        }
        if (room.manages) {
            item { GroupSection(R.string.groups_permissions, ink.copy(alpha = .62f)) }
            item {
                InfoCard {
                    GroupSwitch(R.string.groups_allow_invites, room.membersCanInvite, !state.busy, theme.panelInk) { vm.settings(mapOf("membersCanInvite" to it)) }
                    GroupSwitch(R.string.groups_allow_writes, room.membersCanWrite, !state.busy, theme.panelInk) { vm.settings(mapOf("membersCanWrite" to it)) }
                    GroupSwitch(R.string.groups_allow_history, room.showHistory, !state.busy, theme.panelInk) { vm.settings(mapOf("showHistory" to it)) }
                }
            }
        }
        item { GroupSection(R.string.groups_privacy, ink.copy(alpha = .62f)) }
        item {
            InfoCard {
                InfoRow(R.drawable.line_icon_log_out, stringResource(if (room.mine == room.owner && room.members.size == 1)
                    R.string.groups_delete else R.string.groups_leave), danger = true) { panel = "leave" }
            }
        }
        state.writeFailure?.let { failure -> item { GroupStatus(stringResource(friendsFailureText(failure)), Modifier.padding(8.dp), ink = ink) } }
    }
    when (panel) {
        "rename" -> RenamePanel(room.name, onSave = vm::rename) { panel = null }
        "photo" -> ChatPanel({ panel = null }, "group-photo") {
            Text(stringResource(R.string.groups_photo), color = theme.panelInk, style = MoriTypography.h2)
            ChatAction(stringResource(R.string.groups_photo_choose)) {
                panel = null
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            if (room.photo != null) ChatAction(stringResource(R.string.groups_photo_remove), danger = true) { vm.photo(null); panel = null }
            ChatAction(stringResource(android.R.string.cancel)) { panel = null }
        }
        "theme" -> ThemeSheet(room.theme, onPick = vm::theme, onDismiss = { panel = null })
        "quick" -> EmojiPickerSheet(onPick = { vm.quick(it); panel = null }, onDismiss = { panel = null })
        "leave" -> LeavePanel(room, state, vm) { panel = null }
    }
}

@Composable
private fun QuickCircle(label: Int, icon: Int, ink: Color, onClick: () -> Unit) {
    val theme = LocalChatTheme.current
    val press = remember { MutableInteractionSource() }
    Column(Modifier.width(66.dp).moriPress(press).clickable(press, indication = null, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(48.dp).background(theme.panelSurface, CircleShape), contentAlignment = Alignment.Center) {
            Image(painterResource(icon), null, Modifier.size(21.dp), colorFilter = ColorFilter.tint(theme.panelInk))
        }
        Text(stringResource(label), color = ink, style = MoriTypography.caption, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun InfoCard(content: @Composable ColumnScope.() -> Unit) {
    val theme = LocalChatTheme.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(theme.panelSurface.copy(alpha = .94f))
        .padding(horizontal = 6.dp, vertical = 4.dp), content = content)
}

@Composable
private fun InfoRow(icon: Int?, label: String, value: String? = null, glyph: String? = null, danger: Boolean = false, onClick: () -> Unit) {
    val theme = LocalChatTheme.current
    val ink = if (danger) (if (theme.dark) Color(0xffffbab5) else Color(0xffa02e38)) else theme.panelInk
    val press = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).moriPress(press).clip(RoundedCornerShape(16.dp))
        .clickable(press, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(34.dp).background(ink.copy(alpha = .08f), CircleShape), contentAlignment = Alignment.Center) {
            if (glyph != null) Text(glyph, fontSize = 18.sp)
            else if (icon != null) Image(painterResource(icon), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(ink))
        }
        Text(label, Modifier.weight(1f), color = ink, style = MoriTypography.body)
        if (value != null) Text(value, color = ink.copy(alpha = .6f), style = MoriTypography.secondary, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp))
        if (!danger) Image(painterResource(R.drawable.line_icon_chevron_right), null, Modifier.size(15.dp),
            colorFilter = ColorFilter.tint(ink.copy(alpha = .45f)))
    }
}

@Composable
private fun RenamePanel(current: String, onSave: (String) -> Unit, close: () -> Unit) {
    val theme = LocalChatTheme.current
    var name by rememberSaveable { mutableStateOf(current) }
    ChatPanel(close, "group-rename") {
        Text(stringResource(R.string.groups_rename), color = theme.panelInk, style = MoriTypography.h2)
        GroupTextField(name, { if (it.length <= 60) name = it }, R.string.groups_name, ink = theme.panelInk, fill = theme.panelInk.copy(alpha = .06f))
        MoriSheetButton(stringResource(R.string.chat_style_save), { onSave(name); close() }, Modifier.fillMaxWidth(),
            enabled = name.isNotBlank() && name.trim() != current, prominent = true)
        ChatAction(stringResource(android.R.string.cancel), onClick = close)
    }
}

/**
 * Leaving: a member confirms (and may stop being re-added); the owner first hands the group to someone, or deletes it when
 * alone in it.
 */
@Composable
private fun LeavePanel(room: GroupRoom, state: GroupChatUi, vm: GroupChatViewModel, close: () -> Unit) {
    val theme = LocalChatTheme.current
    var block by rememberSaveable { mutableStateOf(false) }
    var heir by rememberSaveable { mutableStateOf<String?>(null) }
    val owner = room.mine == room.owner
    val alone = room.members.size == 1
    ChatPanel(close, "group-leave") {
        Text(stringResource(if (owner && alone) R.string.groups_delete else R.string.groups_leave), color = theme.panelInk, style = MoriTypography.h2)
        when {
            owner && alone -> Text(stringResource(R.string.groups_delete_detail), color = theme.panelInk, style = MoriTypography.body)
            owner -> {
                Text(stringResource(R.string.groups_choose_heir), color = theme.panelInk, style = MoriTypography.body)
                room.members.filter { it.uid != room.mine }.forEach { member ->
                    val chosen = heir == member.uid
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (chosen) theme.panelAccent.copy(alpha = .18f) else Color.Transparent)
                        .clickable(role = Role.RadioButton) { heir = member.uid }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FriendAvatar(state.nameOf(member.uid), state.profiles[member.uid]?.avatar, state.profiles[member.uid]?.avatarAt ?: 0L, 34.dp)
                        Text(state.nameOf(member.uid), Modifier.weight(1f), color = theme.panelInk, style = MoriTypography.body)
                        if (chosen) MoriSheetGlyph(SheetGlyph.Check, theme.panelAccent)
                    }
                }
            }
            else -> {
                Text(stringResource(R.string.groups_leave_detail), color = theme.panelInk, style = MoriTypography.body)
                GroupSwitch(R.string.groups_block_readd, block, !state.busy, theme.panelInk) { block = it }
            }
        }
        ChatAction(stringResource(if (owner && alone) R.string.groups_delete else R.string.groups_leave), danger = true,
            enabled = !state.busy && (!owner || alone || heir != null)) {
            when {
                owner && alone -> vm.ownerLeave(null)
                owner -> room.members.firstOrNull { it.uid == heir }?.let(vm::ownerLeave)
                else -> vm.leave(block)
            }
            close()
        }
        ChatAction(stringResource(android.R.string.cancel), onClick = close)
    }
}

/** Members: everyone or only the admins; roles shown as badges; a tap opens what I may do for that member. */
@Composable
private fun GroupMembersPage(vm: GroupChatViewModel, state: GroupChatUi, room: GroupRoom, ink: Color, onAdd: (Boolean) -> Unit) {
    val theme = LocalChatTheme.current
    var admins by rememberSaveable { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<GroupMember?>(null) }
    val shown = room.members.filter { !admins || it.uid == room.owner || it.uid in room.moderators }
        .sortedWith(compareBy<GroupMember> { if (it.uid == room.owner) 0 else if (it.uid in room.moderators) 1 else 2 }.thenBy { state.nameOf(it.uid) })
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MemberTab(stringResource(R.string.groups_members_all, room.members.size), !admins) { admins = false }
                MemberTab(stringResource(R.string.groups_admins, room.moderators.size + 1), admins) { admins = true }
            }
        }
        if (room.canInvite) item {
            InfoCard { InfoRow(R.drawable.line_icon_users, stringResource(R.string.groups_add_members)) { onAdd(true) } }
        }
        items(shown, key = { it.uid }) { member ->
            val name = state.nameOf(member.uid)
            val role = when (member.uid) {
                room.owner -> stringResource(R.string.groups_owner)
                in room.moderators -> stringResource(R.string.groups_moderator)
                else -> null
            }
            Row(Modifier.animateItem().fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { chosen = member }
                .padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box {
                    FriendAvatar(name, state.profiles[member.uid]?.avatar, state.profiles[member.uid]?.avatarAt ?: 0L, 46.dp)
                    if (member.uid == room.owner) Text("👑", Modifier.align(Alignment.BottomEnd), fontSize = 14.sp)
                }
                Column(Modifier.weight(1f)) {
                    Text(if (member.uid == room.mine) stringResource(R.string.groups_you_named, name) else name, color = ink,
                        style = MoriTypography.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = listOfNotNull(role, member.name.takeIf { it != name })
                    if (sub.isNotEmpty()) Text(sub.joinToString(" · "), color = ink.copy(alpha = .6f), style = MoriTypography.caption)
                }
                Image(painterResource(R.drawable.line_icon_more), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(ink.copy(alpha = .5f)))
            }
        }
    }
    chosen?.let { member -> MemberPanel(member, room, state, vm) { chosen = null } }
}

@Composable
private fun MemberTab(label: String, on: Boolean, onClick: () -> Unit) {
    val theme = LocalChatTheme.current
    Text(label, Modifier.clip(CircleShape).background(if (on) theme.panelAccent.copy(alpha = .22f) else theme.panelSurface)
        .clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        color = theme.panelInk, style = MoriTypography.secondary.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal))
}

/** What I may do for one member: their nickname; as owner, admin role and handing over; as an admin, removing them. */
@Composable
private fun MemberPanel(member: GroupMember, room: GroupRoom, state: GroupChatUi, vm: GroupChatViewModel, close: () -> Unit) {
    val theme = LocalChatTheme.current
    var step by remember { mutableStateOf("menu") }
    val name = state.nameOf(member.uid)
    val manages = room.manages && member.uid != room.mine && member.uid != room.owner &&
        (room.mine == room.owner || member.uid !in room.moderators)
    ChatPanel(close, "group-member") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FriendAvatar(name, state.profiles[member.uid]?.avatar, state.profiles[member.uid]?.avatarAt ?: 0L, 52.dp)
            Column {
                Text(name, color = theme.panelInk, style = MoriTypography.h2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (member.name != name) Text(member.name, color = theme.panelInk.copy(alpha = .65f), style = MoriTypography.caption)
            }
        }
        AnimatedContent(step, label = "memberStep") { now ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (now) {
                    "nick" -> NicknameEditor(state.nicknames[member.uid].orEmpty(), onSave = { vm.nickname(member, it); close() })
                    "transfer", "remove" -> {
                        Text(stringResource(if (now == "transfer") R.string.groups_transfer_detail else R.string.groups_remove_detail, name),
                            color = theme.panelInk, style = MoriTypography.body)
                        ChatAction(stringResource(if (now == "transfer") R.string.groups_transfer else R.string.groups_remove_member),
                            danger = true, enabled = !state.busy) {
                            if (now == "transfer") vm.transfer(member) else vm.remove(member)
                            close()
                        }
                    }
                    else -> {
                        ChatAction(stringResource(R.string.groups_set_nickname)) { step = "nick" }
                        if (room.mine == room.owner && member.uid != room.mine) {
                            ChatAction(stringResource(if (member.uid in room.moderators) R.string.groups_revoke_role else R.string.groups_promote),
                                enabled = !state.busy) { vm.moderator(member); close() }
                            ChatAction(stringResource(R.string.groups_transfer), enabled = !state.busy) { step = "transfer" }
                        }
                        if (manages) ChatAction(stringResource(R.string.groups_remove_member), danger = true, enabled = !state.busy) { step = "remove" }
                    }
                }
                ChatAction(stringResource(android.R.string.cancel), onClick = close)
            }
        }
    }
}

@Composable
private fun NicknameEditor(current: String, onSave: (String?) -> Unit) {
    val theme = LocalChatTheme.current
    var nick by rememberSaveable { mutableStateOf(current) }
    GroupTextField(nick, { if (it.length <= 40) nick = it }, R.string.groups_nickname, ink = theme.panelInk, fill = theme.panelInk.copy(alpha = .06f))
    MoriSheetButton(stringResource(R.string.chat_style_save), { onSave(nick) }, Modifier.fillMaxWidth(),
        enabled = nick.trim() != current && nick.isNotBlank(), prominent = true)
    if (current.isNotEmpty()) ChatAction(stringResource(R.string.groups_nickname_remove)) { onSave(null) }
}

@Composable
private fun GroupNicknamesPage(vm: GroupChatViewModel, state: GroupChatUi, room: GroupRoom, ink: Color) {
    var chosen by remember { mutableStateOf<GroupMember?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { GroupStatus(stringResource(R.string.groups_nicknames_hint), Modifier.padding(8.dp), ink = ink.copy(alpha = .7f)) }
        items(room.members, key = { it.uid }) { member ->
            val nick = state.nicknames[member.uid]
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { chosen = member }
                .padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FriendAvatar(member.name, state.profiles[member.uid]?.avatar, state.profiles[member.uid]?.avatarAt ?: 0L, 44.dp)
                Column(Modifier.weight(1f)) {
                    Text(nick ?: member.name, color = ink, style = MoriTypography.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (nick != null) member.name else stringResource(R.string.groups_set_nickname), color = ink.copy(alpha = .6f),
                        style = MoriTypography.caption)
                }
                Image(painterResource(R.drawable.line_icon_user_round_pen), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(ink.copy(alpha = .55f)))
            }
        }
    }
    chosen?.let { member ->
        val theme = LocalChatTheme.current
        ChatPanel({ chosen = null }, "group-nickname") {
            Text(stringResource(R.string.groups_set_nickname), color = theme.panelInk, style = MoriTypography.h2)
            Text(member.name, color = theme.panelInk.copy(alpha = .7f), style = MoriTypography.secondary)
            NicknameEditor(state.nicknames[member.uid].orEmpty(), onSave = { vm.nickname(member, it); chosen = null })
            ChatAction(stringResource(android.R.string.cancel)) { chosen = null }
        }
    }
}

/** Every photo sent in the loaded conversation, newest first, three to a row; a tap opens it full screen. */
@Composable
private fun GroupMediaPage(state: GroupChatUi, ink: Color) {
    val photos = remember(state.messages, state.hidden) { state.visible.filter { it.photo != null }.asReversed() }
    var viewing by remember { mutableStateOf<ByteArray?>(null) }
    if (photos.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            Text("🖼️", fontSize = 44.sp)
            Text(stringResource(R.string.groups_media_empty), color = ink.copy(alpha = .7f), style = MoriTypography.secondary, textAlign = TextAlign.Center)
        }
    } else LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), contentPadding = PaddingValues(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(photos, key = { it.id }) { post ->
            val image = rememberSharedPhoto(checkNotNull(post.photo))
            val label = stringResource(R.string.chat_photo)
            Box(Modifier.animateItem().aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(MoriColorPrimitives.softWarm)
                .clickable(role = Role.Image) { viewing = post.photo }.semantics { contentDescription = label }) {
                if (image != null) Image(image, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
        }
    }
    viewing?.let { ChatPhotoViewer(it) { viewing = null } }
}
