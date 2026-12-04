package com.mori.memorymap.feature.friends

import android.content.ClipData
import android.content.ClipboardManager
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import com.mori.memorymap.feature.memory.rememberSharedPhoto
import com.mori.memorymap.feature.onboarding.calmBackground
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The pages inside one group: the conversation and what its header opens. */
internal enum class GroupPage { Chat, Info, Members, Media, Nicknames }

/** One line of the conversation. */
internal sealed interface GroupLine {
    val key: String
    data class Day(val at: Long) : GroupLine { override val key get() = "d$at" }
    data class Event(val text: Int, val who: String, val at: Long) : GroupLine { override val key get() = "e$text$who$at" }
    data class Post(val message: GroupMessage, val first: Boolean, val last: Boolean, val seen: List<String>) : GroupLine {
        override val key get() = message.id
    }
}

private const val CLUSTER_MILLIS = 3 * 60_000L
private const val GAP_MILLIS = 60 * 60_000L

/**
 * The conversation's lines, oldest first: a time line after an hour's quiet, who joined (from each member's join time),
 * and the messages, grouped while one person writes within three minutes (first/last of a group shape the bubble). Pure.
 */
internal fun groupLines(messages: List<GroupMessage>, room: GroupRoom, seen: Map<String, List<String>>, complete: Boolean): List<GroupLine> {
    val joins = room.members.filter { it.uid != room.owner }
        .map { GroupLine.Event(R.string.groups_event_joined, it.uid, it.joinedAt.toDate().time) }
        .filter { it.at - room.createdAt >= 60_000L }
    val created = if (complete) listOf(GroupLine.Event(R.string.groups_event_created, room.owner, room.createdAt)) else emptyList()
    val events = (created + joins).filter { complete || (messages.isNotEmpty() && it.at >= messages.first().sentAt) }.sortedBy { it.at }
    val out = ArrayList<GroupLine>(messages.size + events.size + 8)
    var e = 0
    var previous: GroupMessage? = null
    var lastStamp = Long.MIN_VALUE
    fun gap(at: Long) = lastStamp == Long.MIN_VALUE || at - lastStamp > GAP_MILLIS
    messages.forEachIndexed { i, m ->
        var broke = false
        while (e < events.size && events[e].at <= m.sentAt) {
            val event = events[e++]
            if (gap(event.at)) out += GroupLine.Day(event.at)
            out += event
            lastStamp = event.at
            broke = true
        }
        if (gap(m.sentAt)) { out += GroupLine.Day(m.sentAt); broke = true }
        lastStamp = m.sentAt
        val next = messages.getOrNull(i + 1)
        val last = next == null || next.uid != m.uid || next.sentAt - m.sentAt > CLUSTER_MILLIS ||
            (e < events.size && events[e].at <= next.sentAt)
        val first = broke || previous == null || previous.uid != m.uid || m.sentAt - previous.sentAt > CLUSTER_MILLIS
        out += GroupLine.Post(m, first, last, seen[m.id].orEmpty())
        previous = m
    }
    while (e < events.size) {
        val event = events[e++]
        if (gap(event.at)) out += GroupLine.Day(event.at)
        out += event
        lastStamp = event.at
    }
    return out
}

/**
 * One group conversation (owner 2026-12-03, after a messenger's group chat): the group's face, name and members in the
 * header (a tap opens the group's page), the pinned message, the messages in the group's theme with names, faces, replies,
 * reactions, photos, polls and "Đã xem", and a composer that sends the group's quick reaction when empty.
 */
