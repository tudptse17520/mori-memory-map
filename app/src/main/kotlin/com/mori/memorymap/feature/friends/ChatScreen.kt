package com.mori.memorymap.feature.friends

import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.feature.onboarding.GuideKind
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.designsystem.MoriMotion
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import kotlinx.coroutines.delay
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.MoriSheetGlyph
import com.mori.memorymap.designsystem.SheetGlyph
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.moriSkeleton
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.memory.formatCaptureTime
import com.mori.memorymap.feature.memory.rememberSharedPhoto
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.settings.SettingsTopNavigation

/**
 * A conversation (owner 2026-11-04, redesigned 2026-11-16 "like a messaging app, upgraded for Mori"). The header shows the
 * friend's live photo and name; a tap on it opens everything about them ([onInfo]: send a memory, live location, close
 * friend, chat streak, remove, block, report). Memories shared between the two sit in the conversation as photo cards at
 * the moment they were shared. "+" offers a memory or a photo. My messages on the right in the warm bubble, theirs on
 * the left; new ones spring in; the field grows to 4 lines and the keyboard pushes it up.
 */
@Composable
internal fun ChatScreen(viewModel: ChatViewModel, onBack: () -> Unit, onInfo: () -> Unit = {}, onSendMemory: () -> Unit = {},
    onOpenShare: (String) -> Unit = {}, onOpenMapQuote: (String, Boolean) -> Unit = { _, _ -> },
    onManageBlocked: () -> Unit = {}, streakBadge: @Composable () -> Unit = {},
    /** Owner 2026-12-03: seen, typing, edit, forward, search, photos, nicknames and active status (ChatExtras.kt). */
    extras: ChatExtrasViewModel? = null, myUid: String? = null) {
    val state by viewModel.state.collectAsState()
    val backdrop = rememberCoreBackdrop()
    val more = extras?.state?.collectAsState()?.value
    val name = state.profile?.uid?.let { more?.nicknames?.get(it) } ?: (state.profile?.name ?: state.friendName)
    var searching by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var hit by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var panel by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<ChatMessage?>(null) }
    var forwarding by remember { mutableStateOf<ChatMessage?>(null) }
    val feedMessages = (state.feed as? ChatFeed.Ready)?.messages.orEmpty()
    val matches = remember(feedMessages, query, searching) {
        if (!searching || query.isBlank()) emptyList()
        else feedMessages.filter { !it.recalled && foldWords(query) in foldWords(it.text) }.map { it.id }.asReversed()
    }
    LaunchedEffect(hit, matches) { matches.getOrNull(hit)?.let { viewModel.jumpToQuote("m:$it") } }
    if (extras != null) {
        // Typing: tell the friend while I write; reading: the newest message of theirs on screen; active while open.
        LaunchedEffect(extras) {
            androidx.compose.runtime.snapshotFlow { viewModel.draft.text.toString() }.collect { if (it.isNotEmpty()) extras.typing() }
        }
        val theirLatest = feedMessages.lastOrNull { !it.fromMe && !it.pending }?.sentAtMillis
        LaunchedEffect(theirLatest) { extras.read(theirLatest) }
        androidx.lifecycle.compose.LifecycleResumeEffect(extras) {
            extras.visible(true)
            onPauseOrDispose { extras.visible(false) }
        }
    }
    val hooks = remember(extras) {
        extras?.let { e -> ChatBubbleHooks(onEdit = { editing = it }, onForward = { e.loadTargets(); forwarding = it },
            onCopied = { e.notice(R.string.groups_copied) }, onSticker = e::sendSticker) }
    }
    val theme = state.style.theme
    // A new message (either side) with a word of the chat's effects rains its emoji or icon (owner 2026-11-16).
    var rain by remember { mutableStateOf<Pair<WordEffect, Int>?>(null) }
    val seen = remember { HashSet<String>() }
    var primed by remember { mutableStateOf(false) }
    val messages = (state.feed as? ChatFeed.Ready)?.messages
    val byId = remember(messages) { messages.orEmpty().associateBy { it.id } }
    val shares = remember(state.shares) { state.shares.filterNot { it.hidden }.associateBy { it.id } }
    var showUnavailable by remember { mutableStateOf(false) }
    LaunchedEffect(state.quoteUnavailable) {
        if (state.quoteUnavailable > 0) {
            showUnavailable = true
            delay(3_000)
            showUnavailable = false
        }
    }
    val voicePlaybackGroup = remember { VoicePlaybackGroup() }
    val quote: @Composable (String) -> String = { id ->
        if (id.startsWith(MemoryDraftPrefix)) {
            val share = shares[id.removePrefix(MemoryDraftPrefix)]
            if (share == null) stringResource(R.string.chat_quote_unavailable)
            else share.title?.let { stringResource(R.string.chat_reply_to, it) }
                ?: stringResource(R.string.chat_reply_to_untitled)
        } else androidx.compose.runtime.key(id, viewModel) {
            val original = byId[id]
            val excerpt = if (original != null) {
                if (original.recalled) null else MessageExcerpt(original.text, original.fromMe, original.hasVoice)
            } else {
                val source = remember(id, viewModel) { viewModel.quotedMessage(id) }
                source.collectAsState(initial = null).value
            }
            if (excerpt == null) stringResource(R.string.chat_quote_unavailable) else {
                val text = excerpt.text.ifEmpty { stringResource(if (excerpt.voice) R.string.chat_voice else R.string.chat_photo) }
                val authorLine = if (excerpt.fromMe || name.isNullOrBlank())
                    stringResource(if (excerpt.fromMe) R.string.chat_mine else R.string.chat_theirs, text)
                else stringResource(R.string.chat_friend_excerpt, name, text)
                stringResource(R.string.chat_quote, authorLine)
            }
        }
    }
    LaunchedEffect(messages) {
        if (messages == null) return@LaunchedEffect
        if (!primed) { messages.forEach { seen += it.id }; primed = true; return@LaunchedEffect }
        val fresh = messages.filter { it.id !in seen }
        fresh.forEach { seen += it.id }
        fresh.lastOrNull()?.let { m -> wordEffectOf(m.text, state.style.effects)?.let { rain = it to ((rain?.second ?: 0) + 1) } }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalChatTheme provides theme, LocalVoicePlaybackGroup provides voicePlaybackGroup,
        LocalChatBubbleHooks provides hooks) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).then(
            if (theme.background.isEmpty()) Modifier.calmBackground() else Modifier.background(Brush.verticalGradient(theme.background))))
        ThemeDrift(theme, Modifier.matchParentSize())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
            .imePadding()) {
            val headerInk = if (theme.dark) Color.White else MoriColorPrimitives.globalText
            if (searching) Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GroupSearchPill(query, { query = it; hit = 0 }, R.string.groups_search, Modifier.weight(1f),
                    fill = theme.panelSurface, ink = theme.panelInk)
                if (query.isNotBlank()) Text(if (matches.isEmpty()) "0/0" else "${hit + 1}/${matches.size}", color = headerInk,
                    style = MoriTypography.caption)
                GroupRoundIcon(stringResource(R.string.groups_search_older), R.drawable.line_icon_chevron_right,
                    { if (hit < matches.lastIndex) hit++ }, ink = headerInk, enabled = hit < matches.size - 1, rotation = -90f)
                GroupRoundIcon(stringResource(R.string.groups_search_newer), R.drawable.line_icon_chevron_right,
                    { if (hit > 0) hit-- }, ink = headerInk, enabled = hit > 0, rotation = 90f)
                GroupRoundIcon(stringResource(R.string.recipient_cancel), R.drawable.line_icon_x, { searching = false; query = "" }, ink = headerInk)
            } else ChatHeader(name, state.profile, theme, onBack, onInfo.takeIf { state.canSend }, { compact ->
                if (extras != null) {
                    // On a narrow screen search stays in the "…" menu so the name keeps its room.
                    if (!compact) GroupRoundIcon(stringResource(R.string.groups_search), R.drawable.line_icon_search, { searching = true; hit = 0 }, ink = headerInk)
                    GroupRoundIcon(stringResource(R.string.chat_extras_title), R.drawable.line_icon_more, { panel = "menu" }, ink = headerInk)
                }
                if (state.canSend) streakBadge()
            }, subtitle = more?.takeIf { it.showActive }?.friendActive?.let { activeMinutes(it, System.currentTimeMillis()) }?.let { minutes ->
                if (minutes < 2) stringResource(R.string.chat_active_now) else if (minutes < 60) stringResource(R.string.chat_active_minutes, minutes)
                else stringResource(R.string.chat_active_hours, minutes / 60)
            })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (val feed = state.feed) {
                    ChatFeed.Loading -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(3) { i ->
                            Box(Modifier.fillMaxWidth(if (i % 2 == 0) 0.6f else 0.45f).heightIn(min = 40.dp)
                                .moriSkeleton(RoundedCornerShape(MoriShapes.radius20))
                                .align(if (i % 2 == 0) Alignment.End else Alignment.Start))
                        }
                    }
                    is ChatFeed.Failed -> Text(stringResource(friendsFailureText(feed.failure)), Modifier.padding(20.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }, color = MoriColorPrimitives.globalSecondaryText,
                        style = MoriTypography.secondary)
                    is ChatFeed.Ready -> {
                        val items = remember(feed.messages, state.shares, state.canSend) {
                            chatItems(feed.messages, if (state.canSend) state.shares else emptyList())
                        }
                        Messages(items, name.orEmpty(), state.profile, state.style, viewModel::react, onOpenShare, viewModel::selectReply,
                            viewModel::removeMessage, viewModel::removeShare, viewModel::loadVoice, quote, !state.sending && state.canSend,
                            state.canSend,
                            state.quoteJump, viewModel::jumpToQuote, viewModel::finishedQuoteJump, viewModel::selectMemoryReply, onOpenMapQuote,
                            seenId = more?.let { seenMessage(feed.messages, it.friendRead) },
                            typing = more != null && stillTyping(more.friendTyping, System.currentTimeMillis(),
                                feed.messages.lastOrNull { !it.fromMe }?.sentAtMillis))
                    }
                }
            }
            if (showUnavailable) Text(stringResource(R.string.chat_quote_unavailable),
                Modifier.padding(horizontal = 20.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                color = theme.panelInk, style = MoriTypography.caption)
            state.sendFailure?.let {
                Text(stringResource(friendsFailureText(it)), Modifier.padding(horizontal = 20.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }, color = MoriColorPrimitives.warm,
                    style = MoriTypography.caption)
            }
            androidx.compose.animation.AnimatedContent(state.replyTo.takeIf { state.canSend }, label = "replyPreview", transitionSpec = {
                (androidx.compose.animation.slideInVertically { it / 2 } + androidx.compose.animation.fadeIn())
                    .togetherWith(androidx.compose.animation.fadeOut())
            }) { target ->
                if (target != null) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(18.dp)).background(theme.panelSurface)
                    .border(1.dp, theme.panelAccent.copy(alpha = .35f), RoundedCornerShape(18.dp))
                    .padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(3.dp, 32.dp).background(theme.panelAccent, CircleShape))
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(stringResource(R.string.chat_message_reply), color = theme.panelInk, style = MoriTypography.caption)
                        Text(quote(target), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            color = theme.panelInk, style = MoriTypography.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.size(48.dp).clickable(enabled = !state.sending, role = Role.Button) { viewModel.selectReply(null) },
                        contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.line_icon_x), stringResource(R.string.chat_cancel_reply), Modifier.size(18.dp),
                            colorFilter = ColorFilter.tint(theme.panelInk))
                    }
                }
            }
            if (state.canSend) Composer(viewModel, state.sending, state.style, state.replyTo?.startsWith(MemoryDraftPrefix) == true, onSendMemory)
            else Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 14.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(18.dp)).background(theme.panelSurface).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(if (state.access == ChatAccess.BlockedByMe) R.string.chat_blocked_by_me else R.string.chat_sending_unavailable),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = theme.panelInk, style = MoriTypography.secondary,
                    textAlign = TextAlign.Center)
                if (state.access == ChatAccess.BlockedByMe) com.mori.memorymap.designsystem.MoriSheetButton(
                    stringResource(R.string.safety_unblock), onManageBlocked, Modifier.padding(top = 8.dp))
            }
        }
        WordRain(rain?.first, rain?.second ?: 0, Modifier.matchParentSize())
        if (extras != null && more != null) {
            ChatExtrasToast(more)
            val friendUid = myUid?.let { me -> state.profile?.uid?.takeIf { it != me } }
            when (panel) {
                "menu" -> ChatExtrasMenu(more, onSearch = { searching = true; hit = 0 }, onMedia = { panel = "media" },
                    onNicknames = { panel = "nicknames" }, onActive = extras::setShowActive) { if (panel == "menu") panel = null }
                "media" -> ChatMediaPanel(feedMessages) { panel = null }
                "nicknames" -> ChatNicknamesPanel(myUid, friendUid, state.profile?.name ?: state.friendName.orEmpty(), more,
                    onSave = { uid, nick -> extras.nickname(uid, nick) }) { panel = null }
            }
            editing?.let { message -> ChatEditPanel(message, onSave = { extras.edit(message, it) }) { editing = null } }
            forwarding?.let { message -> ChatForwardPanel(message, more, onSend = { extras.forward(message, it) }) { forwarding = null } }
        }
        }
    }
}

