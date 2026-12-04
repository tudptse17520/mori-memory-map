package com.mori.memorymap.feature.memory

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import com.mori.memorymap.feature.friends.CloseFriendGreen
import com.mori.memorymap.feature.friends.CloseFriendStar
import com.mori.memorymap.feature.friends.FriendAvatar
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.friends.friendsFailureText
import com.mori.memorymap.feature.map.LocalMapActivity
import com.mori.memorymap.feature.map.MemoryEmojiFlight
import com.mori.memorymap.feature.map.friendRing
import com.mori.memorymap.feature.onboarding.LocalScreenGuideProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
internal fun PublishedMemoryRail(onOpen: (String) -> Unit) {
    val activity = LocalMapActivity.current
    val feed = activity.feed
    val authors = remember(feed.memories, feed.seen) {
        feed.memories.filter { it.photo != null }.groupBy { it.authorUid }.values.map { posts ->
            posts.firstOrNull { it.key !in feed.seen } ?: posts.first()
        }.sortedBy { it.key in feed.seen }
    }
    if (authors.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.published_friends), Modifier.semantics { heading() },
            color = MoriColorPrimitives.globalText, style = MoriTypography.title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(authors, key = { it.authorUid }) { post ->
                val unread = post.key !in feed.seen
                val press = remember { MutableInteractionSource() }
                Column(Modifier.width(76.dp).moriPress(press).clip(RoundedCornerShape(20.dp))
                    .clickable(press, indication = null, role = Role.Button) { onOpen(post.key) }.padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    val tint = when {
                        !unread -> MoriColorPrimitives.globalSecondaryText.copy(alpha = .25f)
                        post.closeFriends -> CloseFriendGreen
                        else -> MoriColorPrimitives.deepWarm
                    }
                    Box(Modifier.size(54.dp).border(2.dp, tint, CircleShape).padding(4.dp)) {
                        FriendAvatar(post.authorName, post.avatar, post.avatarAt, 46.dp)
                        if (post.closeFriends) CloseFriendStar(Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp))
                    }
                    Text(post.authorName, color = MoriColorPrimitives.globalText, style = MoriTypography.caption,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun PublishedMemoriesScreen(
    start: String?,
    viewModel: PublishedMemoryActionsViewModel,
    onBack: () -> Unit,
    onMap: (String) -> Unit,
) {
    val activity = LocalMapActivity.current
    val feed = activity.feed
    val posts = remember(feed.memories) { feed.memories.filter { it.photo != null } }
    val actions by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    val requested = posts.indexOfFirst { it.key == start }
    val pager = rememberPagerState(initialPage = requested.coerceAtLeast(0)) { posts.size }
    var positioned by rememberSaveable(start) { mutableStateOf(start == null || start == "latest") }
    LaunchedEffect(requested, positioned) {
        if (!positioned && requested >= 0) {
            pager.scrollToPage(requested)
            positioned = true
        }
    }
    val guide = LocalScreenGuideProgress.current
    val guideRevision = guide?.revision
    var guideDone by remember(guide, guideRevision) { mutableStateOf(guide?.shouldOffer(SwipeGuideSurface) != true) }
    var guideOrigin by remember(start, guide, guideRevision) { mutableStateOf<String?>(null) }
    fun finishGuide() {
        guideDone = true
        guide?.finish(SwipeGuideSurface)
    }
    var replyingTo by rememberSaveable { mutableStateOf<String?>(null) }
    val settled = pager.settledPage
    val canGoNext = settled < posts.lastIndex
    val settledPost = posts.getOrNull(settled)
    LaunchedEffect(positioned, settledPost?.key, canGoNext, guideDone) {
        if (!positioned || guideDone || settledPost == null) return@LaunchedEffect
        val origin = posts.indexOfFirst { it.key == guideOrigin }
        if (origin >= 0 && settled > origin) finishGuide()
        else if (origin < 0 && canGoNext) guideOrigin = settledPost.key
    }
    val title = stringResource(R.string.published_friends)
    val next = stringResource(R.string.published_next)
    val motion = animatorScale() > 0f
    val fontScale = LocalDensity.current.fontScale
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
        MoriColorPrimitives.lightPeach, MoriColorPrimitives.background, MoriColorPrimitives.cream,
    ))).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().align(Alignment.CenterHorizontally)
            .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MoriSheetIcon(stringResource(R.string.detail_back), SheetGlyph.Left, onBack,
                modifier = Modifier.size(48.dp), fill = MoriColorPrimitives.surface, ink = MoriColorPrimitives.deepWarm)
            Column(Modifier.weight(1f).semantics {
                if (canGoNext) customActions = listOf(CustomAccessibilityAction(next) {
                    scope.launch { pager.animateScrollToPage(settled + 1) }
                    true
                })
            }) {
                Text(title, Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText, style = MoriTypography.title,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (canGoNext) Text(stringResource(R.string.published_swipe_short), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (posts.size > 1 && fontScale <= 1.3f) {
                Text(stringResource(R.string.published_page, settled.coerceAtMost(posts.lastIndex) + 1, posts.size),
                    Modifier.clip(CircleShape).background(MoriColorPrimitives.surface).padding(horizontal = 9.dp, vertical = 6.dp),
                    color = MoriColorPrimitives.deepWarm, style = MoriTypography.caption.copy(fontFeatureSettings = "tnum"))
            }
        }
        if (posts.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(22.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(if (feed.loading) R.string.published_loading else R.string.published_empty),
                    color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.body)
            }
            return@Column
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val compact = maxHeight < 410.dp || (fontScale > 1.45f && maxHeight < 580.dp)
            VerticalPager(pager, Modifier.fillMaxSize(), key = { posts[it].key }, pageSpacing = 10.dp,
                contentPadding = PaddingValues(vertical = 8.dp)) { page ->
                val post = posts[page]
                val publication = remember(post.key, post.circle) { post.reference }
                val state = actions[post.key] ?: PublicationActions()
                val serverEmoji = activity.reactions.sent[post.key]?.emoji
                LaunchedEffect(publication, serverEmoji, state.acknowledged) {
                    viewModel.reactionSynced(publication, serverEmoji)
                }
                val still = settled == page && !pager.isScrollInProgress
                val map = if (post.location != null) ({ onMap(post.key) }) else null
                PublishedMemoryPage(post, state, state.selection(serverEmoji), compact,
                    onOpened = { if (still) activity.markPinSeen(post.key) },
                    onReact = { viewModel.react(publication, it, serverEmoji) },
                    onReply = { replyingTo = post.key }, onMap = map,
                    showGuide = still && !guideDone && canGoNext && guideOrigin == post.key && replyingTo == null,
                    onGuideShown = ::finishGuide,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        if (motion) {
                            val offset = abs(pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                            scaleX = 1f - .045f * offset
                            scaleY = scaleX
                            alpha = 1f - .22f * offset
                        }
                    },
                    settled = still,
                )
            }
        }
        val replying = posts.firstOrNull { it.key == replyingTo }
        if (replying != null) key(replying.key) {
            val ref = replying.reference
            PublishedReplySheet(replying, actions[ref.key] ?: PublicationActions(),
                onDraft = { viewModel.edit(ref, it) }, onSend = { viewModel.send(ref) }, onClose = { replyingTo = null })
        } else if (replyingTo != null && !feed.loading) SideEffect { replyingTo = null }
    }
}