@Composable
internal fun GroupThreadScreen(vm: GroupChatViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsState()
    val room = state.room
    val theme = chatTheme(room?.theme)
    var page by rememberSaveable { mutableStateOf(GroupPage.Chat) }
    var picker by rememberSaveable { mutableStateOf<PickerMode?>(null) }
    LaunchedEffect(state.left) { if (state.left) onBack() }
    BackHandler(enabled = page != GroupPage.Chat && picker == null) {
        page = if (page == GroupPage.Info) GroupPage.Chat else GroupPage.Info
    }
    CompositionLocalProvider(LocalChatTheme provides theme) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.matchParentSize().then(if (theme.background.isEmpty()) Modifier.calmBackground()
                else Modifier.background(Brush.verticalGradient(theme.background))))
            AnimatedContent(page, label = "groupPage", transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                (slideInHorizontally(spring(stiffness = 500f)) { if (forward) it / 3 else -it / 3 } + fadeIn(tween(180)))
                    .togetherWith(slideOutHorizontally(spring(stiffness = 500f)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(140)))
            }) { shown ->
                when {
                    shown == GroupPage.Chat || room == null -> GroupConversation(vm, state, theme, onBack, onInfo = { page = GroupPage.Info })
                    else -> GroupInfoPages(vm, state, room, shown, open = { page = it },
                        onAdd = { direct -> vm.loadContacts(); picker = if (direct) PickerMode.Add else PickerMode.Invite })
                }
            }
            GroupToast(state)
            AnimatedVisibility(picker != null && room != null, enter = slideInVertically { it / 3 } + fadeIn(),
                exit = androidx.compose.animation.slideOutVertically { it / 3 } + fadeOut()) {
                val mode = picker ?: PickerMode.Add
                if (room != null) GroupPeoplePicker(state, mode, vm::loadContacts, onClose = { vm.clearNotice(); picker = null },
                    onSubmit = { _, selected -> if (mode == PickerMode.Add) vm.add(selected) else vm.invite(selected) },
                    exclude = room.members.mapTo(hashSetOf()) { it.uid })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupConversation(vm: GroupChatViewModel, state: GroupChatUi, theme: ChatTheme, onBack: () -> Unit, onInfo: () -> Unit) {
    val room = state.room
    val ink = if (theme.dark) Color.White else MoriColorPrimitives.globalText
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var hit by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf<GroupMessage?>(null) }
    var details by remember { mutableStateOf<GroupMessage?>(null) }
    var forwarding by remember { mutableStateOf<GroupMessage?>(null) }
    var polling by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<ByteArray?>(null) }
    var burst by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var rain by remember { mutableStateOf<Pair<WordEffect, Int>?>(null) }
    var lit by remember { mutableStateOf<String?>(null) }
    val glow = remember { Animatable(0f) }
    val list = rememberLazyListState()
    val messages = state.visible
    val seen = remember(messages, state.reads, room?.members) {
        if (room == null) emptyMap() else seenBy(messages, state.reads, room.members.map { it.uid }, room.mine)
    }
    val lines = remember(messages, room, seen) {
        if (room == null) emptyList() else groupLines(messages, room, seen, complete = state.messages.size < 100)
    }
    val reversed = remember(lines) { lines.asReversed() }
    val names = remember(room, state.nicknames) { room?.members?.map { state.nameOf(it.uid) }.orEmpty() }
    val matches = remember(messages, query, searching) {
        if (!searching || query.isBlank()) emptyList()
        else messages.filter { foldWords(query) in foldWords(it.body) }.map { it.id }.asReversed()
    }
    fun react(post: GroupMessage, emoji: String) {
        if (post.reactions[room?.mine] != emoji) burst = emoji to ((burst?.second ?: 0) + 1)
        vm.react(post, emoji)
    }
    fun jump(id: String) {
        val index = reversed.indexOfFirst { it.key == id }
        if (index < 0) return
        scope.launch {
            list.animateScrollToItem(index, -120)
            lit = id
            glow.snapTo(1f)
            delay(700)
            glow.animateTo(0f, tween(500))
            lit = null
        }
    }
    LaunchedEffect(hit, matches) { matches.getOrNull(hit)?.let(::jump) }
    // The newest message: follow it while at the bottom (or when it is mine), else count it on the "new" pill.
    val atBottom by remember { derivedStateOf { list.firstVisibleItemIndex <= 1 } }
    var unseenNew by remember { mutableIntStateOf(0) }
    val known = remember { HashSet<String>() }
    var primed by remember { mutableStateOf(false) }
    val newest = messages.lastOrNull()
    LaunchedEffect(newest?.id) {
        if (newest == null) return@LaunchedEffect
        if (!primed) { messages.forEach { known += it.id }; primed = true; return@LaunchedEffect }
        val fresh = messages.filter { it.id !in known }
        fresh.forEach { known += it.id }
        fresh.lastOrNull { !it.pending || it.uid == room?.mine }?.let { m ->
            wordEffectOf(m.body, emptyList())?.let { rain = it to ((rain?.second ?: 0) + 1) }
        }
        if (atBottom || newest.uid == room?.mine) list.animateScrollToItem(0) else unseenNew += fresh.count { it.uid != room?.mine }
    }
    LaunchedEffect(atBottom, newest?.id) { if (atBottom) { unseenNew = 0; vm.seen() } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val bytes = withContext(Dispatchers.IO) { chatPhotoBytes(context, uri) }
            if (bytes != null) vm.sendPhoto(bytes) else vm.photoFailed()
        }
    }
    ThemeDrift(theme, Modifier.fillMaxSize())
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        AnimatedContent(searching, label = "groupHeader") { find ->
            if (find) GroupSearchHeader(query, { query = it; hit = 0 }, matches.size, hit, ink,
                onPrevious = { if (hit < matches.lastIndex) hit++ }, onNext = { if (hit > 0) hit-- },
                onClose = { searching = false; query = "" })
            else GroupHeader(room, state, ink, onBack, onInfo, onSearch = { searching = true; hit = 0 })
        }
        val pinned = room?.pinned?.let { id -> messages.firstOrNull { it.id == id } }
        AnimatedVisibility(pinned != null && !searching, enter = expandVertically(MoriMotion.stiff()) + fadeIn(),
            exit = shrinkVertically(MoriMotion.stiff()) + fadeOut()) {
            if (pinned != null && room != null) PinnedBanner(pinned, state, theme, onOpen = { jump(pinned.id) },
                onUnpin = if (room.manages) vm::unpin else null)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.loading -> GroupLoading()
                room == null -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GroupStatus(stringResource(friendsFailureText(state.failure ?: com.mori.memorymap.feature.cloud.CloudFailure.PermissionDenied)), ink = ink)
                    MoriSheetButton(stringResource(R.string.friends_retry), vm::refresh, Modifier.fillMaxWidth())
                }
                messages.isEmpty() -> GroupWelcome(room, state, ink)
                else -> {
                    val first = remember { messages.mapTo(HashSet()) { it.id } }
                    LazyColumn(Modifier.fillMaxSize(), state = list, reverseLayout = true,
                        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 8.dp)) {
                        items(reversed, key = { it.key }, contentType = { it::class }) { line ->
                            Box(Modifier.animateItem()) {
                                when (line) {
                                    is GroupLine.Day -> Text(dayLabel(line.at), Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                        color = ink.copy(alpha = .6f), style = MoriTypography.caption, textAlign = TextAlign.Center)
                                    is GroupLine.Event -> Text(stringResource(line.text, state.nameOf(line.who)),
                                        Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 24.dp),
                                        color = ink.copy(alpha = .6f), style = MoriTypography.caption, textAlign = TextAlign.Center)
                                    is GroupLine.Post -> {
                                        val glowing = if (line.key == lit) Modifier.drawBehind {
                                            drawRoundRect(theme.panelAccent.copy(alpha = .22f * glow.value), cornerRadius = CornerRadius(20.dp.toPx()))
                                        } else Modifier
                                        GroupBubble(line, room, state, theme, names, fresh = line.key !in first,
                                            searched = if (searching) query else "", modifier = glowing,
                                            onReply = { if (room.canWrite) vm.reply(line.message) },
                                            onMenu = { menu = line.message },
                                            onQuick = { react(line.message, "❤️") },
                                            onQuote = { line.message.replyTo?.let(::jump) },
                                            onReactions = { details = line.message },
                                            onPhoto = { viewing = line.message.photo },
                                            onVote = { option -> vm.vote(line.message, option) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            DownPill(!atBottom && messages.isNotEmpty(), unseenNew, theme, Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)) {
                scope.launch { list.animateScrollToItem(0) }
            }
        }
        state.writeFailure?.let {
            Text(stringResource(friendsFailureText(it)), Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }, color = if (theme.dark) Color(0xffffbab5) else MoriColorPrimitives.warm,
                style = MoriTypography.caption)
        }
        if (room != null) {
            if (room.canWrite) GroupComposer(vm, state, room, theme, names, onPhoto = {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, onPoll = { polling = true }, onQuick = { burst = room.quick to ((burst?.second ?: 0) + 1) })
            else Text(stringResource(if (room.awaitingMember) R.string.groups_minimum_before_chat else R.string.groups_write_restricted),
                Modifier.fillMaxWidth().navigationBarsPadding().padding(14.dp).clip(RoundedCornerShape(18.dp))
                    .background(theme.panelSurface).padding(14.dp).semantics { liveRegion = LiveRegionMode.Polite },
                color = theme.panelInk, style = MoriTypography.secondary, textAlign = TextAlign.Center)
        }
    }
    WordRain(rain?.first, rain?.second ?: 0, Modifier.fillMaxSize())
    ReactionBurst(burst, Modifier.fillMaxSize())
    if (room != null) {
        menu?.let { post ->
            GroupMessageMenu(post, room, state, onReact = { react(post, it) }, onReply = { vm.reply(post) },
                onCopy = {
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Mori", post.body))
                    vm.notify(GroupNotice.Copied)
                },
                onForward = { vm.loadForwardTargets(); forwarding = post }, onPin = { if (room.pinned == post.id) vm.unpin() else vm.pin(post) },
                onEdit = { vm.edit(post) }, onRecall = { vm.delete(post) }, onHide = { vm.hideForMe(post) },
                close = { menu = null })
        }
        details?.let { post ->
            val current = state.messages.firstOrNull { it.id == post.id } ?: post
            GroupReactionDetails(current, room, state, onRemoveMine = { vm.react(current, null) }) { details = null }
        }
        forwarding?.let { post -> GroupForwardSheet(post, state, onSend = { vm.forward(post, it) }) { forwarding = null } }
        if (polling) GroupPollSheet(onCreate = vm::sendPoll) { polling = false }
    }
    viewing?.let { ChatPhotoViewer(it) { viewing = null } }
}

/** "Xuống tin mới nhất" (with the count of new messages) springing up while I read older ones. */
@Composable
private fun DownPill(visible: Boolean, unseenNew: Int, theme: ChatTheme, modifier: Modifier, onClick: () -> Unit) {
    AnimatedVisibility(visible, modifier, enter = scaleIn(spring(dampingRatio = .6f, stiffness = 600f)) + fadeIn(), exit = scaleOut() + fadeOut()) {
        val label = if (unseenNew > 0) stringResource(R.string.groups_new_messages, unseenNew) else stringResource(R.string.groups_to_latest)
        val press = remember { MutableInteractionSource() }
        Row(Modifier.moriPress(press).clip(CircleShape).background(theme.panelSurface).border(1.dp, theme.panelAccent.copy(alpha = .3f), CircleShape)
            .clickable(press, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(painterResource(R.drawable.line_icon_chevron_right), null, Modifier.size(16.dp).graphicsLayer { rotationZ = 90f },
                colorFilter = ColorFilter.tint(theme.panelInk))
            if (unseenNew > 0) Text(label, color = theme.panelInk, style = MoriTypography.caption)
        }
    }
}

@Composable
private fun GroupHeader(room: GroupRoom?, state: GroupChatUi, ink: Color, onBack: () -> Unit, onInfo: () -> Unit, onSearch: () -> Unit) {
    val title = room?.let { groupTitle(it) { m -> state.nameOf(m.uid) } } ?: stringResource(R.string.groups_title)
    val press = remember { MutableInteractionSource() }
    val info = stringResource(R.string.groups_info)
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        val back = stringResource(R.string.action_back)
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = back },
            contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.chat_arrow_back), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(ink))
        }
        Row(Modifier.weight(1f).moriPress(press).clip(RoundedCornerShape(16.dp))
            .clickable(press, indication = null, enabled = room != null, role = Role.Button, onClick = onInfo)
            .semantics { contentDescription = "$title. $info" }.padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (room != null) GroupAvatar(room, state.profiles, 42.dp, ring = LocalChatTheme.current.panelSurface)
            Column(Modifier.weight(1f, fill = false)) {
                Text(title, color = ink, style = MoriTypography.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (room != null) Text(groupMemberLabel(room), color = ink.copy(alpha = .65f), style = MoriTypography.caption, maxLines = 1)
            }
        }
        if (room != null) {
            GroupRoundIcon(stringResource(R.string.groups_search), R.drawable.line_icon_search, onSearch, ink = ink)
            GroupRoundIcon(info, R.drawable.line_icon_info, onInfo, ink = ink)
        }
    }
}

