package com.mori.memorymap.feature.control

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mori.memorymap.feature.plus.MoriPlusStatus
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.mori.memorymap.MainActivity
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriTypography
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Push notifications from Mori Admin (owner request 2026-11-15), through Firebase Cloud Messaging topics: "all" for
 * everyone, "plus" while Mori+ is on. The page sends data messages, so Mori draws every notice itself: in the system
 * tray with the Mori logo when the app is closed, and as an animated card sliding down over the app when it is open.
 * No account data goes into a message; the topics are the only targeting.
 */
data class PushNote(
    val id: String, val title: String, val body: String, val plus: Boolean,
    val target: SocialNoticeTarget? = null,
) {
    val chat: Boolean get() = target?.kind == SocialNoticeKind.Chat
}

object MoriPush {
    private const val CHANNEL = "mori-news"
    private const val PREFS = "mori-push"

    /** True while an activity of Mori is on screen (set by MainActivity). */
    @Volatile var foreground = false

    private val incoming = MutableStateFlow<PushNote?>(null)
    val shown = incoming.asStateFlow()

    fun dismiss(id: String) { incoming.update { if (it?.id == id) null else it } }

    fun dismissChat(uid: String) { incoming.update { if (it?.target?.uid == uid) null else it } }

    fun clearAccount(context: Context, uid: String) {
        dismissChat(uid)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.activeNotifications.filter { it.tag == uid }.forEach { manager.cancel(uid, it.id) }
    }

    fun updateTitle(id: String, title: String) {
        incoming.update { if (it?.id == id) it.copy(title = title) else it }
    }

    /** Parses the data the page sends; null when anything is missing or too long. */
    fun parse(data: Map<String, String>): PushNote? {
        val title = data["title"]?.trim()?.take(80)?.ifEmpty { null } ?: return null
        val body = data["body"]?.trim()?.take(300)?.ifEmpty { null } ?: return null
        return PushNote(data["id"]?.take(64) ?: title.hashCode().toString(), title, body, data["audience"] == "plus")
    }

    fun receive(context: Context, note: PushNote) {
        val options = NotificationOptionsStore.of(context).state.value
        if (!options.allows(note.target?.kind)) return
        note.target?.let { target ->
            if (MoriPlusStatus.signedInUid(context) != target.uid) return
            if (target.kind == SocialNoticeKind.Chat) {
                val opts = com.mori.memorymap.feature.friends.ConversationOptionsStore(context, target.uid).read(target.key)
                if (opts.muted || opts.restricted) return
            }
            if (foreground && !options.banners || !foreground && !NotificationManagerCompat.from(context).areNotificationsEnabled()) return
            if (!SocialNoticeReceipts.claim(context, target.uid, note.id)) return
        }
        if (foreground) {
            if (options.banners) incoming.value = note
        } else post(context, note, options)
    }

    /** Topics follow Mori+: everyone is on "all", and on "plus" only while Mori+ is on. Asked again only on change. */
    fun syncTopics(context: Context, plus: Boolean) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val want = if (plus) "all+plus" else "all"
        if (prefs.getString("topics", null) == want) return
        runCatching {
            val fcm = FirebaseMessaging.getInstance()
            fcm.subscribeToTopic("all").addOnSuccessListener {
                val done = { prefs.edit().putString("topics", want).apply() }
                if (plus) fcm.subscribeToTopic("plus").addOnSuccessListener { done() } else fcm.unsubscribeFromTopic("plus").addOnSuccessListener { done() }
            }
        }
    }

    fun setupChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannels(SocialNoticeKind.entries.distinctBy { it.channel }.map { type ->
            NotificationChannel(type.channel, context.getString(when (type) {
                SocialNoticeKind.MapPhoto, SocialNoticeKind.SharedMemory -> R.string.notification_photos
                SocialNoticeKind.FriendRequest, SocialNoticeKind.FriendAccepted -> R.string.notification_friends
                SocialNoticeKind.Reaction -> R.string.notification_reactions
                SocialNoticeKind.Chat -> R.string.notification_chat
            }), NotificationManager.IMPORTANCE_HIGH)
        } + NotificationChannel(CHANNEL, context.getString(R.string.push_channel), NotificationManager.IMPORTANCE_HIGH)
            .apply { description = context.getString(R.string.push_channel_body) })
    }

    private fun post(context: Context, note: PushNote, options: NotificationOptions) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val type = note.target?.kind
        val channel = type?.channel ?: CHANNEL
        val channelLabel = context.getString(type?.label ?: R.string.push_channel)
        setupChannels(context)
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        note.target?.let { SocialNoticeOpen.write(intent, it) }
        val open = PendingIntent.getActivity(context, note.id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val logo = runCatching { BitmapFactory.decodeResource(context.resources, if (note.plus) R.drawable.mori_logo_plus else R.drawable.mori_logo) }.getOrNull()
        val hiddenPreview = if (type != null && !(note.chat && options.previewOnLockScreen)) NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(channelLabel)
            .setContentText(context.getString(if (note.chat) R.string.notification_preview_hidden else R.string.notification_social_hidden))
            .setContentIntent(open).build() else null
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setColor(if (note.plus) 0xFFC98A1F.toInt() else 0xFF2546D6.toInt())
            .setLargeIcon(logo)
            .setContentTitle(note.title)
            .setContentText(note.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(note.body).setBigContentTitle(note.title))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(open)
        if (type != null) {
            builder.setVisibility(if (hiddenPreview == null) NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_PRIVATE)
            if (hiddenPreview != null) builder.setPublicVersion(hiddenPreview)
        }
        if (type != null) builder.setOnlyAlertOnce(true)
        if (note.target == null || MoriPlusStatus.signedInUid(context) == note.target.uid) {
            manager.notify(note.target?.uid, note.id.hashCode(), builder.build())
        }
    }
}

class MoriMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val kind = SocialNoticeKind.entries.firstOrNull { it.wire == data["kind"] }
        if (kind != null) {
            val note = remoteSocialNotice(this, kind, data) ?: return
            // Existing live listeners keep privacy checks, names and unread badges current in the foreground.
            if (MoriPush.foreground && kind in setOf(SocialNoticeKind.Chat, SocialNoticeKind.Reaction)) return
            MoriPush.receive(applicationContext, note)
            return
        }
        MoriPush.parse(message.data)?.let { MoriPush.receive(applicationContext, it) }
    }

    override fun onNewToken(token: String) {
        ChatNotifications.registerCurrentDevice(token)
    }
}

/**
 * The notice while Mori is open: a glass card drops in from the top with a spring, the logo pops, a thin line runs
 * down the seconds it stays; swipe it up or tap it to close. Nothing animates when no notice is showing.
 */
@Composable
fun PushBanner(modifier: Modifier = Modifier, onTarget: (SocialNoticeTarget) -> Unit = {}) {
    val note by MoriPush.shown.collectAsState()
    val accessibility = LocalAccessibilityManager.current
    val baseDuration = if (note?.chat == true) 2_000L else 6_000L
    val duration = accessibility?.calculateRecommendedTimeoutMillis(baseDuration, containsText = true,
        containsControls = true) ?: baseDuration
    LaunchedEffect(note?.id, duration) {
        val id = note?.id ?: return@LaunchedEffect
        delay(duration)
        MoriPush.dismiss(id)
    }
    Box(modifier, contentAlignment = Alignment.TopCenter) {
    AnimatedContent(note, contentKey = { it?.target?.key ?: it?.id }, transitionSpec = {
        (slideInVertically(spring(dampingRatio = 0.83f, stiffness = Spring.StiffnessMediumLow)) { -it } + fadeIn(tween(200)))
            .togetherWith(slideOutVertically(tween(210)) { -it } + fadeOut(tween(160)))
            .using(SizeTransform(clip = false))
    }, label = "push banner") { shown ->
        if (shown == null) return@AnimatedContent
        val scope = rememberCoroutineScope()
        val drag = remember(shown.id) { Animatable(0f) }
        val closeDistance = with(LocalDensity.current) { 36.dp.toPx() }
        val left = remember(shown.id) { Animatable(1f) }
        LaunchedEffect(shown.id, duration) {
            if (duration <= Int.MAX_VALUE) left.animateTo(0f, tween(duration.toInt(), easing = LinearEasing))
        }
        val accent = if (shown.plus) Color(0xFFF2C463) else Color(0xFF7D97FF)
        Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .graphicsLayer { translationY = drag.value; alpha = (1f + drag.value / (closeDistance * 4f)).coerceIn(0f, 1f) }
                    .draggable(rememberDraggableState { d -> scope.launch { drag.snapTo((drag.value + d).coerceAtMost(0f)) } }, Orientation.Vertical,
                        onDragStopped = { v -> if (drag.value < -closeDistance || v < -closeDistance * 16f) MoriPush.dismiss(shown.id) else drag.animateTo(0f, spring()) })
                    .shadow(18.dp, RoundedCornerShape(24.dp), ambientColor = accent, spotColor = accent)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Color(0xF20E1C29), Color(0xF2162A3D))))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                    .clickable(onClickLabel = stringResource(if (shown.target == null) R.string.control_announcement_close else R.string.notification_open_activity)) {
                        MoriPush.dismiss(shown.id)
                        shown.target?.let(onTarget)
                    }
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            ) {
                Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val pop = remember(shown.id) { Animatable(0.4f) }
                    LaunchedEffect(shown.id) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 320f)) }
                    Image(painterResource(if (shown.plus) R.drawable.mori_logo_plus else R.drawable.mori_logo), null,
                        Modifier.size(44.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(RoundedCornerShape(13.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(when {
                            shown.target != null -> shown.target.kind.label
                            shown.plus -> R.string.push_from_plus
                            else -> R.string.push_from_mori
                        }), color = accent, style = MoriTypography.caption)
                        Text(shown.title, color = Color.White, style = MoriTypography.body, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(shown.body, color = Color.White.copy(alpha = 0.86f), style = MoriTypography.secondary,
                            maxLines = if (shown.chat) 2 else 5, overflow = TextOverflow.Ellipsis)
                    }
                    if (shown.target != null) Image(painterResource(R.drawable.detail_icon_back), null,
                        Modifier.size(17.dp).graphicsLayer { rotationZ = 180f },
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(accent))
                }
                Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.08f))) {
                    Box(Modifier.matchParentSize().graphicsLayer {
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                        scaleX = left.value
                    }.background(Brush.horizontalGradient(listOf(accent, Color(0xFF39D0BF)))))
                }
            }
        }
    }
    }
}
