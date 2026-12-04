package com.mori.memorymap.feature.friends

import com.mori.memorymap.feature.onboarding.guideAnchor

import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.designsystem.moriEntrance
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import com.mori.memorymap.designsystem.MoriBottomSheet
import com.mori.memorymap.designsystem.MoriConfirmDialog
import com.mori.memorymap.designsystem.MoriSheetButton
import com.mori.memorymap.designsystem.MoriSheetIcon
import com.mori.memorymap.designsystem.SheetGlyph
import com.mori.memorymap.designsystem.MoriTileHue
import com.mori.memorymap.designsystem.MoriTileIcon
import com.mori.memorymap.designsystem.MoriIconTile
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mori.memorymap.R
import com.mori.memorymap.feature.memory.rememberSharedPhoto
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MORI_NOTICE_MILLIS
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriCoreButtonVariant
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriDestructiveButton
import com.mori.memorymap.designsystem.MoriNotice
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.designsystem.moriSkeleton
import androidx.compose.foundation.layout.height
import androidx.compose.ui.semantics.contentDescription
import com.mori.memorymap.feature.auth.AuthField
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.map.MainBottomNav
import com.mori.memorymap.feature.map.MainTab
import com.mori.memorymap.feature.map.reserveBottomNavSpace
import com.mori.memorymap.feature.memory.formatCaptureDay
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.settings.SettingsRowFallback
import com.mori.memorymap.feature.settings.SettingsRowView
import com.mori.memorymap.feature.settings.SettingsTopNavigation
import java.util.Locale
import kotlinx.coroutines.delay

/** The message of a failed Friends call, true to what happened (UI16 E). */
fun friendsFailureText(failure: CloudFailure): Int = when (failure) {
    CloudFailure.Offline -> R.string.friends_failure_offline
    CloudFailure.PermissionDenied -> R.string.friends_failure_denied
    CloudFailure.Other -> R.string.friends_failure_other
}

/** What entering a code led to (Invite sent 502:1130 / Invite expired 502:1170 / the form's own lines). */
fun redeemText(result: RedeemResult): Int = when (result) {
    is RedeemResult.Sent -> R.string.friends_redeem_sent_body
    RedeemResult.NotUsable -> R.string.friends_redeem_not_usable_body
    RedeemResult.Own -> R.string.friends_redeem_own
    RedeemResult.AlreadyFriends -> R.string.friends_redeem_already
    RedeemResult.Malformed -> R.string.friends_redeem_malformed
    is RedeemResult.Failed -> friendsFailureText(result.failure)
}

/** The invitation text includes a readable code for recipients who enter it manually. */
fun inviteMessage(code: String, template: String): String = String.format(Locale.ROOT, template, InviteCodes.display(code))

/** Frame of the Friends Support screens: Top navigation, scrolling content, optional footer. */
@Composable
internal fun FriendsFrame(
    title: String,
    onBack: () -> Unit,
    footer: (@Composable ColumnScope.(CoreBackdropHandle) -> Unit)? = null,
    content: @Composable ColumnScope.(CoreBackdropHandle) -> Unit,
) {
    val backdrop = rememberCoreBackdrop()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            SettingsTopNavigation(title, onBack)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) { content(backdrop) }
            if (footer != null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp)
                    .windowInsetsPadding(WindowInsets.navigationBars), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    footer(backdrop)
                }
            }
        }
    }
}