@Composable
private fun GroupSearchHeader(query: String, change: (String) -> Unit, count: Int, hit: Int, ink: Color, onPrevious: () -> Unit,
    onNext: () -> Unit, onClose: () -> Unit) {
    val theme = LocalChatTheme.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        GroupSearchPill(query, change, R.string.groups_search, Modifier.weight(1f), fill = theme.panelSurface, ink = theme.panelInk)
        if (query.isNotBlank()) Text(if (count == 0) "0/0" else "${hit + 1}/$count", color = ink, style = MoriTypography.caption,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        GroupRoundIcon(stringResource(R.string.groups_search_older), R.drawable.line_icon_chevron_right, onPrevious, ink = ink,
            enabled = hit < count - 1, rotation = -90f)
        GroupRoundIcon(stringResource(R.string.groups_search_newer), R.drawable.line_icon_chevron_right, onNext, ink = ink,
            enabled = hit > 0, rotation = 90f)
        GroupRoundIcon(stringResource(R.string.recipient_cancel), R.drawable.line_icon_x, onClose, ink = ink)
    }
}

@Composable
private fun PinnedBanner(post: GroupMessage, state: GroupChatUi, theme: ChatTheme, onOpen: () -> Unit, onUnpin: (() -> Unit)?) {
    val label = stringResource(R.string.groups_pinned)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(18.dp))
        .background(theme.panelSurface.copy(alpha = .94f)).border(1.dp, theme.panelAccent.copy(alpha = .25f), RoundedCornerShape(18.dp))
        .clickable(role = Role.Button, onClick = onOpen).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("📌", fontSize = 18.sp)
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(label, color = theme.panelAccent, style = MoriTypography.caption.copy(fontWeight = FontWeight.SemiBold))
            Text(state.nameOf(post.uid, post.author) + ": " + messageSummary(post), color = theme.panelInk,
                style = MoriTypography.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onUnpin != null) Box(Modifier.size(44.dp).clickable(role = Role.Button, onClick = onUnpin), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.line_icon_x), stringResource(R.string.groups_unpin), Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(theme.panelInk))
        }
    }
}