/** Back, the friend's photo and name (a tap opens their page), and the chat streak on the right. */
@Composable
private fun ChatHeader(name: String?, profile: FriendProfile?, theme: ChatTheme, onBack: () -> Unit, onInfo: (() -> Unit)?,
    trailing: @Composable (compact: Boolean) -> Unit, subtitle: String? = null) {
    val ink = if (theme.dark) Color.White else MoriColorPrimitives.globalText
    val back = stringResource(R.string.action_back)
    val info = stringResource(R.string.chat_info, name.orEmpty())
    // Owner 2026-12-03 (every screen size): below 380 dp (a fold's cover, small phones) the header drops the
    // search button and the chevron and uses a smaller photo, so the friend's name is never squeezed to "…".
    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val compact = maxWidth < 380.dp
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = back },
            contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.chat_arrow_back), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(ink))
        }
        val press = remember { MutableInteractionSource() }
        Row(Modifier.weight(1f).guideAnchor(info).moriPress(press).clip(RoundedCornerShape(MoriShapes.radius16))
            .then(if (onInfo == null) Modifier else Modifier.clickable(press, indication = null, role = Role.Button, onClick = onInfo)
                .clearAndSetSemantics { contentDescription = info; role = Role.Button })
            .padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)) {
            Box {
                FriendAvatar(name.orEmpty(), profile?.avatar, profile?.avatarAt ?: 0L, if (compact) 36.dp else 40.dp)
                // "Đang hoạt động": a green dot on the photo, as in a messenger.
                if (subtitle != null && subtitle == stringResource(R.string.chat_active_now)) Box(Modifier.align(Alignment.BottomEnd)
                    .size(13.dp).background(Color.White, CircleShape).padding(2.dp).background(Color(0xFF31C76A), CircleShape))
            }
            Column(Modifier.weight(1f, fill = false)) {
                Text(name ?: stringResource(R.string.chat_title), color = ink,
                    style = MoriTypography.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, color = ink.copy(alpha = .65f), style = MoriTypography.caption, maxLines = 1)
            }
            if (onInfo != null && !compact) Image(painterResource(R.drawable.line_icon_chevron_right), null, Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(ink.copy(alpha = 0.6f)))
        }
        trailing(compact)
        Spacer(Modifier.width(if (compact) 4.dp else 8.dp))
    }
    }
}