@Composable
internal fun Heading(text: String) {
    Text(text, Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
}

@Composable
internal fun Secondary(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
}

@Composable
internal fun Status(text: String) {
    Text(text, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        color = MoriColorPrimitives.warm, style = MoriTypography.secondary)
}

/** Title + Secondary line card (Friends / Requests info card, Remove confirmation cards): one accessible stop. */
@Composable
internal fun InfoCard(title: String, body: String, backdrop: CoreBackdropHandle) {
    GlassCard(backdrop) {
        Text(title, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
        Secondary(body)
    }
}

@Composable
internal fun GlassCard(backdrop: CoreBackdropHandle, modifier: Modifier = Modifier,
    body: @Composable ColumnScope.() -> Unit) {
    val content: @Composable BoxScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { body() }
    }
    val shape = RoundedCornerShape(MoriShapes.radius16)
    MoriCoreGlassPanel(CoreSurface.Elevated, backdrop, MoriShapes.radius16, unavailable = {
        Box(Modifier.matchParentSize().background(SettingsRowFallback, shape))
        content()
    }, modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, content = content)
}

@Composable
internal fun Button(label: String, backdrop: CoreBackdropHandle, primary: Boolean = true, enabled: Boolean = true,
    onClick: () -> Unit) {
    MoriCoreButton(label, onClick, backdrop, unavailable = {
        CoreUnavailableAction(label, MoriColorPrimitives.warm, onClick, enabled = enabled)
    }, Modifier.fillMaxWidth(), variant = if (primary) MoriCoreButtonVariant.Primary else MoriCoreButtonVariant.Secondary,
        enabled = enabled)
}

/** Avatar without a photo (31 Friends "N"): the first letter on a warm circle; the row carries the name. */
@Composable
internal fun Initial(name: String) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(MoriColorPrimitives.softWarm), contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).uppercase().ifEmpty { "?" }, color = MoriColorPrimitives.warm, style = MoriTypography.title)
    }
}

@Composable
internal fun LoadFailed(failure: CloudFailure, backdrop: CoreBackdropHandle, retry: () -> Unit) {
    Status(stringResource(friendsFailureText(failure)))
    Button(stringResource(R.string.friends_retry), backdrop, primary = false, onClick = retry)
}

@Composable
internal fun Thumbnail(bytes: ByteArray?, modifier: Modifier = Modifier) {
    val bitmap = rememberSharedPhoto(bytes)
    val shape = RoundedCornerShape(MoriShapes.radius20)
    Box(modifier.fillMaxWidth().aspectRatio(353f / 196f).clip(shape).background(MoriColorPrimitives.softWarm),
        contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (bytes == null) {
            Secondary(stringResource(R.string.friends_no_photo))
        }
    }
}

/**
 * UI17 F: rows of the size the answer will take while the server is asked (no jump when it arrives); read as one
 * "Đang tải…" stop.
 */
@Composable
internal fun LoadingRows() {
    val label = stringResource(R.string.friends_loading)
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(3) {
            Box(Modifier.fillMaxWidth().height(72.dp).moriSkeleton(RoundedCornerShape(MoriShapes.radius16)))
        }
    }
}

// ---------- 31 Friends ----------

/**
 * The Friends tab as a list of conversations (owner 2026-11-16: "like a messaging app, upgraded for Mori"): the newest
 * conversation first, each friend with their live photo, the last thing said or shared and when. A tap opens the chat at
 * once; everything about the friend (send a memory, close friend, live location, remove, block, report) is reached from
 * the chat's header. Shared memories live in the chat, no longer under the list. Requests and inviting stay on top.
 */