@Composable
private fun PublishedMemoryPage(
    post: PublishedMemory,
    actions: PublicationActions,
    selected: String?,
    compact: Boolean,
    onOpened: () -> Unit,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onMap: (() -> Unit)?,
    showGuide: Boolean,
    onGuideShown: () -> Unit,
    modifier: Modifier,
    settled: Boolean,
) {
    val bitmap = rememberSharedPhoto(post.photo)
    LaunchedEffect(post.key, bitmap, settled) { if (bitmap != null && settled) onOpened() }
    val tint = if (post.closeFriends) CloseFriendGreen else Color(friendRing(post.authorUid))
    val paper = MoriColorPrimitives.surface
    val ink = MoriColorPrimitives.globalText
    val shape = RoundedCornerShape(25.dp)
    val cardBackground = tint.copy(alpha = if (MoriPalette.dark) .15f else .08f).compositeOver(paper)
    Box(modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 536.dp).fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(paper, cardBackground, paper)))
            .border(1.dp, tint.copy(alpha = if (post.closeFriends) .56f else .22f), shape)
            .then(if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FriendAvatar(post.authorName, post.avatar, post.avatarAt, 40.dp,
                    Modifier.border(1.5.dp, tint, CircleShape).padding(2.dp))
                Column(Modifier.weight(1f)) {
                    Text(post.authorName, color = ink, style = MoriTypography.button, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(formatCaptureDay(post.capturedAt, full = true), color = MoriColorPrimitives.globalSecondaryText,
                        style = MoriTypography.caption)
                }
                if (post.closeFriends) {
                    CloseFriendStar()
                    if (LocalDensity.current.fontScale <= 1.3f) Text(stringResource(R.string.friends_close_label),
                        color = ink, style = MoriTypography.caption, maxLines = 1)
                }
            }
            val media = if (compact) Modifier.heightIn(max = 218.dp) else Modifier.weight(1f, fill = false)
            BoxWithConstraints(media.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val photoShape = RoundedCornerShape(16.dp)
                val image = bitmap
                val description = post.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.published_friends)
                val aspect = image?.let { it.width.toFloat() / it.height } ?: (4f / 5f)
                val width = minOf(maxWidth, maxHeight * aspect)
                val height = minOf(maxHeight, width / aspect)
                Box(Modifier.size(width, height).clip(photoShape)) {
                    if (image != null) {
                        val action = if (onMap == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onMap)
                        Image(image, description, Modifier.matchParentSize().then(action), contentScale = ContentScale.Fit)
                    } else Box(Modifier.matchParentSize().moriSkeleton(photoShape))
                    Box(Modifier.matchParentSize()) {
                        actions.burst?.let { burst ->
                            if (settled) key(burst.sequence) { MemoryEmojiFlight(listOf(burst.emoji), Modifier.align(Alignment.Center)) }
                        }
                        if (showGuide && image != null && height >= 122.dp && width >= 86.dp) {
                            MemorySwipeHand(onGuideShown, Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 8.dp))
                        }
                    }
                }
            }
            post.title?.takeIf { it.isNotBlank() }?.let { text ->
                Text(text, color = ink, style = MoriTypography.button, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            PublishedMemoryFooter(actions, selected, onReact, onReply, onMap)
        }
    }
}