@Composable
internal fun messageSummary(post: GroupMessage): String = when {
    post.poll != null -> stringResource(R.string.groups_preview_poll, post.body)
    post.photo != null && post.body.isBlank() -> stringResource(R.string.groups_preview_photo)
    else -> post.body.replace('\n', ' ')
}

/** An empty conversation: the group's face and name, who is in it, and a wave to start. */
@Composable
private fun GroupWelcome(room: GroupRoom, state: GroupChatUi, ink: Color) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, MoriMotion.soft()) }
    Column(Modifier.fillMaxSize().padding(32.dp).graphicsLayer { alpha = appear.value; translationY = (1f - appear.value) * 40f },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
        GroupAvatar(room, state.profiles, 96.dp, ring = LocalChatTheme.current.panelSurface)
        Text(groupTitle(room) { state.nameOf(it.uid) }, color = ink, style = MoriTypography.h2, textAlign = TextAlign.Center)
        Text(room.members.joinToString(", ") { state.nameOf(it.uid) }, color = ink.copy(alpha = .7f), style = MoriTypography.secondary,
            textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text(stringResource(R.string.groups_say_hi), color = ink.copy(alpha = .7f), style = MoriTypography.secondary, textAlign = TextAlign.Center)
    }
}

/**
 * One message: on the left, the sender's face at the end of their run and their name at its start; the bubble's corners
 * follow the run; a reply shows what it answers (a tap jumps there); photos, polls, big emoji, mentions in bold; reactions
 * under it (a tap shows who); "Đã xem" faces under the last message each member has read. New ones spring in from their
 * side. Double tap: ❤️. Hold: reactions and actions. Swipe: reply.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupBubble(line: GroupLine.Post, room: GroupRoom, state: GroupChatUi, theme: ChatTheme, names: List<String>, fresh: Boolean,
    searched: String, modifier: Modifier, onReply: () -> Unit, onMenu: () -> Unit, onQuick: () -> Unit, onQuote: () -> Unit,
    onReactions: () -> Unit, onPhoto: () -> Unit, onVote: (Int) -> Unit) {
    val post = line.message
    val appContext = LocalContext.current
    val mine = post.uid == room.mine
    val themed = theme.mine.isNotEmpty()
    val view = LocalView.current
    val moving = animatorScale() != 0f
    val enter = remember { Animatable(if (fresh && moving) 0f else 1f) }
    LaunchedEffect(Unit) { if (enter.value < 1f) enter.animateTo(1f, spring(dampingRatio = .62f, stiffness = 420f)) }
    var showTime by remember(post.id) { mutableStateOf(false) }
    val swipe = rememberReplySwipe(post.id, mine, room.canWrite && !post.pending, onReply)
    val big = 20.dp
    val small = 5.dp
    val shape = if (mine) RoundedCornerShape(big, if (line.first) big else small, if (line.last) big else small, big)
        else RoundedCornerShape(if (line.first) big else small, big, big, if (line.last) big else small)
    val fill = if (mine) (if (themed) Brush.linearGradient(theme.mine) else SolidColor(MoriColorPrimitives.warmFill))
        else SolidColor(if (themed) theme.theirs else MoriColorPrimitives.surface.copy(alpha = .94f))
    val textInk = if (mine) (if (themed) theme.mineInk else Color.White) else (if (themed) theme.theirsInk else MoriColorPrimitives.globalText)
    val pageInk = if (theme.dark) Color.White else MoriColorPrimitives.globalText
    val sticker = post.photo == null && post.poll == null && post.replyTo == null && isOnlyEmoji(post.body)
    val author = state.nameOf(post.uid, post.author)
    val quoted = post.replyTo?.let { id -> state.messages.firstOrNull { it.id == id } }
    val reply = stringResource(R.string.groups_reply)
    val actions = stringResource(R.string.groups_message_actions)
    val spoken = listOfNotNull(if (mine) null else author, messageSummary(post), if (post.pending) stringResource(R.string.chat_sending) else null)
        .joinToString(". ")
    Column(modifier.fillMaxWidth().padding(top = if (line.first) 6.dp else 1.dp),
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
        if (!mine && line.first) Text(author, Modifier.padding(start = 50.dp, bottom = 2.dp), color = pageInk.copy(alpha = .62f),
            style = MoriTypography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.Bottom) {
            if (!mine) {
                Box(Modifier.size(32.dp)) {
                    if (line.last) FriendAvatar(author, state.profiles[post.uid]?.avatar, state.profiles[post.uid]?.avatarAt ?: 0L, 32.dp)
                }
                Spacer(Modifier.width(8.dp))
            }
            Box(contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                ReplySwipeGlyph(swipe, theme)
                Column(Modifier.widthIn(max = 300.dp).then(swipe.input)
                    .graphicsLayer {
                        val e = enter.value
                        transformOrigin = TransformOrigin(if (mine) 1f else 0f, 1f)
                        scaleX = .6f + .4f * e; scaleY = scaleX
                        alpha = e.coerceIn(0f, 1f) * if (post.pending) .75f else 1f
                        translationX = swipe.shift.value + (1f - e) * (if (mine) 30f else -30f) * density
                    }
                    .then(if (sticker) Modifier else Modifier.clip(shape).background(fill))
                    .combinedClickable(onClick = { if (post.photo != null) onPhoto() else showTime = !showTime },
                        onDoubleClick = if (post.pending) null else onQuick,
                        onLongClick = { if (!post.pending) { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); onMenu() } })
                    .semantics {
                        contentDescription = spoken
                        customActions = buildList {
                            if (room.canWrite && !post.pending) add(CustomAccessibilityAction(reply) { onReply(); true })
                            if (!post.pending) add(CustomAccessibilityAction(actions) { onMenu(); true })
                        }
                    }
                    ) {
                    if (post.replyTo != null) GroupQuote(quoted, state, textInk, onQuote)
                    post.photo?.let { bytes ->
                        val photo = rememberSharedPhoto(bytes)
                        Box(Modifier.widthIn(min = 180.dp, max = 260.dp).height(220.dp).background(MoriColorPrimitives.softWarm)) {
                            if (photo != null) Image(photo, stringResource(R.string.chat_photo), Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                        }
                    }
                    when {
                        post.poll != null -> GroupPollCard(post, post.poll, room, state, textInk, onVote)
                        sticker -> Text(post.body, fontSize = 44.sp, modifier = Modifier.padding(2.dp))
                        post.body.isNotEmpty() -> Text(remember(post.body, names, searched, textInk) {
                            highlighted(post.body, names, searched, theme.panelAccent, textInk, appContext) },
                            Modifier.padding(horizontal = 14.dp, vertical = 9.dp), color = textInk, style = MoriTypography.body)
                    }
                }
            }
        }
        if (post.reactions.isNotEmpty()) {
            val counted = post.reactions.values.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
            val total = post.reactions.size
            // Pops only when the count changes while on screen, not each time the bubble scrolls into view.
            val pop = remember { Animatable(1f) }
            var shownTotal by remember { mutableIntStateOf(total) }
            LaunchedEffect(total) {
                if (total != shownTotal && moving) { pop.snapTo(.7f); pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 600f)) }
                shownTotal = total
            }
            val who = stringResource(R.string.groups_reactions_who)
            Row(Modifier.padding(start = if (mine) 0.dp else 46.dp, end = 6.dp).offset(y = (-5).dp)
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .clip(CircleShape).background(MoriColorPrimitives.surface).border(1.dp, MoriColorPrimitives.hairline, CircleShape)
                .clickable(role = Role.Button, onClick = onReactions).semantics { contentDescription = who }
                .padding(horizontal = 7.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically) {
                counted.take(3).forEach { (emoji, _) -> Text(emoji, fontSize = 13.sp) }
                if (total > 1) Text("$total", color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
            }
        }
        val status = when {
            post.pending -> stringResource(R.string.chat_sending)
            showTime -> listOfNotNull(shortTime(post.sentAt) + " · " + clock(post.sentAt),
                if (post.edited) stringResource(R.string.groups_edited) else null).joinToString(" · ")
            post.edited && line.last -> stringResource(R.string.groups_edited)
            else -> null
        }
        AnimatedVisibility(status != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Text(status.orEmpty(), Modifier.padding(start = if (mine) 0.dp else 50.dp, end = 6.dp, top = 2.dp),
                color = pageInk.copy(alpha = .6f), style = MoriTypography.caption)
        }
        AnimatedVisibility(line.seen.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            val seenLabel = stringResource(R.string.groups_seen_by, line.seen.joinToString(", ") { state.nameOf(it) })
            Row(Modifier.padding(top = 3.dp, end = 2.dp).clearAndSetSemantics { contentDescription = seenLabel },
                horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
                line.seen.take(5).forEach { uid ->
                    Box(Modifier.size(18.dp).background(LocalChatTheme.current.panelSurface, CircleShape), contentAlignment = Alignment.Center) {
                        FriendAvatar(state.nameOf(uid), state.profiles[uid]?.avatar, state.profiles[uid]?.avatarAt ?: 0L, 15.dp)
                    }
                }
                if (line.seen.size > 5) Text("+${line.seen.size - 5}", color = pageInk.copy(alpha = .6f), style = MoriTypography.caption,
                    modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

@Composable
private fun GroupQuote(quoted: GroupMessage?, state: GroupChatUi, ink: Color, open: () -> Unit) {
    val text = quoted?.let { state.nameOf(it.uid, it.author) + ": " + messageSummary(it) } ?: stringResource(R.string.groups_message_unavailable)
    Row(Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp).clip(RoundedCornerShape(12.dp)).background(ink.copy(alpha = .12f))
        .clickable(enabled = quoted != null, role = Role.Button, onClick = open).heightIn(min = 40.dp).padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(3.dp, 26.dp).background(ink.copy(alpha = .6f), CircleShape))
        Text(text, color = ink, style = MoriTypography.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Mentions in bold accent and the searched words marked. */