@Composable
internal fun FriendsScreen(
    viewModel: FriendsViewModel,
    onSelect: (MainTab) -> Unit,
    onInvite: () -> Unit,
    onRequests: () -> Unit,
    onFriend: (Friend) -> Unit,
    onGroups: (() -> Unit)? = null,
    onBlockFriend: (String) -> Unit = {},
    onManageBlocked: () -> Unit = {},
    /** Owner 2026-12-03 (messenger's long-press menu): the friend's page, where unfriending lives, and reporting. */
    onManageFriend: (String) -> Unit = {},
    onReportFriend: (String) -> Unit = {},
    onOpenMemoryFeed: (String) -> Unit = {},
    /** A Mori+ feature from the shelf on this screen (owner 2026-11-17). */
    onPlus: (com.mori.memorymap.feature.plus.PlusDestination) -> Unit = {},
    /** Owner 2026-12-03: groups live in this same chat list, as in a messenger; null hides them. */
    groups: GroupChatViewModel? = null,
    onOpenGroup: (String) -> Unit = {},
) {
    val state by viewModel.state.collectAsState()
    val rows by viewModel.rows.collectAsState()
    val reconnecting by viewModel.reconnecting.collectAsState()
    val folder by viewModel.folder.collectAsState()
    val activity by com.mori.memorymap.feature.control.NavBadgeActivity.state.collectAsState()
    var menu by remember { mutableStateOf<ConversationRow?>(null) }
    var delete by remember { mutableStateOf<ConversationRow?>(null) }
    val control by com.mori.memorymap.feature.control.AppControlStore.state.collectAsState()
    val groupsOn = groups != null && control.enabled(com.mori.memorymap.feature.control.CoreFeatureFlags.GROUP_CHATS)
    val groupState = groups?.state?.collectAsState()?.value
    var creating by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var heldGroup by remember { mutableStateOf<GroupRoom?>(null) }
    LaunchedEffect(groupState?.opened) {
        groupState?.opened?.let { id -> creating = false; groups?.opened(); onOpenGroup(id) }
    }
    val newGroup: (() -> Unit)? = if (groupsOn) ({ groups?.loadContacts(); creating = true }) else null
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    val backdrop = rememberCoreBackdrop()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        com.mori.memorymap.designsystem.MoriEntranceHost(once = "friends-chats") {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                .reserveBottomNavSpace().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val overview = (state as? Loaded.Ready)?.value
                // Owner 2026-12-03 redesign: a large title, what is unread, round actions with badges (FriendsInboxLook.kt).
                val unreadChats = rows.count { (activity.unreadByPair[it.friend.pairId] ?: 0) > 0 || it.options.markedUnread } +
                    (if (groupsOn) groupState?.rooms.orEmpty().count { room -> groupUnread(groupState?.previews?.get(room.id), room.mine,
                        groupState?.readUpTo?.get(room.id) ?: 0L, room.id in groupState?.unreadMarks.orEmpty()) } else 0)
                InboxTitle(unreadChats, overview?.requests?.count { it.incoming } ?: 0, onRequests, newGroup, onInvite)
                // Owner 2026-12-03 (a messenger's top row): "Nhóm mới", then the people I talk with most.
                FriendsFacesRow(rows.filter { it.options.folder(it.atMillis) == InboxFolder.Chats }, newGroup,
                    unread = { (activity.unreadByPair[it.friend.pairId] ?: 0) > 0 }) { row ->
                    viewModel.openConversation(row)
                    onFriend(row.friend)
                }
                com.mori.memorymap.feature.memory.PublishedMemoryRail(onOpenMemoryFeed)
                if (reconnecting) {
                    MoriSheetButton(stringResource(R.string.friends_retry_connection), viewModel::refresh,
                        Modifier.fillMaxWidth())
                }
                // Owner 2026-11-17: the Mori+ features made with friends, right here.
                if (overview?.friends?.isNotEmpty() == true && com.mori.memorymap.feature.plus.rememberPlusOn()) com.mori.memorymap.feature.plus.PlusShelf(R.string.plus_shelf_friends,
                    com.mori.memorymap.feature.plus.FriendsShelf, onPlus)
                when (val current = state) {
                    Loaded.Loading -> LoadingRows()
                    is Loaded.Failed -> LoadFailed(current.failure, backdrop, viewModel::refresh)
                    is Loaded.Ready -> if (current.value.conversations.isEmpty()) EmptyFriends(backdrop, onInvite)
                        else {
                            InboxSearch(viewModel.search, R.string.friends_search_name)
                            val query = viewModel.search.text.toString()
                            val matches = remember(rows, query, folder) {
                                filterConversations(rows.filter { it.options.folder(it.atMillis) == folder }, query)
                            }
                            var onlyGroups by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                            var onlyUnread by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                            val showGroups = groupsOn && folder == InboxFolder.Chats && groupState != null
                            val entries = remember(matches, groupState?.rooms, groupState?.previews, groupState?.pinnedRooms, groupState?.readUpTo,
                                groupState?.unreadMarks, query, showGroups, onlyGroups, onlyUnread, activity.unreadByPair) {
                                val rooms = if (showGroups) groupState?.rooms.orEmpty().filter { room ->
                                    !onlyUnread || groupUnread(groupState?.previews?.get(room.id), room.mine,
                                        groupState?.readUpTo?.get(room.id) ?: 0L, room.id in groupState?.unreadMarks.orEmpty())
                                } else emptyList()
                                val friends = matches.filter { row ->
                                    !onlyUnread || row.options.markedUnread || (activity.unreadByPair[row.friend.pairId] ?: 0) > 0
                                }
                                inboxEntries(if (showGroups && onlyGroups) emptyList() else friends, rooms, groupState?.previews.orEmpty(),
                                    groupState?.pinnedRooms.orEmpty(), query)
                            }
                            InboxChips {
                                val unreadCount = rows.count { (activity.unreadByPair[it.friend.pairId] ?: 0) > 0 || it.options.markedUnread }
                                InboxChip(stringResource(R.string.friends_filter_all), folder == InboxFolder.Chats && !onlyGroups && !onlyUnread) {
                                    onlyGroups = false; onlyUnread = false; viewModel.openFolder(InboxFolder.Chats)
                                }
                                InboxChip(stringResource(R.string.friends_filter_unread), onlyUnread && folder == InboxFolder.Chats, unreadCount) {
                                    if (folder != InboxFolder.Chats) viewModel.openFolder(InboxFolder.Chats); onlyUnread = !onlyUnread; onlyGroups = false
                                }
                                if (groupsOn && groupState?.rooms?.isNotEmpty() == true) InboxChip(stringResource(R.string.groups_filter),
                                    onlyGroups && folder == InboxFolder.Chats) {
                                    if (folder != InboxFolder.Chats) viewModel.openFolder(InboxFolder.Chats); onlyGroups = !onlyGroups; onlyUnread = false
                                }
                                for (group in listOf(InboxFolder.Archived, InboxFolder.Restricted)) {
                                    if (folder == group || rows.any { it.options.folder(it.atMillis) == group }) {
                                        InboxChip(stringResource(if (group == InboxFolder.Archived) R.string.chat_archived else R.string.chat_restricted),
                                            folder == group) { onlyGroups = false; onlyUnread = false; viewModel.openFolder(group) }
                                    }
                                }
                            }
                            if (showGroups) groupState?.invitations?.forEach { invite ->
                                GroupInviteCard(invite, groupState.busy) { accept -> groups?.respond(invite, accept) }
                            }
                            if (entries.isEmpty()) Status(stringResource(if (query.isBlank()) R.string.chat_folder_empty else R.string.friends_search_empty))
                            else Conversations(entries, groupState, onFriend = { row ->
                                viewModel.openConversation(row)
                                onFriend(row.friend)
                            }, onOptions = { menu = it }, onGroup = { onOpenGroup(it.id) }, onGroupOptions = { heldGroup = it })
                        }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter)) {
            MainBottomNav(MainTab.Friends, onSelect)
        }
        if (groups != null && groupState != null) androidx.compose.animation.AnimatedVisibility(creating,
            enter = androidx.compose.animation.slideInVertically { it / 3 } + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.slideOutVertically { it / 3 } + androidx.compose.animation.fadeOut()) {
            GroupPeoplePicker(groupState, PickerMode.Create, groups::loadContacts, onClose = { groups.clearNotice(); creating = false },
                onSubmit = groups::create)
        }
    }
    heldGroup?.let { room ->
        val g = groupState ?: return@let
        GroupRoomOptions(room, pinned = room.id in g.pinnedRooms,
            unread = groupUnread(g.previews[room.id], room.mine, g.readUpTo[room.id] ?: 0L, room.id in g.unreadMarks),
            onPin = { groups?.togglePin(room) }, onUnread = { groups?.markUnread(room, it) }, onLeave = { groups?.leaveFromInbox(room) },
            close = { heldGroup = null })
    }
    menu?.let { row ->
        val unread = row.options.markedUnread || (activity.unreadByPair[row.friend.pairId] ?: 0) > 0
        ConversationOptionsSheet(row, unread, onDismiss = { menu = null }, onOption = { setting, set ->
            menu = null
            if (setting == InboxOption.Delete) delete = row else viewModel.changeOption(row, setting, set)
        }, onBlock = {
            menu = null
            if (row.friend.chatAccess == ChatAccess.BlockedByMe) onManageBlocked() else onBlockFriend(row.friend.pairId)
        }, onProfile = { menu = null; onManageFriend(row.friend.pairId) },
            onReport = { menu = null; onReportFriend(row.friend.pairId) })
    }
    delete?.let { row ->
        MoriConfirmDialog(stringResource(R.string.chat_delete_thread), stringResource(R.string.chat_delete_thread_body),
            stringResource(R.string.chat_delete_thread), stringResource(android.R.string.cancel),
            onConfirm = { delete = null; viewModel.changeOption(row, InboxOption.Delete, true) },
            onDismiss = { delete = null }, destructive = true)
    }
}