@Composable
internal fun PublishedMemoryViewsButton(memoryId: String) {
    val activity = LocalMapActivity.current
    val viewers = activity.viewers ?: return
    var open by remember(memoryId) { mutableStateOf(false) }
    MoriSheetButton(stringResource(R.string.published_viewers), { open = true }, Modifier.fillMaxWidth(), glyph = SheetGlyph.Right)
    if (open) MemoryViewersSheet(memoryId, viewers) { open = false }
}

@Composable
private fun MemoryViewersSheet(memoryId: String, load: (String) -> Flow<FriendsResult<List<MemoryViewer>>>, close: () -> Unit) {
    val viewers by remember(memoryId) { load(memoryId) }.collectAsState(initial = null)
    MoriBottomSheet(close) {
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.published_viewers), Modifier.weight(1f).semantics { heading() },
                        color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                    MoriSheetIcon(stringResource(android.R.string.cancel), SheetGlyph.Close, close)
                }
            }
            when (val state = viewers) {
                null -> item { Text(stringResource(R.string.published_loading), color = MoriColorPrimitives.globalSecondaryText) }
                is FriendsResult.Failed -> item { Text(stringResource(friendsFailureText(state.failure)), color = MoriColorPrimitives.globalText) }
                is FriendsResult.Ok -> {
                    if (state.value.isEmpty()) item {
                        Text(stringResource(R.string.published_no_views), color = MoriColorPrimitives.globalSecondaryText)
                    } else {
                        item { Text(pluralStringResource(R.plurals.published_view_count, state.value.size, state.value.size),
                            style = MoriTypography.caption, color = MoriColorPrimitives.globalSecondaryText) }
                        items(state.value, key = { it.uid }) { viewer ->
                            val name = viewer.name ?: stringResource(R.string.safety_anonymous)
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(MoriColorPrimitives.surface)
                                .padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                FriendAvatar(name, viewer.avatar, viewer.avatarAt, 36.dp)
                                Text(name, Modifier.weight(1f), style = MoriTypography.button, color = MoriColorPrimitives.globalText)
                                Text(formatCaptureTime(viewer.time), style = MoriTypography.caption, color = MoriColorPrimitives.globalSecondaryText)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(9.dp)) }
        }
    }
}