private fun highlighted(body: String, names: List<String>, searched: String, accent: Color, ink: Color,
    context: android.content.Context): AnnotatedString = buildAnnotatedString {
    appendLinked(body, ink, context)
    mentionRanges(body, names).forEach { addStyle(SpanStyle(fontWeight = FontWeight.Bold), it.first, it.last + 1) }
    if (searched.isNotBlank()) {
        var at = body.indexOf(searched.trim(), ignoreCase = true)
        while (at >= 0) {
            addStyle(SpanStyle(background = accent.copy(alpha = .35f)), at, at + searched.trim().length)
            at = body.indexOf(searched.trim(), at + 1, ignoreCase = true)
        }
    }
}

/** A poll: each option fills with its share of votes (it grows when the votes change); a tap votes or changes the vote. */
@Composable
private fun GroupPollCard(post: GroupMessage, poll: GroupPoll, room: GroupRoom, state: GroupChatUi, ink: Color, onVote: (Int) -> Unit) {
    val (counts, voters) = pollTally(poll, post.votes)
    val mine = post.votes[room.mine].orEmpty()
    Column(Modifier.width(270.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("📊 " + post.body, color = ink, style = MoriTypography.title)
        Text(stringResource(if (poll.multi) R.string.groups_poll_multi_hint else R.string.groups_poll_single_hint) + " · " +
            stringResource(R.string.groups_poll_voters, voters), color = ink.copy(alpha = .7f), style = MoriTypography.caption)
        poll.options.forEachIndexed { i, option ->
            val share = if (voters == 0) 0f else counts[i] / voters.toFloat()
            val shown by animateFloatAsState(share, MoriMotion.soft(), label = "pollBar")
            val chosen = i in mine
            val voterNames = post.votes.filterValues { i in it }.keys.joinToString(", ") { state.nameOf(it) }
            Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(ink.copy(alpha = .1f))
                .border(if (chosen) 2.dp else 0.dp, if (chosen) ink.copy(alpha = .8f) else Color.Transparent, RoundedCornerShape(12.dp))
                .clickable(enabled = !post.pending, role = if (poll.multi) Role.Checkbox else Role.RadioButton) { onVote(i) }
                .semantics { contentDescription = "$option, ${counts[i]}" + if (voterNames.isEmpty()) "" else ": $voterNames" }) {
                Box(Modifier.matchParentSize().drawBehind {
                    drawRect(ink.copy(alpha = .18f), size = size.copy(width = size.width * shown))
                })
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(option, Modifier.weight(1f), color = ink, style = MoriTypography.secondary.copy(fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal))
                    Text("${counts[i]}", color = ink, style = MoriTypography.caption)
                }
            }
        }
    }
}

