package com.mori.memorymap.feature.friends

import androidx.compose.ui.graphics.Brush
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.mori.memorymap.feature.memory.rememberSharedPhoto
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.runtime.State
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.memory.formatCaptureTime
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * A photo chosen for the chat as a small JPEG within [CHAT_PHOTO_MAX_BYTES] (owner decision 2026-11-09: thumbnails
 * through Firestore): the longest edge at most 720 px, the quality lowered until it fits; null when it cannot be read.
 */
internal fun chatPhotoBytes(context: Context, uri: Uri): ByteArray? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 720) sample *= 2
    val decoded = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val edge = max(decoded.width, decoded.height)
    val bitmap = if (edge > 720) Bitmap.createScaledBitmap(decoded, decoded.width * 720 / edge, decoded.height * 720 / edge, true)
        else decoded
    var quality = 86
    while (quality >= 30) {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (out.size() <= CHAT_PHOTO_MAX_BYTES) return out.toByteArray()
        quality -= 10
    }
    null
}.getOrNull()

/** The reactions one can put on a message with a long press: the most used, then "+" in the share screen. */

/**
 * One chat bubble (owner request 2026-11-12): a new message springs in from its sender's side; a reply to a shared
 * memory shows the memory it answers above the text; a photo shows in the bubble; a long press opens a row of quick
 * reactions above it (TalkBack: a "Thả cảm xúc" action per emoji); reactions sit under the bubble.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChatBubble(message: ChatMessage, fresh: Boolean, theme: ChatTheme = ChatThemes.first(),
    quick: List<String> = DefaultQuickReactions, excerpt: String?, canReply: Boolean,
    loadVoice: suspend (java.io.File) -> Unit, onReply: () -> Unit, onRemove: (Boolean) -> Unit, onReact: (String?) -> Unit,
    onQuote: () -> Unit = {}, onMemoryQuote: () -> Unit = {}, canReact: Boolean = true,
    /** Owner 2026-12-03 (a messenger's runs): first/last of my or their consecutive messages shape the corners. */
    first: Boolean = true, last: Boolean = true) {
    // Owner 2026-11-16: the chat's theme colours the bubbles; its quick reactions are the ones offered.
    val reactions = quick.ifEmpty { DefaultQuickReactions }
    val themed = theme.mine.isNotEmpty()
    val mineFill = if (themed) Brush.linearGradient(theme.mine) else androidx.compose.ui.graphics.SolidColor(MoriColorPrimitives.warmFill)
    val theirsFill = if (themed) theme.theirs else MoriColorPrimitives.surface.copy(alpha = 0.9f)
    val view = LocalView.current
    val moving = animatorScale() != 0f
    val enter = remember { Animatable(if (fresh && moving) 0f else 1f) }
    LaunchedEffect(Unit) { if (enter.value < 1f) enter.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 420f)) }
    var reacting by remember { mutableStateOf(false) }
    var options by remember(message.id) { mutableStateOf(false) }
    var viewing by remember(message.id) { mutableStateOf(false) }
    if (viewing) message.photo?.let { ChatPhotoViewer(it) { viewing = false } }
    val swipe = rememberReplySwipe(message.id, message.fromMe, canReply, onReply)
    val big = MoriShapes.radius20
    val small = 6.dp
    val bubble = if (message.fromMe) RoundedCornerShape(big, if (first) big else small, if (last) big else small, big)
        else RoundedCornerShape(if (first) big else small, big, big, if (last) big else small)
    val ink = if (message.fromMe) (if (themed) theme.mineInk else Color.White) else (if (themed) theme.theirsInk else MoriColorPrimitives.globalText)
    // A message that is only one to three emoji shows big, without a bubble (like a sticker).
    val bigEmoji = message.photo == null && !message.hasVoice && message.shareId == null && excerpt == null && isOnlyEmoji(message.text)
    val time = message.sentAtMillis?.let { formatCaptureTime(it) }
    val label = if (message.recalled) stringResource(R.string.chat_recalled) else stringResource(if (message.fromMe) R.string.chat_mine else R.string.chat_theirs,
        message.text.ifEmpty { stringResource(if (message.hasVoice) R.string.chat_voice else R.string.chat_photo) })
    val reply = stringResource(R.string.chat_message_reply)
    val react = stringResource(R.string.chat_react)
    Box(Modifier.fillMaxWidth(), contentAlignment = if (message.fromMe) Alignment.CenterEnd else Alignment.CenterStart) {
        ReplySwipeGlyph(swipe, theme)
        Column(horizontalAlignment = if (message.fromMe) Alignment.End else Alignment.Start) {
            Column(Modifier.widthIn(max = 300.dp)
                .then(swipe.input)
                .graphicsLayer {
                    val e = enter.value
                    transformOrigin = TransformOrigin(if (message.fromMe) 1f else 0f, 1f)
                    scaleX = 0.6f + 0.4f * e
                    scaleY = scaleX
                    alpha = e.coerceIn(0f, 1f)
                    translationX = swipe.shift.value + (1f - e) * (if (message.fromMe) 30f else -30f) * density
                }
                .then(if (bigEmoji) Modifier else if (message.fromMe) Modifier.background(mineFill, bubble) else Modifier.background(theirsFill, bubble))
                .combinedClickable(onClick = { viewing = message.photo != null },
                    onDoubleClick = if (canReact) ({ if (!message.pending && !message.recalled) reacting = true }) else null, onLongClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    options = !message.pending
                })
                .semantics {
                    contentDescription = listOfNotNull(excerpt, label).joinToString(". ")
                    customActions = buildList {
                        if (canReply) add(CustomAccessibilityAction(reply) { onReply(); true })
                        if (canReact && !message.recalled && !message.pending) reactions.forEach { emoji -> add(CustomAccessibilityAction("$react $emoji") { onReact(emoji); true }) }
                    }
                }
                .padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (excerpt != null) {
                    ChatQuote(excerpt, ink, onQuote)
                }
                if (message.shareId != null) {
                    ChatQuote(message.shareTitle?.let { stringResource(R.string.chat_reply_to, it) }
                        ?: stringResource(R.string.chat_reply_to_untitled), ink, onMemoryQuote)
                }
                if (message.hasVoice) VoicePlayback(message.id, message.voiceMillis, ink, onHold = { options = !message.pending }, load = loadVoice)
                message.photo?.let { bytes ->
                    val shape = RoundedCornerShape(14.dp)
                    val photo = rememberSharedPhoto(bytes)
                    Box(Modifier.widthIn(max = 260.dp).fillMaxWidth().height(220.dp).clip(shape)) {
                        if (photo != null) Image(photo, stringResource(R.string.chat_photo), Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop)
                        else Box(Modifier.matchParentSize().background(MoriColorPrimitives.softWarm))
                    }
                }
                if (message.recalled) Text(stringResource(R.string.chat_recalled), color = ink, style = MoriTypography.secondary)
                else if (bigEmoji) Text(message.text, fontSize = 44.sp)
                else if (message.text.isNotEmpty()) {
                    // Owner 2026-12-03: a link opens the app or page it points to.
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val linked = remember(message.text, ink) {
                        androidx.compose.ui.text.buildAnnotatedString { appendLinked(message.text, ink, context) }
                    }
                    Text(linked, color = ink, style = MoriTypography.body)
                }
                Text(if (message.pending) stringResource(R.string.chat_sending)
                    else listOfNotNull(time, if (message.edited) stringResource(R.string.groups_edited) else null).joinToString(" · "),
                    color = if (bigEmoji) (if (theme.dark) Color.White.copy(alpha = 0.7f) else MoriColorPrimitives.globalSecondaryText)
                        else ink.copy(alpha = 0.75f), style = MoriTypography.caption)
            }
            if (message.reactions.isNotEmpty()) {
                Row(Modifier.offset(y = (-6).dp).padding(horizontal = 8.dp).background(MoriColorPrimitives.surface, CircleShape)
                    .border(1.dp, MoriColorPrimitives.hairline, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp)
                    .clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    message.reactions.values.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(4).forEach { (emoji, n) ->
                        Text(if (n > 1) "$emoji$n" else emoji, fontSize = 13.sp)
                    }
                }
            }
            if (options) ChatMessageOptions(message, canReact && message.fromMe && !message.recalled, { options = false }, onRemove)
            if (reacting && canReact && !message.recalled) ChatPanel({ reacting = false }, "chat-reactions") {
                ChatAction(reply, enabled = canReply) { reacting = false; onReply() }
                Row(Modifier.widthIn(max = 300.dp).horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    reactions.forEachIndexed { i, emoji ->
                        val pop = remember { Animatable(0f) }
                        LaunchedEffect(Unit) {
                            kotlinx.coroutines.delay(i * 30L)
                            pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 520f))
                        }
                        Box(Modifier.size(40.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                            .background(if (emoji == message.myReaction) MoriColorPrimitives.softWarm else Color.Transparent, CircleShape)
                            .combinedClickable(onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onReact(if (emoji == message.myReaction) null else emoji)
                                reacting = false
                            }), contentAlignment = Alignment.Center) {
                            Text(emoji, fontSize = 22.sp)
                        }
                    }
                }
            }
        }
    }
}
/** Whether [text] is one to three emoji and nothing else (shown big, like a sticker). Pure. */
internal fun isOnlyEmoji(text: String): Boolean {
    val t = text.trim()
    if (t.isEmpty() || t.length > 24) return false
    var count = 0
    var i = 0
    while (i < t.length) {
        val cp = t.codePointAt(i)
        val type = Character.getType(cp)
        val joiner = cp == 0x200D || cp == 0xFE0F || cp in 0x1F3FB..0x1F3FF || type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()
        val emoji = type == Character.OTHER_SYMBOL.toInt() || type == Character.SURROGATE.toInt() || cp in 0x1F000..0x1FAFF ||
            cp in 0x2600..0x27BF
        when {
            Character.isWhitespace(cp) -> {}
            joiner -> {}
            emoji -> count++
            else -> return false
        }
        i += Character.charCount(cp)
    }
    return count in 1..3
}
internal data class ReplySwipe(val input: Modifier, val shift: State<Float>, val thresholdPx: Float)