@Composable
private fun ConversationOptionsSheet(row: ConversationRow, unread: Boolean, onDismiss: () -> Unit,
    onOption: (InboxOption, Boolean) -> Unit, onBlock: () -> Unit, onProfile: () -> Unit = {}, onReport: () -> Unit = {}) {
    val opts = row.options
    val archived = opts.archivedAt > 0 && (row.atMillis ?: 0L) <= opts.archivedAt
    MoriBottomSheet(onDismiss) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            FriendAvatar(row.name, row.avatar, row.avatarAt, 42.dp)
            Column(Modifier.weight(1f)) {
                Text(row.name, color = MoriColorPrimitives.globalText, style = MoriTypography.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.chat_inbox_options), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
            }
            MoriSheetIcon(stringResource(android.R.string.cancel), SheetGlyph.Close, onDismiss)
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)
            .padding(bottom = 13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            InboxAction(R.string.friends_view_profile, R.drawable.line_icon_user_round, MoriTileHue.Azure, onClick = onProfile)
            InboxAction(if (opts.pinned) R.string.chat_unpin_thread else R.string.chat_pin_thread, R.drawable.line_icon_map_pin,
                MoriTileHue.Violet) { onOption(InboxOption.Pin, !opts.pinned) }
            InboxAction(if (archived) R.string.chat_unarchive else R.string.chat_archived, R.drawable.line_icon_hard_drive,
                MoriTileHue.Azure) { onOption(InboxOption.Archive, !archived) }
            InboxAction(if (opts.muted) R.string.chat_unmute else R.string.chat_mute, R.drawable.line_icon_bell,
                MoriTileHue.Gold) { onOption(InboxOption.Mute, !opts.muted) }
            InboxAction(if (unread) R.string.chat_mark_read else R.string.chat_mark_unread, R.drawable.chat_reply_arrow,
                MoriTileHue.Mint) { onOption(InboxOption.Unread, !unread) }
            InboxAction(if (opts.restricted) R.string.chat_unrestrict else R.string.chat_restrict, R.drawable.line_icon_shield_check,
                MoriTileHue.Slate) { onOption(InboxOption.Restrict, !opts.restricted) }
            if (row.friend.chatAccess != ChatAccess.Unavailable) InboxAction(
                if (row.friend.chatAccess == ChatAccess.BlockedByMe) R.string.safety_unblock else R.string.safety_block_action,
                R.drawable.line_icon_lock, MoriTileHue.Coral, onClick = onBlock)
            InboxAction(R.string.friends_report_short, R.drawable.line_icon_shield_check, MoriTileHue.Coral, onClick = onReport)
            // Unfriending is confirmed on the friend's page (FriendManage), like a messenger's "Hủy kết bạn".
            InboxAction(R.string.friends_unfriend, R.drawable.line_icon_log_out, MoriTileHue.Danger, onClick = onProfile)
            InboxAction(R.string.chat_delete_thread, R.drawable.line_icon_trash_2, MoriTileHue.Danger) {
                onOption(InboxOption.Delete, true)
            }
        }
    }
}