/**
 * The composer: "+" turns into ×, opening photo and poll; the field grows to five lines; typing "@" offers the members;
 * the button is the group's quick reaction while the field is empty (hold to see it bounce) and send once there is text.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupComposer(vm: GroupChatViewModel, state: GroupChatUi, room: GroupRoom, theme: ChatTheme, names: List<String>,
    onPhoto: () -> Unit, onPoll: () -> Unit, onQuick: () -> Unit) {
    val accent = theme.accent.takeIf { it != Color.Unspecified } ?: MoriColorPrimitives.warm
    var more by remember { mutableStateOf(false) }
    var stickers by remember { mutableStateOf(false) }
    if (stickers) StickerSheet(onPick = vm::sendSticker) { stickers = false }
    var field by remember { mutableStateOf(TextFieldValue(state.message, TextRange(state.message.length))) }
    // Follow the model only when it changes on its own (sent, edit chosen, draft restored), never mid-typing.
    var synced by remember { mutableStateOf(state.message) }
    if (state.message != synced) {
        synced = state.message
        if (field.text != state.message) field = TextFieldValue(state.message, TextRange(state.message.length))
    }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        AnimatedContent(state.editing ?: state.quote, label = "groupReference", transitionSpec = {
            (slideInVertically { it / 2 } + fadeIn()).togetherWith(fadeOut())
        }) { reference ->
            if (reference != null) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).clip(RoundedCornerShape(18.dp))
                .background(theme.panelSurface).border(1.dp, theme.panelAccent.copy(alpha = .35f), RoundedCornerShape(18.dp)).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(3.dp, 32.dp).background(theme.panelAccent, CircleShape))
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(if (state.editing != null) stringResource(R.string.groups_editing)
                        else stringResource(R.string.groups_replying_to, state.nameOf(reference.uid, reference.author)),
                        color = theme.panelAccent, style = MoriTypography.caption.copy(fontWeight = FontWeight.SemiBold))
                    Text(messageSummary(reference), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = theme.panelInk,
                        style = MoriTypography.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = vm::clearQuote), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.line_icon_x), stringResource(R.string.chat_cancel_reply), Modifier.size(18.dp),
                        colorFilter = ColorFilter.tint(theme.panelInk))
                }
            }
        }
        val mention = mentionQuery(field.text)
        val candidates = remember(mention, room, state.nicknames) {
            if (mention == null) emptyList() else room.members.filter { it.uid != room.mine && foldWords(mention) in foldWords(state.nameOf(it.uid)) }.take(4)
        }
        AnimatedVisibility(candidates.isNotEmpty(), enter = expandVertically(MoriMotion.stiff()) + fadeIn(),
            exit = shrinkVertically(MoriMotion.stiff()) + fadeOut()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(18.dp))
                .background(theme.panelSurface)) {
                candidates.forEach { member ->
                    val name = state.nameOf(member.uid)
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                        val at = field.text.lastIndexOf('@')
                        val next = field.text.substring(0, at) + "@" + name + " "
                        field = TextFieldValue(next, TextRange(next.length))
                        synced = next
                        vm.updateMessage(next)
                    }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FriendAvatar(name, state.profiles[member.uid]?.avatar, state.profiles[member.uid]?.avatarAt ?: 0L, 30.dp)
                        Text(name, color = theme.panelInk, style = MoriTypography.body)
                    }
                }
            }
        }
        AnimatedVisibility(more, enter = expandVertically(MoriMotion.stiff()) + fadeIn(), exit = shrinkVertically(MoriMotion.stiff()) + fadeOut()) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GroupChoice(stringResource(R.string.chat_send_photo), R.drawable.line_icon_image_plus) { more = false; onPhoto() }
                GroupChoice(stringResource(R.string.groups_poll), R.drawable.line_icon_check) { more = false; onPoll() }
                GroupChoice(stringResource(R.string.sticker_title), R.drawable.line_icon_heart) { more = false; stickers = true }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val turn by animateFloatAsState(if (more) 45f else 0f, MoriMotion.stiff(), label = "plus")
            val moreLabel = stringResource(R.string.chat_more)
            Box(Modifier.size(46.dp).clip(CircleShape).background(if (more) accent else theme.panelSurface)
                .clickable(role = Role.Button) { more = !more }.semantics { contentDescription = moreLabel }, contentAlignment = Alignment.Center) {
                Text("+", Modifier.graphicsLayer { rotationZ = turn }, color = if (more) Color.White else accent, style = MoriTypography.h2)
            }
            val placeholder = stringResource(if (state.editing != null) R.string.groups_edit else R.string.groups_message)
            Box(Modifier.weight(1f).heightIn(min = 46.dp).background(theme.panelSurface, RoundedCornerShape(23.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (field.text.isEmpty()) Text(placeholder, color = theme.panelInk.copy(alpha = .55f), style = MoriTypography.body)
                BasicTextField(field, { next ->
                    if (next.text.length <= 2000) { field = next; synced = next.text; vm.updateMessage(next.text) }
                }, Modifier.fillMaxWidth().semantics { contentDescription = placeholder },
                    textStyle = MoriTypography.body.copy(color = theme.panelInk), maxLines = 5,
                    cursorBrush = SolidColor(accent))
            }
            val canSend = chatSendable(field.text) != null
            val bounce = remember { Animatable(1f) }
            val sendLabel = stringResource(if (canSend) R.string.chat_send else R.string.groups_send_quick)
            Box(Modifier.size(46.dp).graphicsLayer { scaleX = bounce.value; scaleY = bounce.value }.clip(CircleShape)
                .background(if (canSend) accent else Color.Transparent)
                .clickable(role = Role.Button) {
                    if (canSend) vm.send() else {
                        vm.sendQuick(); onQuick()
                        scope.launch { bounce.snapTo(1.45f); bounce.animateTo(1f, spring(.4f, 500f)) }
                    }
                }.semantics { contentDescription = sendLabel }, contentAlignment = Alignment.Center) {
                Crossfade(canSend, label = "sendMode") { text ->
                    if (text) Image(painterResource(R.drawable.line_icon_send), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(Color.White))
                    else Text(room.quick, fontSize = 27.sp)
                }
            }
        }
    }
}

@Composable
private fun GroupChoice(label: String, icon: Int, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val theme = LocalChatTheme.current
    Row(Modifier.moriPress(press).clip(CircleShape).background(theme.panelSurface)
        .clickable(press, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(painterResource(icon), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(theme.panelInk))
        Text(label, color = theme.panelInk, style = MoriTypography.secondary)
    }
}

/**
 * Holding a message: a row of reactions that springs in one by one ("+" for every emoji), the message itself, then the
 * actions as tiles — reply, copy, forward, pin, edit, recall for everyone, remove for me.
 */
