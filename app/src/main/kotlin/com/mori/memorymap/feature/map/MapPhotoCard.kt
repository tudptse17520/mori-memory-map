package com.mori.memorymap.feature.map

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import com.mori.memorymap.feature.capture.rememberThumbnail
import com.mori.memorymap.feature.friends.EmojiPickerSheet
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.friends.MoriEmojiButton
import com.mori.memorymap.feature.friends.CHAT_MAX_CHARS
import com.mori.memorymap.feature.friends.chatSendable
import com.mori.memorymap.feature.friends.friendsFailureText
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.formatCaptureDay
import com.mori.memorymap.feature.profile.ProfileExtrasStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@Composable
private fun bytesImage(bytes: ByteArray?): Bitmap? = produceState<Bitmap?>(null, bytes) {
    value = bytes?.let { withContext(Dispatchers.IO) { BitmapFactory.decodeByteArray(it, 0, it.size) } }
}.value

/** The map's photo preview keeps navigation in the header and actions beneath each photo. */
@Composable
internal fun MapPhotoCard(own: List<Memory>, friends: List<FriendMemoryPin>, photo: (Memory) -> File?,
    open: (String) -> Unit, close: () -> Unit) {
    val total = own.size + friends.size
    if (total == 0) { LaunchedEffect(Unit) { close() }; return }
    val pages = rememberPagerState { total }
    val scope = rememberCoroutineScope()
    val page = pages.currentPage.coerceIn(0, total - 1)
    val activity = LocalMapActivity.current
    val viewedPin = friends.getOrNull(pages.settledPage)?.shareId
    LaunchedEffect(viewedPin) { viewedPin?.let(activity.markPinSeen) }
    MoriBottomSheet(onDismissRequest = close) {
        HorizontalPager(pages, pageSpacing = 12.dp, verticalAlignment = Alignment.Top, modifier = Modifier.weight(1f, fill = false)) { position ->
            val peer = friends.getOrNull(position)
            val mine = own.getOrNull(position - friends.size)
            val capture = peer?.capturedAt ?: mine?.createdAtMillis ?: return@HorizontalPager
            var sentFlight by remember(peer?.shareId) { mutableStateOf<Pair<Int, String>?>(null) }
            var flash by remember(peer?.shareId) { mutableIntStateOf(0) }
            LaunchedEffect(sentFlight) {
                if (sentFlight != null) {
                    delay(1_400)
                    sentFlight = null
                }
            }
            val name = peer?.friendName ?: stringResource(R.string.map_pin_me)
            val cover = if (peer != null) bytesImage(peer.thumbnail) else rememberThumbnail(mine?.let(photo), 960)
            val face = if (peer != null) bytesImage(peer.avatar) else {
                val store = ProfileExtrasStore.of(LocalContext.current)
                val version by store.avatarVersion.collectAsState()
                key(version) { rememberThumbnail(store.avatarFile, 128) }
            }
            val accent = if (peer == null) MoriColorPrimitives.deepWarm else Color(friendRing(peer.authorUid.ifEmpty { name }))
            val title = (peer?.title ?: mine?.title)?.takeIf { it.isNotBlank() } ?: stringResource(R.string.map_pin_memory)
            val place = (peer?.placeName ?: mine?.placeName)?.takeIf { it.isNotBlank() }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 3.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(44.dp).border(1.dp, accent.copy(alpha = .62f), CircleShape).padding(3.dp)
                        .clip(CircleShape).background(accent.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
                        if (face == null) Text(name.take(1).uppercase(), color = MoriColorPrimitives.globalText, style = MoriTypography.button)
                        else Image(face.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MoriTypography.button, color = MoriColorPrimitives.globalText,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(formatCaptureDay(capture, full = true), style = MoriTypography.caption,
                            color = MoriColorPrimitives.globalSecondaryText)
                    }
                    MoriSheetIcon(stringResource(R.string.map_pin_close), SheetGlyph.Close, close)
                }
                val frame = RoundedCornerShape(20.dp)
                Box(Modifier.fillMaxWidth().heightIn(max = 248.dp).aspectRatio(1.50f).clip(frame)
                    .background(Brush.linearGradient(listOf(accent.copy(alpha = .22f), MoriColorPrimitives.surface)))
                    .border(1.dp, accent.copy(alpha = .16f), frame), contentAlignment = Alignment.Center) {
                    if (cover != null) Image(cover.asImageBitmap(), title, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    else Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(MoriIcons.MapPin), null,
                        Modifier.size(34.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(accent))
                    if (mine != null) MemoryReactionBurst(mine.id, Modifier.align(Alignment.Center), active = pages.settledPage == position)
                    sentFlight?.let { (sequence, emoji) ->
                        key(sequence) { MemoryEmojiFlight(listOf(emoji), Modifier.align(Alignment.Center)) }
                    }
                }
                Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, Modifier.semantics { heading() }, style = MoriTypography.title, color = MoriColorPrimitives.globalText)
                    if (place != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(MoriIcons.MapPin), null, Modifier.size(15.dp),
                            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MoriColorPrimitives.deepWarm))
                        Text(place, style = MoriTypography.caption, color = MoriColorPrimitives.globalSecondaryText)
                    }
                }
                if (peer != null && activity.react != null) {
                    key(peer.shareId) {
                        PinReactionButton(peer, activity.reactions.sent[peer.shareId], activity.react) { emoji ->
                            sentFlight = ++flash to emoji
                        }
                    }
                }
                if (peer != null && activity.reply != null) {
                    key(peer.shareId) { MapPinReply(peer, activity.reply) }
                }
                if (mine != null) {
                    val reactions = activity.reactions.received[mine.id].orEmpty()
                    if (reactions.isNotEmpty()) FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        reactions.take(4).forEach { reaction ->
                            Text(listOfNotNull(reaction.emoji, reaction.actorName).joinToString(" "),
                                Modifier.clip(CircleShape).background(MoriColorPrimitives.surface).padding(horizontal = 9.dp, vertical = 5.dp),
                                color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
                        }
                        if (reactions.size > 4) Text("+${reactions.size - 4}", color = MoriColorPrimitives.globalSecondaryText,
                            style = MoriTypography.caption)
                    }
                    MoriSheetButton(stringResource(R.string.map_pin_open), { close(); open(mine.id) },
                        Modifier.fillMaxWidth(), prominent = true, glyph = SheetGlyph.Right)
                }
            }
        }
        if (total > 1) Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            MoriSheetIcon(stringResource(R.string.map_pin_previous), SheetGlyph.Left, enabled = page > 0,
                onClick = { scope.launch { pages.animateScrollToPage((page - 1).coerceAtLeast(0)) } })
            Text(stringResource(R.string.map_pin_page, page + 1, total), color = MoriColorPrimitives.globalSecondaryText,
                style = MoriTypography.caption)
            MoriSheetIcon(stringResource(R.string.map_pin_next), SheetGlyph.Right, enabled = page + 1 < total,
                onClick = { scope.launch { pages.animateScrollToPage((page + 1).coerceAtMost(total - 1)) } })
        }
    }
}

