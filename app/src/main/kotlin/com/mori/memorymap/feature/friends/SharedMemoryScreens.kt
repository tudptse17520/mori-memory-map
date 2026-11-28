package com.mori.memorymap.feature.friends

import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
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
import com.mori.memorymap.feature.map.mainBottomNavHeight
import com.mori.memorymap.feature.memory.formatCaptureDay
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.settings.SettingsRowFallback
import com.mori.memorymap.feature.settings.SettingsRowView
import com.mori.memorymap.feature.settings.SettingsTopNavigation
import java.util.Locale
import kotlinx.coroutines.delay

// ---------- Share a memory with one friend ----------

/**
 * Chat / Share Memory 160:406 "Chọn điều muốn kể" (UI16 E3/E4/E5) for one friend: choose a memory, preview exactly
 * what is sent (embedded thumbnail ≤ 90 KB without EXIF/GPS; precise location only when turned on), send.
 */
@Composable
internal fun ShareToFriendScreen(viewModel: ShareToFriendViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    val name = ((state.friend as? Loaded.Ready)?.value?.name).orEmpty()
    val back = { if (!viewModel.back()) onBack() }
    when (state.step) {
        ShareStep.Sent -> FriendsFrame(stringResource(R.string.friends_share_title), onBack, footer = { backdrop ->
            Button(stringResource(R.string.friends_back_to_list), backdrop, onClick = onBack)
        }) { _ ->
            Heading(stringResource(R.string.friends_share_sent_heading, name))
            Secondary(stringResource(R.string.friends_share_sent_body))
        }
        ShareStep.Preview -> {
            val draft = state.draft ?: return
            FriendsFrame(stringResource(R.string.friends_share_title), back, footer = { backdrop ->
                Secondary(stringResource(R.string.friends_share_only, name))
                Button(stringResource(if (state.sending) R.string.friends_sending else R.string.friends_share_send, name),
                    backdrop, enabled = !state.sending && name.isNotEmpty(), onClick = viewModel::send)
            }) { backdrop ->
                Heading(stringResource(R.string.friends_share_heading))
                // UI17 B4: the photo stands on its own (radius 20) rather than inside the padded card, where a concentric
                // corner would be 16 − 16 = 0.
                Thumbnail(draft.thumbnail)
                GlassCard(backdrop) {
                    Text(draft.title ?: stringResource(R.string.friends_untitled), color = MoriColorPrimitives.globalText,
                        style = MoriTypography.title)
                    Secondary(formatCaptureDay(draft.capturedAt, full = true) +
                        (draft.placeName?.let { " · $it" } ?: ""))
                    draft.note?.let { Secondary(it) }
                }
                if (draft.latitude != null && draft.longitude != null) {
                    val on = draft.preciseLocation
                    val stateText = stringResource(if (on) R.string.friends_precise_on else R.string.friends_precise_off)
                    SettingsRowView(stringResource(R.string.friends_precise_title), stateText, null, backdrop) {
                        viewModel.setPrecise(!on)
                    }
                    // "Lời nhắn địa điểm" (Mori+): the friend opens it only by going there (only with Mori+).
                    val locked = draft.placeLock
                    if (com.mori.memorymap.feature.plus.rememberPlusOn()) SettingsRowView(stringResource(R.string.drop_lock_title), stringResource(if (locked) R.string.drop_lock_on
                        else R.string.drop_lock_off), null, backdrop) { viewModel.setPlaceLock(!locked) }
                }
                InfoCard(stringResource(R.string.friends_share_what_title), stringResource(
                    if (draft.thumbnail != null) R.string.friends_share_what_body else R.string.friends_share_what_no_photo),
                    backdrop)
                state.failure?.let { Status(stringResource(friendsFailureText(it))) }
            }
        }
        ShareStep.Choose -> FriendsFrame(stringResource(R.string.friends_share_title), onBack) { backdrop ->
            Heading(stringResource(R.string.friends_share_heading))
            Secondary(stringResource(R.string.friends_share_choose, name))
            if (state.memories.isEmpty()) Secondary(stringResource(R.string.friends_share_none))
            for (memory in state.memories) {
                SettingsRowView(memory.title ?: stringResource(R.string.friends_untitled),
                    formatCaptureDay(memory.createdAtMillis, full = true) + (memory.placeName?.let { " · $it" } ?: ""),
                    null, backdrop) { viewModel.choose(memory) }
            }
            if (state.preparing) Status(stringResource(R.string.friends_preparing))
        }
    }
}

// ---------- 34 Shared Memory ----------

/**
 * 34 Shared Memory 24:226 for one share (UI16 E3/E5): what was sent, nothing more. The recipient can hide it; the
 * sender can revoke it (Shared content / Delete confirmation 534:1062 layout, inferred).
 */