@Composable
private fun InboxAction(label: Int, icon: Int, hue: MoriTileHue, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(15.dp)
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).moriPress(interaction).clip(shape)
        .background(MoriColorPrimitives.surface).clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
        .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        MoriIconTile(MoriTileIcon(icon, hue), useFeatureColour = true, interaction = interaction)
        Text(stringResource(label), color = if (hue == MoriTileHue.Danger) hue.featureInk else MoriColorPrimitives.globalText,
            style = MoriTypography.body)
    }
}

/** "Bạn bè", the requests chip (with a dot while one waits) and the round invite button. */
@Composable
private fun FriendsHeader(waiting: Int, backdrop: CoreBackdropHandle, onRequests: () -> Unit, onInvite: () -> Unit,
    onNewGroup: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.friends_chats_title), Modifier.weight(1f).semantics { heading() },
            color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
        val chip = stringResource(R.string.friends_requests_chip, waiting)
        val chipContent: @Composable BoxScope.() -> Unit = {
            Row(Modifier.align(Alignment.Center).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (waiting > 0) Box(Modifier.size(8.dp).background(MoriColorPrimitives.warm, CircleShape))
                Text(chip, color = MoriColorPrimitives.globalText, style = MoriTypography.caption, maxLines = 1)
            }
        }
        MoriCoreGlassPanel(CoreSurface.Soft, backdrop, MoriShapes.radius999, unavailable = { chipContent() },
            Modifier.heightIn(min = 44.dp).guideAnchor(R.string.guide_friend_requests)
                .clickable(role = Role.Button, onClick = onRequests), content = chipContent)
        if (onNewGroup != null) {
            val label = stringResource(R.string.groups_new)
            val groupPress = remember { MutableInteractionSource() }
            Box(Modifier.size(44.dp).moriPress(groupPress).background(MoriColorPrimitives.surface, CircleShape)
                .clickable(groupPress, indication = null, role = Role.Button, onClick = onNewGroup)
                .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.line_icon_user_round_pen), null, Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(MoriColorPrimitives.deepWarm))
            }
        }
        val invite = stringResource(R.string.friends_invite)
        val press = remember { MutableInteractionSource() }
        Box(Modifier.size(44.dp).moriPress(press).background(Brush.linearGradient(listOf(MoriColorPrimitives.gold,
            MoriColorPrimitives.orange, MoriColorPrimitives.pink)), CircleShape)
            .guideAnchor(R.string.guide_friend_invite, R.string.guide_friend_invite_body)
            .clickable(press, indication = null, role = Role.Button, onClick = onInvite)
            .semantics { contentDescription = invite }, contentAlignment = Alignment.Center) {
            Text("+", color = Color.White, style = MoriTypography.title)
        }
    }
}