@Composable
private fun MapPinReply(pin: FriendMemoryPin, send: suspend (FriendMemoryPin, String, String) -> FriendsResult<Unit>) {
    var draft by rememberSaveable { mutableStateOf("") }
    var requestId by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val press = remember { MutableInteractionSource() }
    val placeholder = stringResource(R.string.map_pin_reply_placeholder)
    val body = chatSendable(draft)
    val enabled = body != null && !busy
    val shape = RoundedCornerShape(22.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(MoriColorPrimitives.surface)
        .border(1.dp, MoriColorPrimitives.deepWarm.copy(alpha = .22f), shape)
        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicTextField(draft, { value ->
            if (value.length <= CHAT_MAX_CHARS) { draft = value; requestId = null; feedback = 0 }
        }, Modifier.weight(1f).semantics { contentDescription = placeholder }, enabled = !busy, maxLines = 3,
            textStyle = MoriTypography.body.copy(color = MoriColorPrimitives.globalText),
            cursorBrush = SolidColor(MoriColorPrimitives.deepWarm), decorationBox = { field ->
                Box(Modifier.heightIn(min = 36.dp).padding(vertical = 7.dp), contentAlignment = Alignment.CenterStart) {
                    if (draft.isEmpty()) Text(placeholder, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                    field()
                }
            })
        val action = stringResource(R.string.chat_send)
        Box(Modifier.size(48.dp).moriPress(press).clip(CircleShape)
            .background(if (enabled) MoriColorPrimitives.deepWarm else MoriColorPrimitives.softWarm)
            .clickable(press, indication = null, enabled = enabled, role = Role.Button) {
                val message = body ?: return@clickable
                val id = requestId ?: UUID.randomUUID().toString().also { requestId = it }
                busy = true
                feedback = 0
                scope.launch {
                    try {
                        when (val result = send(pin, id, message)) {
                            is FriendsResult.Failed -> feedback = friendsFailureText(result.failure)
                            is FriendsResult.Ok -> { draft = ""; requestId = null; feedback = R.string.map_pin_reply_sent }
                        }
                    } finally { busy = false }
                }
            }.semantics { contentDescription = action }, contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.line_icon_send), null, Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(if (enabled) Color.White else MoriColorPrimitives.deepWarm))
        }
    }
    val status = if (busy) R.string.chat_sending else feedback
    if (status != 0) Text(stringResource(status), Modifier.padding(horizontal = 8.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
}

private val MapQuickEmoji = listOf("❤️", "😂", "🥹", "🔥")

@Composable
private fun PinReactionButton(pin: FriendMemoryPin, sent: MapMemoryReaction?,
    react: suspend (FriendMemoryPin, String?) -> FriendsResult<Unit>, onReacted: (String) -> Unit) {
    var picker by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val save: (String) -> Unit = { emoji ->
        picker = false
        busy = true
        error = false
        scope.launch {
            try {
                val next = emoji.takeUnless { it == sent?.emoji }
                when (react(pin, next)) {
                    is FriendsResult.Failed -> error = true
                    is FriendsResult.Ok -> next?.let(onReacted)
                }
            } finally { busy = false }
        }
    }
    if (picker) EmojiPickerSheet(onPick = save, onDismiss = { picker = false },
        panel = MoriColorPrimitives.cream, inkOverride = MoriColorPrimitives.globalText)
    val emojis = if (sent == null || sent.emoji in MapQuickEmoji) MapQuickEmoji else listOf(sent.emoji) + MapQuickEmoji.take(3)
    FlowRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(MoriColorPrimitives.surface).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        emojis.forEach { emoji ->
            MoriEmojiButton(emoji, save, Modifier.width(45.dp), enabled = !busy, checked = sent?.emoji == emoji)
        }
        MoriSheetIcon(stringResource(R.string.map_reaction_pick), SheetGlyph.Plus, { picker = true }, enabled = !busy,
            fill = MoriColorPrimitives.softWarm, ink = MoriColorPrimitives.deepWarm)
    }
    if (error) Text(stringResource(R.string.map_reaction_failed), color = MoriColorPrimitives.globalSecondaryText,
        style = MoriTypography.caption)
}