@Composable
internal fun SharedMemoryScreen(viewModel: SharedMemoryViewModel, onBack: () -> Unit, onReport: () -> Unit) {
    val state by viewModel.state.collectAsState()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    val share = (state.share as? Loaded.Ready)?.value
    val name = share?.otherName?.ifEmpty { null } ?: stringResource(R.string.friends_former_friend)
    when (state.step) {
        SharedStep.Revoked -> FriendsFrame(stringResource(R.string.friends_revoke_title), onBack, footer = { backdrop ->
            Button(stringResource(R.string.friends_back_to_list), backdrop, onClick = onBack)
        }) { _ -> Heading(stringResource(R.string.friends_revoked_heading)) }
        SharedStep.ConfirmRevoke -> FriendsFrame(stringResource(R.string.friends_revoke_title), viewModel::keep, footer = { backdrop ->
            MoriDestructiveButton(stringResource(R.string.friends_revoke_confirm), viewModel::revoke, Modifier.fillMaxWidth())
            Button(stringResource(R.string.friends_revoke_keep), backdrop, primary = false, onClick = viewModel::keep)
        }) { backdrop ->
            Heading(stringResource(R.string.friends_revoke_heading))
            InfoCard(stringResource(R.string.friends_revoke_card_title), stringResource(R.string.friends_revoke_card_body, name),
                backdrop)
            state.failure?.let { Status(stringResource(friendsFailureText(it))) }
        }
        SharedStep.View -> FriendsFrame(stringResource(
            if (share?.incoming == false) R.string.friends_sent_title else R.string.friends_shared_title), onBack,
            footer = if (share == null) null else { backdrop ->
                if (share.incoming) {
                    Button(stringResource(R.string.friends_report), backdrop, primary = false, enabled = !state.busy,
                        onClick = onReport)
                    Button(stringResource(if (share.hidden) R.string.friends_unhide else R.string.friends_hide), backdrop,
                        primary = false, enabled = !state.busy) { viewModel.setHidden(!share.hidden) }
                } else {
                    MoriDestructiveButton(stringResource(R.string.friends_revoke), viewModel::askRevoke, Modifier.fillMaxWidth())
                }
            }) { backdrop ->
            when (val loaded = state.share) {
                Loaded.Loading -> LoadingRows()
                is Loaded.Failed -> LoadFailed(loaded.failure, backdrop, viewModel::refresh)
                is Loaded.Ready -> if (share == null) {
                    Secondary(stringResource(R.string.friends_share_gone))
                } else if (share.incoming && share.placeLock && share.latitude != null && share.longitude != null &&
                    !dropOpened(share.id)) {
                    // "Lời nhắn địa điểm" (Mori+): still buried until the recipient stands there.
                    val drops = com.mori.memorymap.feature.plus.DropStore.of(androidx.compose.ui.platform.LocalContext.current)
                    var opened by remember { mutableStateOf(false) }
                    if (!opened) com.mori.memorymap.feature.plus.LockedDrop(name,
                        com.mori.memorymap.feature.memory.MemoryLocation(share.latitude, share.longitude, 0f)) {
                        drops.open(share.id); opened = true; viewModel.refresh()
                    }
                } else {
                    // Owner request 2026-11-12: react and reply. The burst flies over the photo.
                    Box {
                        Thumbnail(share.thumbnail)
                        ReactionBurst(state.burst, Modifier.matchParentSize())
                    }
                    ReactionSummary(state.reactions, viewModel::react)
                    var picker by remember { mutableStateOf(false) }
                    if (picker) EmojiPickerSheet(onPick = { picker = false; viewModel.react(it) }, onDismiss = { picker = false })
                    ReactionBar(state.reactions.firstOrNull { it.mine }?.emoji, viewModel::react, onMore = { picker = true })
                    ReplyField(viewModel, name)
                    Text(share.title ?: stringResource(R.string.friends_untitled), Modifier.semantics { heading() },
                        color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
                    Secondary(stringResource(if (share.incoming) R.string.friends_share_from else R.string.friends_share_to,
                        name, formatCaptureDay(share.capturedAt, full = true)))
                    share.placeName?.let { Secondary(it) }
                    if (share.latitude != null && share.longitude != null) {
                        Secondary(stringResource(R.string.friends_share_point,
                            String.format(Locale.ROOT, "%.5f, %.5f", share.latitude, share.longitude)))
                    }
                    share.note?.let { Text(it, color = MoriColorPrimitives.globalText, style = MoriTypography.body) }
                    if (share.hidden) Status(stringResource(R.string.friends_share_hidden_line))
                    state.failure?.let { Status(stringResource(friendsFailureText(it))) }
                }
            }
        }
    }
}

/** "Trả lời …": a reply to this share goes to the chat with the other person, quoting it. */
@Composable
private fun ReplyField(viewModel: SharedMemoryViewModel, name: String) {
    val state by viewModel.state.collectAsState()
    val hint = stringResource(R.string.friends_reply_hint, name)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).heightIn(min = 48.dp).background(MoriColorPrimitives.surface.copy(alpha = 0.9f),
            RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 12.dp)) {
            if (viewModel.reply.text.isEmpty()) Text(hint, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.body)
            androidx.compose.foundation.text.BasicTextField(viewModel.reply, Modifier.fillMaxWidth().semantics { contentDescription = hint },
                textStyle = MoriTypography.body.copy(color = MoriColorPrimitives.globalText),
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(MoriColorPrimitives.warm))
        }
        val send = stringResource(R.string.friends_reply_send)
        val canSend = !state.replying && chatSendable(viewModel.reply.text.toString()) != null
        val pop by androidx.compose.animation.core.animateFloatAsState(if (canSend) 1f else 0.86f,
            androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 600f), label = "replySend")
        Box(Modifier.size(48.dp).graphicsLayer { scaleX = pop; scaleY = pop }
            .background(if (canSend) MoriColorPrimitives.warm else MoriColorPrimitives.softWarm, CircleShape)
            .clickable(enabled = canSend, role = Role.Button, onClick = viewModel::sendReply)
            .semantics { contentDescription = send }, contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.line_icon_send), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(Color.White))
        }
    }
    if (state.replied > 0) {
        val serial = state.replied
        var shown by remember(serial) { mutableStateOf(true) }
        LaunchedEffect(serial) { kotlinx.coroutines.delay(2_000); shown = false }
        androidx.compose.animation.AnimatedVisibility(shown) {
            Status(stringResource(R.string.chat_reply_sent))
        }
    }
}

/** Whether a place note was dug up on this device. */
@Composable
internal fun dropOpened(shareId: String): Boolean =
    com.mori.memorymap.feature.plus.DropStore.of(androidx.compose.ui.platform.LocalContext.current).opened(shareId)