@Composable
private fun GroupMessageMenu(post: GroupMessage, room: GroupRoom, state: GroupChatUi, onReact: (String) -> Unit, onReply: () -> Unit,
    onCopy: () -> Unit, onForward: () -> Unit, onPin: () -> Unit, onEdit: () -> Unit, onRecall: () -> Unit, onHide: () -> Unit,
    close: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    val theme = LocalChatTheme.current
    val view = LocalView.current
    val mine = post.uid == room.mine
    val myReaction = post.reactions[room.mine]
    ChatPanel(close, "group-message-actions") {
        AnimatedContent(step, label = "groupMenuStep") { now ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (now == 0) {
                    val quick = (listOf(room.quick) + DefaultQuickReactions).distinct().take(7)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).clip(CircleShape).background(theme.panelInk.copy(alpha = .07f))
                        .padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        quick.forEachIndexed { i, emoji ->
                            val pop = remember { Animatable(0f) }
                            LaunchedEffect(Unit) { delay(i * 28L); pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 520f)) }
                            val label = stringResource(R.string.chat_react) + " " + emoji
                            Box(Modifier.size(44.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value; translationY = (1f - pop.value) * 18f }
                                .background(if (emoji == myReaction) theme.panelAccent.copy(alpha = .22f) else Color.Transparent, CircleShape)
                                .clickable(role = Role.Button) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); onReact(emoji); close()
                                }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                                Text(emoji, fontSize = 24.sp)
                            }
                        }
                        val more = stringResource(R.string.reaction_more)
                        Box(Modifier.size(44.dp).clickable(role = Role.Button) { picking = true }.semantics { contentDescription = more },
                            contentAlignment = Alignment.Center) {
                            Text("+", color = theme.panelInk, style = MoriTypography.h2)
                        }
                    }
                    Text(state.nameOf(post.uid, post.author) + ": " + messageSummary(post), color = theme.panelInk.copy(alpha = .8f),
                        style = MoriTypography.secondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 4) {
                        if (room.canWrite) MenuTile(R.string.groups_reply, R.drawable.chat_reply_arrow) { onReply(); close() }
                        if (post.body.isNotBlank() && post.poll == null) MenuTile(R.string.groups_copy, R.drawable.line_icon_copy) { onCopy(); close() }
                        if (post.poll == null) MenuTile(R.string.groups_forward, R.drawable.line_icon_share) { onForward(); close() }
                        if (room.manages) MenuTile(if (room.pinned == post.id) R.string.groups_unpin else R.string.groups_pin, R.drawable.line_icon_map_pinned) {
                            onPin(); close()
                        }
                        if (mine && room.canWrite && post.photo == null && post.poll == null) MenuTile(R.string.groups_edit_short, R.drawable.line_icon_user_round_pen) {
                            onEdit(); close()
                        }
                        if (mine || room.manages) MenuTile(R.string.groups_recall, R.drawable.line_icon_trash_2, danger = true) { step = 1 }
                        MenuTile(R.string.groups_hide_for_me, R.drawable.line_icon_x) { step = 2 }
                    }
                } else {
                    Text(stringResource(if (now == 1) R.string.groups_recall_detail else R.string.groups_hide_detail),
                        color = theme.panelInk, style = MoriTypography.body)
                    ChatAction(stringResource(if (now == 1) R.string.groups_recall else R.string.groups_hide_for_me), danger = true) {
                        if (now == 1) onRecall() else onHide(); close()
                    }
                }
                ChatAction(stringResource(android.R.string.cancel), onClick = close)
            }
        }
    }
    if (picking) EmojiPickerSheet(onPick = { onReact(it); picking = false; close() }, onDismiss = { picking = false })
}