/** The conversations on one card with a shared trailing edge for the timestamps and unread counts. */
@Composable
private fun Conversations(rows: List<InboxEntry>, groups: GroupChatUi?, onFriend: (ConversationRow) -> Unit, onOptions: (ConversationRow) -> Unit,
    onGroup: (GroupRoom) -> Unit, onGroupOptions: (GroupRoom) -> Unit) {
    val activity by com.mori.memorymap.feature.control.NavBadgeActivity.state.collectAsState()
    val zone = remember { java.time.ZoneId.systemDefault() }
    val today = remember { java.time.LocalDate.now() }
    val yesterday = stringResource(R.string.friends_time_yesterday)
    val weekdays = androidx.compose.ui.res.stringArrayResource(R.array.friends_weekdays).toList()
    val shown = remember { HashSet<String>() }
    com.mori.memorymap.designsystem.MoriStaticGlass(MoriShapes.radius24, Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            rows.forEachIndexed { index, entry ->
                val key = if (entry is InboxEntry.Group) "g" + entry.room.id else "f" + (entry as InboxEntry.OneToOne).row.friend.pairId
                androidx.compose.runtime.key(key) { Box(Modifier.inboxRise(key, index, shown)) {
                    when (entry) {
                        is InboxEntry.OneToOne -> { val row = entry.row
                            ConversationItem(row, conversationTime(row.atMillis, zone, today, yesterday, weekdays),
                                activity.unreadByPair[row.friend.pairId] ?: 0, onOpen = { onFriend(row) }, onOptions = { onOptions(row) }) }
                        is InboxEntry.Group -> if (groups != null) GroupInboxItem(entry.room, groups,
                            conversationTime(groups.previews[entry.room.id]?.sentAt, zone, today, yesterday, weekdays),
                            onOpen = { onGroup(entry.room) }, onOptions = { onGroupOptions(entry.room) })
                    }
                } }
            }
        }
    }
}