@Composable
private fun Messages(items: List<ChatItem>, friendName: String, profile: FriendProfile?, style: ChatStyle,
    onReact: (String, String?) -> Unit, onOpenShare: (String) -> Unit, onReply: (String) -> Unit,
    onRemove: (String, Boolean) -> Unit, onRemoveShare: (String) -> Unit, loadVoice: suspend (ChatMessage, java.io.File) -> Unit,
    quote: @Composable (String) -> String, canReply: Boolean, canReact: Boolean, jump: String?, onJump: (String) -> Unit,
    onArrived: (String) -> Unit, onReplyMemory: (String) -> Unit, onOpenMapQuote: (String, Boolean) -> Unit,
    seenId: String? = null, typing: Boolean = false) {
    val ink = if (style.theme.dark) Color.White else MoriColorPrimitives.globalText
    if (items.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
            FriendAvatar(friendName, profile?.avatar, profile?.avatarAt ?: 0L, 88.dp)
            Text(friendName, color = ink, style = MoriTypography.h2)
            Text(stringResource(R.string.chat_empty), color = ink.copy(alpha = 0.7f),
                style = MoriTypography.secondary, textAlign = TextAlign.Center)
        }
        return
    }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = items.lastIndex)
    // Things there when the chat opened appear at once; only new ones spring in.
    val first = remember { items.mapTo(HashSet()) { it.key } }
    val previousLast = remember { arrayOf(items.last().key) }
    val index = remember(items, jump) { items.indexOfFirst { it.key == jump } }
    var litKey by remember { mutableStateOf<String?>(null) }
    val glow = remember { Animatable(0f) }
    LaunchedEffect(items.last().key, jump, index) {
        val appended = previousLast[0] != items.last().key
        previousLast[0] = items.last().key
        if (jump != null && index >= 0) {
            list.animateScrollToItem(index)
            litKey = jump
            glow.snapTo(1f)
            onArrived(jump)
        } else if (jump == null && appended) list.animateScrollToItem(items.lastIndex)
    }
    LaunchedEffect(litKey) {
        if (litKey != null) {
            delay(650)
            glow.animateTo(0f, androidx.compose.animation.core.tween(400))
            litKey = null
        }
    }
    // Owner 2026-12-03: consecutive messages of one side within three minutes form a run (tighter, joined corners).
    val runs = remember(items) {
        items.mapIndexed { i, item ->
            fun side(x: ChatItem?) = (x as? ChatItem.Message)?.message?.let { it.fromMe to (it.sentAtMillis ?: Long.MAX_VALUE) }
            val me = side(item)
            val before = side(items.getOrNull(i - 1))
            val after = side(items.getOrNull(i + 1))
            fun joined(a: Pair<Boolean, Long>?, b: Pair<Boolean, Long>?) = a != null && b != null && a.first == b.first &&
                kotlin.math.abs(b.second - a.second) <= 3 * 60_000L
            !joined(before, me) to !joined(me, after)
        }
    }
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(16.dp)) {
        itemsIndexed(items, key = { _, it -> it.key }) { index, item ->
            val (runFirst, runLast) = runs.getOrElse(index) { true to true }
            val highlighted = if (item.key == litKey) Modifier.drawBehind {
                drawRoundRect(style.theme.panelAccent.copy(alpha = .24f * glow.value), cornerRadius = CornerRadius(18.dp.toPx()))
            } else Modifier
            Column(Modifier.fillMaxWidth().padding(top = if (index == 0) 0.dp else if (runFirst) 8.dp else 2.dp).animateItem().then(highlighted)) {
            Box(Modifier.fillMaxWidth()) {
                when (item) {
                    is ChatItem.Message -> ChatBubble(item.message, fresh = item.key !in first, style.theme, style.quick,
                        first = runFirst, last = runLast,
                        excerpt = item.message.replyTo?.let { quote(it) }, canReply = canReply && !item.message.pending && !item.message.recalled,
                        loadVoice = { loadVoice(item.message, it) }, onReply = { onReply(item.message.id) },
                        onRemove = { onRemove(item.message.id, it) }, onReact = { onReact(item.message.id, it) },
                        canReact = canReact,
                        onQuote = { item.message.replyTo?.let { onJump("m:$it") } },
                        onMemoryQuote = { item.message.shareId?.let { id ->
                            val mapMemory = mapReplyMemoryId(id)
                            if (mapMemory == null) onJump("$MemoryDraftPrefix$id")
                            else onOpenMapQuote(mapMemory, item.message.fromMe)
                        } })
                    is ChatItem.Memory -> androidx.compose.runtime.CompositionLocalProvider(LocalChatTheme provides style.theme) {
                        MemoryBubble(item.share, friendName, fresh = item.key !in first, canReply = canReply,
                            onRemove = { onRemoveShare(item.share.id) }, onReply = { onReplyMemory(item.share.id) }) { onOpenShare(item.share.id) } }
                }
            }
            // "Đã xem": the friend's small photo under the last of my messages they have read (owner 2026-12-03).
            androidx.compose.animation.AnimatedVisibility((item as? ChatItem.Message)?.message?.id == seenId && seenId != null,
                Modifier.align(Alignment.End), enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(),
                exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically()) {
                val seen = stringResource(R.string.groups_seen_by, friendName)
                Box(Modifier.padding(top = 3.dp, end = 4.dp).clearAndSetSemantics { contentDescription = seen }) {
                    FriendAvatar(friendName, profile?.avatar, profile?.avatarAt ?: 0L, 16.dp)
                }
            }
            }
        }
        if (typing) item(key = "typing") {
            Box(Modifier.fillMaxWidth().animateItem()) { TypingBubble(style.theme) }
            LaunchedEffect(Unit) { list.animateScrollToItem(items.size) }
        }
    }
}