@Composable
private fun MenuTile(label: Int, icon: Int, danger: Boolean = false, onClick: () -> Unit) {
    val theme = LocalChatTheme.current
    val ink = if (danger) (if (theme.dark) Color(0xffffbab5) else Color(0xffa02e38)) else theme.panelInk
    val press = remember { MutableInteractionSource() }
    Column(Modifier.width(78.dp).moriPress(press).clip(RoundedCornerShape(16.dp)).background(ink.copy(alpha = .08f))
        .clickable(press, indication = null, role = Role.Button, onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Image(painterResource(icon), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(ink))
        Text(stringResource(label), color = ink, style = MoriTypography.caption, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** Who reacted: a tab per emoji with its count, then each person; my own reaction can be taken back from here. */
@Composable
private fun GroupReactionDetails(post: GroupMessage, room: GroupRoom, state: GroupChatUi, onRemoveMine: () -> Unit, close: () -> Unit) {
    val theme = LocalChatTheme.current
    var tab by remember { mutableStateOf<String?>(null) }
    val counts = post.reactions.values.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    ChatPanel(close, "group-reactions") {
        Text(stringResource(R.string.groups_reactions_title), color = theme.panelInk, style = MoriTypography.h2)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReactionTab(stringResource(R.string.groups_reactions_all, post.reactions.size), tab == null) { tab = null }
            counts.forEach { (emoji, n) -> ReactionTab("$emoji $n", tab == emoji) { tab = emoji } }
        }
        post.reactions.entries.filter { tab == null || it.value == tab }.sortedBy { it.key != room.mine }.forEach { (uid, emoji) ->
            val name = state.nameOf(uid)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .clickable(enabled = uid == room.mine, role = Role.Button) { onRemoveMine(); close() }.padding(6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FriendAvatar(name, state.profiles[uid]?.avatar, state.profiles[uid]?.avatarAt ?: 0L, 36.dp)
                Column(Modifier.weight(1f)) {
                    Text(if (uid == room.mine) stringResource(R.string.groups_you) else name, color = theme.panelInk, style = MoriTypography.body)
                    if (uid == room.mine) Text(stringResource(R.string.groups_tap_to_remove), color = theme.panelInk.copy(alpha = .65f),
                        style = MoriTypography.caption)
                }
                Text(emoji, fontSize = 22.sp)
            }
        }
    }
}

@Composable
private fun ReactionTab(label: String, on: Boolean, onClick: () -> Unit) {
    val theme = LocalChatTheme.current
    Text(label, Modifier.clip(CircleShape).background(if (on) theme.panelAccent.copy(alpha = .2f) else theme.panelInk.copy(alpha = .06f))
        .clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        color = theme.panelInk, style = MoriTypography.secondary)
}

/** Forwarding to another of my groups: each with a Send button that turns into "Đã gửi". */
@Composable
private fun GroupForwardSheet(post: GroupMessage, state: GroupChatUi, onSend: (GroupRoom) -> Unit, close: () -> Unit) {
    val theme = LocalChatTheme.current
    var sent by remember { mutableStateOf(setOf<String>()) }
    ChatPanel(close, "group-forward") {
        Text(stringResource(R.string.groups_forward), color = theme.panelInk, style = MoriTypography.h2)
        Text(messageSummary(post), color = theme.panelInk.copy(alpha = .75f), style = MoriTypography.secondary, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        val targets = state.forwardTargets
        when {
            targets == null -> GroupLoading()
            targets.isEmpty() -> Text(stringResource(R.string.groups_forward_none), color = theme.panelInk, style = MoriTypography.secondary)
            else -> targets.forEach { target ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GroupAvatar(target, state.profiles, 40.dp, ring = theme.panelSurface)
                    Text(groupTitle(target), Modifier.weight(1f), color = theme.panelInk, style = MoriTypography.body, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    val done = target.id in sent
                    MoriSheetButton(stringResource(if (done) R.string.groups_forward_sent else R.string.chat_send),
                        { onSend(target); sent = sent + target.id }, enabled = !done && !state.busy, prominent = !done)
                }
            }
        }
        ChatAction(stringResource(R.string.recipient_done), onClick = close)
    }
}

/** A new poll: the question, two to ten options (more appear as you go), one or several choices. */
@Composable
private fun GroupPollSheet(onCreate: (String, List<String>, Boolean) -> Unit, close: () -> Unit) {
    val theme = LocalChatTheme.current
    var question by rememberSaveable { mutableStateOf("") }
    var options by rememberSaveable { mutableStateOf(listOf("", "")) }
    var multi by rememberSaveable { mutableStateOf(false) }
    ChatPanel(close, "group-poll") {
        Text(stringResource(R.string.groups_poll_new), color = theme.panelInk, style = MoriTypography.h2)
        GroupTextField(question, { if (it.length <= 200) question = it }, R.string.groups_poll_question, ink = theme.panelInk,
            fill = theme.panelInk.copy(alpha = .06f))
        options.forEachIndexed { i, option ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GroupTextField(option, { value ->
                    if (value.length <= 80) options = options.toMutableList().also { it[i] = value }
                }, R.string.groups_poll_option, Modifier.weight(1f), ink = theme.panelInk, fill = theme.panelInk.copy(alpha = .06f))
                if (options.size > 2) GroupRoundIcon(stringResource(R.string.groups_poll_remove_option), R.drawable.line_icon_x,
                    { options = options.filterIndexed { j, _ -> j != i } }, ink = theme.panelInk)
            }
        }
        if (options.size < GROUP_POLL_MAX_OPTIONS) ChatAction(stringResource(R.string.groups_poll_add_option)) { options = options + "" }
        GroupSwitch(R.string.groups_poll_allow_multi, multi, true, ink = theme.panelInk) { multi = it }
        val ready = chatSendable(question) != null && options.count { it.isNotBlank() } >= 2
        MoriSheetButton(stringResource(R.string.groups_poll_create), { onCreate(question, options, multi); close() },
            Modifier.fillMaxWidth(), enabled = ready, prominent = true)
    }
}

private fun dayLabel(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val at = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    val pattern = when {
        at.toLocalDate() == today -> "HH:mm"
        at.toLocalDate().isAfter(today.minusDays(6)) -> "EEE HH:mm"
        at.year == today.year -> "d/M, HH:mm"
        else -> "d/M/yyyy, HH:mm"
    }
    return at.format(DateTimeFormatter.ofPattern(pattern))
}

private fun clock(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