@Composable
internal fun rememberReplySwipe(id: String, mine: Boolean, enabled: Boolean, onReply: () -> Unit): ReplySwipe {
    val view = LocalView.current
    val moving = animatorScale() != 0f
    var drag by remember(id, enabled) { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val shift = animateFloatAsState(drag, if (drag != 0f || !moving) snap() else spring(), label = "replySwipe")
    val selectedReply by androidx.compose.runtime.rememberUpdatedState(onReply)
    val threshold = with(androidx.compose.ui.platform.LocalDensity.current) { 52.dp.toPx() }
    val input = if (!enabled) Modifier else Modifier.pointerInput(id, mine, threshold) {
        val direction = if (mine) -1f else 1f
        detectHorizontalDragGestures(
            onDragEnd = {
                if (drag * direction >= threshold) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    selectedReply()
                }
                drag = 0f
            },
            onDragCancel = { drag = 0f },
        ) { change, delta ->
            drag = ((drag + delta) * direction).coerceIn(0f, threshold * 1.4f) * direction
            change.consume()
        }
    }
    return ReplySwipe(input, shift, threshold)
}

@Composable
internal fun ReplySwipeGlyph(swipe: ReplySwipe, theme: ChatTheme, modifier: Modifier = Modifier) {
    Box(modifier.size(36.dp).graphicsLayer {
        val progress = (kotlin.math.abs(swipe.shift.value) / swipe.thresholdPx).coerceIn(0f, 1f)
        alpha = progress
        scaleX = .65f + progress * .35f
        scaleY = scaleX
    }.background(theme.panelSurface, CircleShape), contentAlignment = Alignment.Center) {
        Image(androidx.compose.ui.res.painterResource(R.drawable.chat_reply_arrow), null, Modifier.size(19.dp),
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(theme.panelInk))
    }
}

@Composable
private fun ChatQuote(text: String, ink: Color, open: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(10.dp)).background(ink.copy(alpha = .12f))
        .clickable(role = Role.Button, onClick = open).heightIn(min = 40.dp).padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Image(androidx.compose.ui.res.painterResource(R.drawable.chat_reply_arrow), null, Modifier.size(15.dp),
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(ink))
        Text(text, color = ink, style = MoriTypography.caption, maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}