/** A memory one of us shared, as a photo card in the conversation; a tap opens it. Mine on the right, theirs on the left. */
@Composable
private fun BoxScope.MemoryBubble(share: SharedMemory, friendName: String, fresh: Boolean, canReply: Boolean, onRemove: () -> Unit,
    onReply: () -> Unit, onOpen: () -> Unit) {
    var actions by remember(share.id) { mutableStateOf(false) }
    if (actions) ChatRemovalSheet(!share.incoming, share.incoming, true, { actions = false }) { onRemove() }
    val mine = !share.incoming
    val title = share.title?.takeIf(String::isNotBlank) ?: stringResource(R.string.chat_memory_untitled)
    val label = stringResource(R.string.chat_memory_open, title)
    val reply = stringResource(R.string.chat_message_reply)
    val alignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart
    val swipe = rememberReplySwipe(share.id, mine, canReply, onReply)
    val press = remember { MutableInteractionSource() }
    val appear = remember { Animatable(if (fresh) 0f else 1f) }
    val theme = LocalChatTheme.current
    val accent = theme.accent.takeIf { it != Color.Unspecified } ?: MoriColorPrimitives.deepWarm
    val paper = MoriColorPrimitives.surface
    val fill = if (mine) accent.copy(alpha = .09f).compositeOver(paper) else paper
    val shape = RoundedCornerShape(MoriShapes.radius20)
    LaunchedEffect(Unit) { if (appear.value < 1f) appear.animateTo(1f, MoriMotion.stiff()) }
    ReplySwipeGlyph(swipe, theme, Modifier.align(alignment))
    Column(Modifier.align(alignment).widthIn(max = 328.dp).fillMaxWidth(.80f).then(swipe.input)
        .graphicsLayer { val v = appear.value; alpha = v; scaleX = 0.85f + 0.15f * v; scaleY = scaleX
            translationX = swipe.shift.value
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (mine) 1f else 0f, 1f) }
        .moriPress(press).clip(shape).background(fill).border(1.dp, accent.copy(alpha = .21f), shape)
        .combinedClickable(press, indication = null, role = Role.Button, onLongClick = { actions = true }, onClick = onOpen)
        .semantics {
            contentDescription = label
            if (canReply) customActions = listOf(CustomAccessibilityAction(reply) { onReply(); true })
        }) {
        if (share.thumbnail != null) BoxWithConstraints(Modifier.fillMaxWidth()) {
            val image = rememberSharedPhoto(share.thumbnail)
            Box(Modifier.fillMaxWidth().height(minOf(maxWidth * .62f, 176.dp)).background(MoriColorPrimitives.softWarm)) {
                if (image != null) Image(image, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (share.thumbnail == null) Image(painterResource(R.drawable.line_icon_image_plus), null,
                Modifier.size(25.dp), colorFilter = ColorFilter.tint(accent))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (mine) stringResource(R.string.chat_memory_mine) else stringResource(R.string.chat_memory_theirs, friendName),
                    color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(title, color = MoriColorPrimitives.globalText, style = MoriTypography.button,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                share.placeName?.takeIf(String::isNotBlank)?.let { place ->
                    Text(place, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(Modifier.size(31.dp).background(accent.copy(alpha = .10f), CircleShape), contentAlignment = Alignment.Center) {
                MoriSheetGlyph(SheetGlyph.Right, accent, Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun Composer(viewModel: ChatViewModel, sending: Boolean, style: ChatStyle, replyingToMemory: Boolean, onSendMemory: () -> Unit) {
    val accent = style.theme.accent.takeIf { it != Color.Unspecified } ?: MoriColorPrimitives.warm
    val placeholder = stringResource(R.string.chat_placeholder)
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var more by remember { mutableStateOf(false) }
    var chooseQuick by remember { mutableStateOf(false) }
    if (chooseQuick) QuickSheet(style.quick, onSave = viewModel::setQuick, onDismiss = { chooseQuick = false })
    val stickerSink = LocalChatBubbleHooks.current?.onSticker
    var stickers by remember { mutableStateOf(false) }
    if (stickers && stickerSink != null) StickerSheet(onPick = stickerSink) { stickers = false }
    // A photo from the system picker (no permission), made small for the chat (owner decision 2026-11-09).
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { chatPhotoBytes(context, uri) }
            if (bytes != null) viewModel.sendPhoto(bytes) else viewModel.photoFailed()
        }
    }
    val attachments = rememberChatAttachments(viewModel, sending) { more = false }
    Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // "+" opens two choices that rise from the field: a memory of mine, or a photo.
        androidx.compose.animation.AnimatedVisibility(more,
            enter = androidx.compose.animation.expandVertically(MoriMotion.stiff()) + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically(MoriMotion.stiff()) + androidx.compose.animation.fadeOut()) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MoreChoice(stringResource(R.string.chat_camera), R.drawable.permission_glyph_camera, attachments.first)
                if (!replyingToMemory) MoreChoice(stringResource(R.string.chat_voice), R.drawable.line_icon_mic, attachments.second)
                MoreChoice(stringResource(R.string.chat_send_memory), R.drawable.line_icon_map_pin) { more = false; onSendMemory() }
                if (stickerSink != null) MoreChoice(stringResource(R.string.sticker_title), R.drawable.line_icon_heart) { more = false; stickers = true }
                MoreChoice(stringResource(R.string.chat_send_photo), R.drawable.line_icon_image_plus) {
                    more = false
                    pick.launch(androidx.activity.result.PickVisualMediaRequest(
                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val addMore = stringResource(R.string.chat_more)
            val turn by androidx.compose.animation.core.animateFloatAsState(if (more) 45f else 0f, MoriMotion.stiff(), label = "plus")
            Box(Modifier.size(48.dp).guideAnchor(addMore, body = stringResource(R.string.guide_chat_attach)).background(if (more) accent else MoriColorPrimitives.surface.copy(alpha = 0.9f), CircleShape)
                .clickable(enabled = !sending, role = Role.Button, onClick = { more = !more })
                .semantics { contentDescription = addMore; stateDescription = if (more) "on" else "off" }, contentAlignment = Alignment.Center) {
                Text("+", Modifier.graphicsLayer { rotationZ = turn }, color = if (more) Color.White else accent,
                    style = MoriTypography.h2)
            }
            Box(Modifier.weight(1f).heightIn(min = 48.dp).background(MoriColorPrimitives.surface.copy(alpha = 0.9f), RoundedCornerShape(24.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (viewModel.draft.text.isEmpty()) {
                    Text(placeholder, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.body)
                }
                BasicTextField(viewModel.draft, Modifier.fillMaxWidth().guideAnchor(placeholder, GuideKind.Field, stringResource(R.string.guide_chat_compose)).semantics { contentDescription = placeholder },
                    textStyle = MoriTypography.body.copy(color = MoriColorPrimitives.globalText),
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                    cursorBrush = SolidColor(MoriColorPrimitives.warm))
            }
            val send = stringResource(R.string.chat_send)
            val canSend = !sending && chatSendable(viewModel.draft.text.toString()) != null
            // Owner 2026-11-16: with nothing typed, the button is the chat's quick reaction, sent in one tap.
            val quick = style.quick.firstOrNull()
            val quickMode = !canSend && viewModel.draft.text.isEmpty() && quick != null
            val sendQuick = stringResource(R.string.chat_send_quick, quick.orEmpty())
            val pop by androidx.compose.animation.core.animateFloatAsState(if (canSend || quickMode) 1f else 0.86f, MoriMotion.stiff(), label = "send")
            val bounce = remember { Animatable(1f) }
            Box(Modifier.size(48.dp).graphicsLayer { scaleX = pop * bounce.value; scaleY = pop * bounce.value }
                .background(if (canSend) accent else if (quickMode) Color.Transparent else MoriColorPrimitives.softWarm, CircleShape)
                .combinedClickable(enabled = canSend || (quickMode && !sending), role = Role.Button,
                    onLongClickLabel = stringResource(R.string.chat_style_quick),
                    onLongClick = if (quickMode) ({ chooseQuick = true }) else null, onClick = {
                    if (canSend) viewModel.send() else {
                        viewModel.sendQuick()
                        scope.launch { bounce.snapTo(1.45f); bounce.animateTo(1f, androidx.compose.animation.core.spring(0.4f, 500f)) }
                    }
                })
                .semantics { contentDescription = if (canSend) send else sendQuick }, contentAlignment = Alignment.Center) {
                androidx.compose.animation.Crossfade(quickMode, label = "sendMode") { asQuick ->
                    if (asQuick) Text(quick.orEmpty(), fontSize = 28.sp)
                    else Image(painterResource(R.drawable.line_icon_send), null, Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(Color.White))
                }
            }
        }
    }
}

@Composable
private fun MoreChoice(label: String, icon: Int, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Row(Modifier.guideAnchor(label).moriPress(press).background(LocalChatTheme.current.panelSurface, CircleShape)
        .clickable(press, indication = null, role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(painterResource(icon), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(LocalChatTheme.current.panelInk))
        Text(label, color = LocalChatTheme.current.panelInk, style = MoriTypography.secondary)
    }
}

/** The chat's theme for parts deep in the list (the memory cards). */
internal val LocalChatTheme = androidx.compose.runtime.staticCompositionLocalOf { ChatThemes.first() }