@Composable
private fun ConversationItem(row: ConversationRow, time: String, unread: Int, onOpen: () -> Unit, onOptions: () -> Unit) {
    val preview = when (val p = row.preview) {
        is ConversationPreview.Text -> if (p.fromMe) stringResource(R.string.friends_preview_you, p.text) else p.text
        is ConversationPreview.Recalled -> stringResource(R.string.chat_recalled)
        is ConversationPreview.Voice -> stringResource(if (p.fromMe) R.string.chat_mine else R.string.chat_theirs, stringResource(R.string.chat_voice))
        is ConversationPreview.Photo -> stringResource(if (p.fromMe) R.string.friends_preview_photo_mine else R.string.friends_preview_photo)
        is ConversationPreview.Memory -> p.title?.let { stringResource(R.string.friends_preview_memory_title, it) }
            ?: stringResource(R.string.friends_preview_memory)
        ConversationPreview.None -> stringResource(R.string.friends_preview_none)
    }
    val label = listOf(
        stringResource(R.string.friends_open_chat, row.name, preview),
        time,
        if (unread > 0) pluralStringResource(R.plurals.friends_unread_count, unread, unread) else "",
    ).filter(String::isNotEmpty).joinToString(". ")
    val highlighted = unread > 0 || row.options.markedUnread
    val optionsLabel = stringResource(R.string.chat_inbox_options)
    val press = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().moriPress(press)
        .combinedClickable(press, indication = null, role = Role.Button, onClick = onOpen, onLongClickLabel = optionsLabel,
            onLongClick = onOptions)
        .semantics { contentDescription = label; customActions = listOf(CustomAccessibilityAction(optionsLabel) { onOptions(); true }) }
        .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FriendAvatar(row.name, row.avatar, row.avatarAt, 54.dp, ring = row.birthdayToday, birthday = row.birthdayToday)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(row.name, Modifier.weight(1f, fill = false), color = MoriColorPrimitives.globalText,
                    style = MoriTypography.title, fontWeight = if (highlighted) FontWeight.Bold else null,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (row.friend.plus) com.mori.memorymap.designsystem.MoriPlusBadge()
                if (row.friend.closeFriend) CloseFriendStar()
                if (row.options.pinned) Image(painterResource(R.drawable.line_icon_map_pin), stringResource(R.string.chat_pinned_thread),
                    Modifier.size(14.dp), colorFilter = ColorFilter.tint(MoriColorPrimitives.deepWarm))
            }
            Text(preview, color = when {
                highlighted -> MoriColorPrimitives.globalText
                row.preview is ConversationPreview.None -> MoriColorPrimitives.warm
                else -> MoriColorPrimitives.globalSecondaryText
            }, style = MoriTypography.secondary, fontWeight = if (highlighted) FontWeight.Bold else null,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (time.isNotEmpty() || highlighted) Column(
            Modifier.align(Alignment.Top), horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (time.isNotEmpty()) Text(time, color = MoriColorPrimitives.globalSecondaryText,
                style = MoriTypography.caption.copy(fontFeatureSettings = "tnum"), textAlign = TextAlign.End, maxLines = 1)
            UnreadPill(if (highlighted) unread else 0)
            if (highlighted && unread == 0) Box(Modifier.size(9.dp).background(InboxAccent, CircleShape))
        }
    }
}

/** No friend yet: a warm illustration, one line, and the invite button. */
@Composable
private fun EmptyFriends(backdrop: CoreBackdropHandle, onInvite: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.moriEntrance(com.mori.memorymap.designsystem.EntranceStyle.Pop).size(120.dp)
            .background(Brush.linearGradient(listOf(MoriColorPrimitives.gold.copy(alpha = 0.35f), MoriColorPrimitives.pink.copy(alpha = 0.35f))), CircleShape),
            contentAlignment = Alignment.Center) {
            Text("💬", style = androidx.compose.ui.text.TextStyle(fontSize = 52.sp))
        }
        Text(stringResource(R.string.friends_chats_empty_title), Modifier.moriEntrance().semantics { heading() },
            color = MoriColorPrimitives.globalText, style = MoriTypography.h2, textAlign = TextAlign.Center)
        Text(stringResource(R.string.friends_empty), Modifier.moriEntrance(), color = MoriColorPrimitives.globalSecondaryText,
            style = MoriTypography.secondary, textAlign = TextAlign.Center)
        Box(Modifier.moriEntrance()) { Button(stringResource(R.string.friends_invite), backdrop, onClick = onInvite) }
    }
}
