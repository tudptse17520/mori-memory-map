package com.mori.memorymap.feature.friends

import com.mori.memorymap.designsystem.moriEntrance
import com.mori.memorymap.designsystem.MoriTileHue
import com.mori.memorymap.designsystem.MoriTileIcon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.moriPress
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
import kotlinx.coroutines.launch

// ---------- 35 Invite ----------

internal enum class InviteMethod { Qr, Code, Link }

/** One-time invitations can be shared as a code or a link. Opening one still requires confirmation. */
@Composable
internal fun InviteScreen(
    viewModel: InviteViewModel, onBack: () -> Unit, onMoriTap: (() -> Unit)? = null, method: InviteMethod? = null,
    onInviteMethod: ((InviteMethod) -> Unit)? = null,
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val template = stringResource(R.string.friends_invite_message)
    val chooser = stringResource(R.string.friends_invite_share)
    val project = remember { com.google.firebase.FirebaseApp.getApps(context).firstOrNull {
        it.name == com.google.firebase.FirebaseApp.DEFAULT_APP_NAME
    }?.options?.projectId }
    var qrOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var qrError by remember { mutableStateOf(false) }
    val qrScope = androidx.compose.runtime.rememberCoroutineScope()
    val pickQr = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && project != null) qrScope.launch {
            val code = readInviteQr(context, uri, project)
            qrError = code == null
            if (code != null) viewModel.prefill(code)
        }
    }
    val plus = remember(context) { com.mori.memorymap.feature.plus.MoriPlusStatus.of(context) }
    val active by plus.active.collectAsState()
    val visible by plus.showToFriends.collectAsState()
    val link = state.invite?.let { invite ->
        project?.let { InviteCodes.webLink(it, invite.code, showPlus = active && visible) }
    }
    if (qrOpen && !state.fromLink) {
        val account = remember { runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.displayName }.getOrNull() }
        InviteQrSheet(viewModel, account?.takeIf { it.isNotBlank() } ?: "Mori") { qrOpen = false }
    }
    val codeLabel = stringResource(R.string.invite_copy_code)
    val linkLabel = stringResource(R.string.invite_copy_link)
    var feedback by remember(state.invite?.code) { mutableStateOf<Int?>(null) }
    var copyCount by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(copyCount) {
        if (feedback != null) { delay(MORI_NOTICE_MILLIS); feedback = null }
    }
    fun copy(value: String, label: String, success: Int) {
        val clip = ClipData.newPlainText(label, value)
        if (android.os.Build.VERSION.SDK_INT >= 33) clip.description.extras = android.os.PersistableBundle().apply {
            putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
        feedback = try {
            requireNotNull(context.getSystemService(ClipboardManager::class.java)).setPrimaryClip(clip)
            success
        } catch (_: RuntimeException) { R.string.invite_copy_failed }
        copyCount++
    }
    val redeemed = state.redeemed
    if (redeemed is RedeemResult.Sent || redeemed == RedeemResult.NotUsable) {
        FriendsFrame(stringResource(R.string.friends_invite_title), onBack, footer = { backdrop ->
            if (redeemed == RedeemResult.NotUsable) {
                Button(stringResource(R.string.friends_redeem_other), backdrop, onClick = viewModel::clearResult)
            }
            Button(stringResource(R.string.friends_back_to_list), backdrop, primary = redeemed != RedeemResult.NotUsable,
                onClick = onBack)
        }) { backdrop ->
            if (redeemed is RedeemResult.Sent) {
                InviteMethodHeading(InviteGlyph.Check, R.string.friends_redeem_sent_title)
                InfoCard(redeemed.inviterName, stringResource(R.string.friends_redeem_sent_body), backdrop)
            } else {
                InviteMethodHeading(InviteGlyph.Retry, R.string.friends_redeem_not_usable_title)
                InfoCard(stringResource(R.string.friends_redeem_not_usable_card),
                    stringResource(R.string.friends_redeem_not_usable_body), backdrop)
            }
        }
        return
    }
    FriendsFrame(stringResource(R.string.friends_invite_title), onBack) { backdrop ->
        if (state.fromLink) {
            InviteIcon(InviteGlyph.Code, large = true)
            InviteCodeForm(viewModel, state, backdrop)
            return@FriendsFrame
        }
        if (method == null && onMoriTap != null && onInviteMethod != null) {
            InviteHub(onMoriTap, onInviteMethod)
            return@FriendsFrame
        }
        if (method == InviteMethod.Qr) {
            InviteMethodHeading(InviteGlyph.Qr, R.string.mori_tap_method_qr, R.string.friends_invite_qr_note)
            Button(stringResource(R.string.invite_qr_mine), backdrop, enabled = project != null) { qrOpen = true }
            if (project != null) Button(stringResource(R.string.invite_qr_read), backdrop, primary = false) {
                qrError = false
                pickQr.launch("image/*")
            }
            if (qrError) Status(stringResource(R.string.invite_qr_bad_image))
            return@FriendsFrame
        }
        if (method == InviteMethod.Code) {
            InviteMethodHeading(InviteGlyph.Code, R.string.friends_invite_code_method)
            InviteCodeForm(viewModel, state, backdrop)
        } else {
            InviteMethodHeading(InviteGlyph.Link, R.string.mori_tap_method_share, R.string.friends_invite_link_note)
        }
        GlassCard(backdrop) {
            Text(stringResource(R.string.friends_my_code), color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            val invite = state.invite
            if (invite != null) {
                val press = remember { MutableInteractionSource() }
                Row(Modifier.fillMaxWidth().moriEntrance(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(InviteCodes.display(invite.code), Modifier.weight(1f, fill = false),
                        color = MoriColorPrimitives.warm, style = MoriTypography.h2)
                    Box(Modifier.size(48.dp).moriPress(press).clip(CircleShape).background(MoriColorPrimitives.softWarm)
                        .clickable(press, indication = null, role = Role.Button, onClickLabel = codeLabel) {
                            copy(invite.code, codeLabel, R.string.invite_code_copied)
                        }.semantics { contentDescription = codeLabel }, contentAlignment = Alignment.Center) {
                        Crossfade(feedback == R.string.invite_code_copied, animationSpec = MoriMotion.smartAnimate(), label = "copyInvite") { copied ->
                            if (copied) Text("✓", color = MoriColorPrimitives.warm, style = MoriTypography.title)
                            else Image(painterResource(R.drawable.line_icon_copy), null, Modifier.size(22.dp),
                                colorFilter = ColorFilter.tint(MoriColorPrimitives.warm))
                        }
                    }
                }
                Secondary(stringResource(R.string.friends_code_valid, formatCaptureDay(invite.expiresAtMillis, full = true)))
            } else {
                Secondary(stringResource(R.string.friends_code_none))
            }
        }
        val invite = state.invite
        if (invite == null) {
            Button(stringResource(if (state.creating) R.string.friends_creating else R.string.friends_create_code), backdrop,
                enabled = !state.creating, onClick = viewModel::createInvite)
        } else if (method != InviteMethod.Code) {
            Button(chooser, backdrop) {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, listOfNotNull(inviteMessage(invite.code, template), link).joinToString("\n"))
                context.startActivity(Intent.createChooser(send, chooser).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            if (link != null) Button(linkLabel, backdrop, primary = false) { copy(link, linkLabel, R.string.invite_link_copied) }
        }
        feedback?.let { Status(stringResource(it)) }
        state.createFailed?.let { Status(stringResource(friendsFailureText(it))) }
    }
}

@Composable
private fun InviteCodeForm(viewModel: InviteViewModel, state: InviteUiState, backdrop: CoreBackdropHandle) {
    Text(stringResource(R.string.friends_enter_code_title), Modifier.semantics { heading() },
        color = MoriColorPrimitives.globalText, style = MoriTypography.title)
    AuthField(viewModel.code, R.string.friends_code_placeholder, R.drawable.settings_icon_user, backdrop,
        error = null, readOnly = state.redeeming, imeAction = ImeAction.Done, onImeAction = viewModel::redeem,
        label = R.string.friends_code_label, capitalization = KeyboardCapitalization.Characters)
    Button(stringResource(if (state.redeeming) R.string.friends_redeeming else R.string.friends_redeem), backdrop,
        primary = false, enabled = !state.redeeming, onClick = viewModel::redeem)
    state.redeemed?.let { Status(stringResource(redeemText(it))) }
    Secondary(stringResource(R.string.friends_invite_note))
}

// ---------- Friends / Requests ----------

/**
 * Friends / Requests 165:355 → Accepted 165:384 / Request rejected 502:1110 (UI16 E2). Requests made with my code
 * can be accepted; my own requests wait for the other person and can be withdrawn.
 */
@Composable
internal fun RequestsScreen(viewModel: RequestsViewModel, onBack: () -> Unit, onInvite: () -> Unit) {
    val state by viewModel.state.collectAsState()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    val outcome = state.outcome
    if (outcome is RequestOutcome.Accepted || outcome is RequestOutcome.Declined) {
        val accepted = outcome is RequestOutcome.Accepted
        val name = (outcome as? RequestOutcome.Accepted)?.name ?: (outcome as RequestOutcome.Declined).name
        FriendsFrame(stringResource(if (accepted) R.string.friends_accepted_title else R.string.friends_requests_title),
            onBack, footer = { backdrop ->
                Button(stringResource(R.string.friends_back_to_list), backdrop, onClick = onBack)
            }) { _ ->
            Heading(stringResource(if (accepted) R.string.friends_accepted_heading else R.string.friends_declined_heading, name))
            if (accepted) Secondary(stringResource(R.string.friends_accepted_body))
        }
        return
    }
    FriendsFrame(stringResource(R.string.friends_requests_title), onBack, footer = { backdrop ->
        Button(stringResource(R.string.friends_invite_more), backdrop, primary = false, onClick = onInvite)
    }) { backdrop ->
        Heading(stringResource(R.string.friends_requests_heading))
        when (val requests = state.requests) {
            Loaded.Loading -> LoadingRows()
            is Loaded.Failed -> LoadFailed(requests.failure, backdrop, viewModel::refresh)
            is Loaded.Ready -> {
                if (requests.value.isEmpty()) Secondary(stringResource(R.string.friends_requests_empty))
                for (request in requests.value) {
                    GlassCard(backdrop) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Initial(request.name)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(request.name, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                                Secondary(stringResource(if (request.incoming) R.string.friends_request_incoming
                                    else R.string.friends_request_outgoing))
                            }
                        }
                    }
                    if (request.incoming) {
                        Button(stringResource(R.string.friends_accept), backdrop, enabled = !state.busy) { viewModel.accept(request) }
                        Button(stringResource(R.string.friends_later), backdrop, primary = false, onClick = onBack)
                        InfoCard(stringResource(R.string.friends_request_info_title),
                            stringResource(R.string.friends_request_info_body), backdrop)
                        Button(stringResource(R.string.friends_decline), backdrop, primary = false, enabled = !state.busy) {
                            viewModel.decline(request)
                        }
                    } else {
                        Button(stringResource(R.string.friends_withdraw), backdrop, primary = false, enabled = !state.busy) {
                            viewModel.decline(request)
                        }
                    }
                }
            }
        }
        (outcome as? RequestOutcome.Failed)?.let { Status(stringResource(friendsFailureText(it.failure))) }
    }
}

// ---------- Friend / Manage ----------

/**
 * Friend / Manage 502:907 → Remove confirmation 502:957 → Removed (UI16 E2/E5). "Gửi một ký ức" is added (inferred);
 * Bạn thân, Chặn and Báo cáo say they are not in this build. "Về trang <tên>" is not shown (no friend profile).
 */
@Composable
internal fun FriendManageScreen(viewModel: FriendManageViewModel, onBack: () -> Unit, onShare: () -> Unit,
    onStreak: () -> Unit, onCloseFriends: () -> Unit, onBlock: () -> Unit, onReport: () -> Unit,
    /** "Tuỳ chỉnh đoạn chat": theme, quick reactions, word effects (owner 2026-11-16). */
    customize: @Composable (com.mori.memorymap.designsystem.CoreBackdropHandle) -> Unit = {},
    /** "Vị trí trực tiếp" with this friend (Mori+). */
    live: @Composable (Friend) -> Unit = {}) {
    val state by viewModel.state.collectAsState()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    val friend = (state.friend as? Loaded.Ready)?.value
    val name = friend?.name.orEmpty()
    var notice by remember { mutableStateOf<Int?>(null) }
    when (state.step) {
        ManageStep.Removed -> FriendsFrame(stringResource(R.string.friends_remove_title), onBack, footer = { backdrop ->
            Button(stringResource(R.string.friends_back_to_list), backdrop, onClick = onBack)
        }) { _ -> Heading(stringResource(R.string.friends_removed_heading, name)) }
        ManageStep.ConfirmRemove -> FriendsFrame(stringResource(R.string.friends_remove_title), viewModel::keep, footer = { backdrop ->
            Button(stringResource(R.string.friends_remove), backdrop, enabled = !state.busy, onClick = viewModel::remove)
            Button(stringResource(R.string.friends_keep), backdrop, primary = false, onClick = viewModel::keep)
        }) { backdrop ->
            Heading(stringResource(R.string.friends_remove_heading, name))
            InfoCard(stringResource(R.string.friends_remove_card_title), stringResource(R.string.friends_remove_card_body), backdrop)
            state.failure?.let { Status(stringResource(friendsFailureText(it))) }
        }
        ManageStep.Manage -> Box(Modifier.fillMaxSize()) {
            FriendsFrame(stringResource(R.string.friends_manage_title), onBack) { backdrop ->
                when (val loaded = state.friend) {
                    Loaded.Loading -> LoadingRows()
                    is Loaded.Failed -> LoadFailed(loaded.failure, backdrop, viewModel::refresh)
                    is Loaded.Ready -> if (loaded.value == null) {
                        Secondary(stringResource(R.string.friends_not_friends))
                    } else {
                        // Owner 2026-11-16: the friend's page, reached from the chat's header, like a profile.
                        val shown = state.profile?.name ?: name
                        Column(Modifier.fillMaxWidth().moriEntrance(com.mori.memorymap.designsystem.EntranceStyle.Pop),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FriendAvatar(shown, state.profile?.avatar, state.profile?.avatarAt ?: 0L, 112.dp)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(shown, Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
                                if (friend?.plus == true) com.mori.memorymap.designsystem.MoriPlusBadge()
                            }
                            state.profile?.birthday?.let { md ->
                                val (m, d) = md.split('-').map { it.toInt() }
                                Text("\uD83C\uDF82 " + stringResource(R.string.friend_info_birthday, d, m), color = MoriColorPrimitives.globalSecondaryText,
                                    style = MoriTypography.secondary)
                            }
                        }
                        InfoSection(R.string.friend_info_section_shared)
                        SettingsRowView(stringResource(R.string.friends_send_memory), null, null, backdrop,
                            tile = MoriTileIcon(R.drawable.line_icon_image_plus, MoriTileHue.Coral), onClick = onShare)
                        SettingsRowView(stringResource(R.string.friend_info_streak), null, null, backdrop,
                            tile = MoriTileIcon(R.drawable.line_icon_flame, MoriTileHue.Gold), onClick = onStreak)
                        friend?.let { live(it) }
                        InfoSection(R.string.chat_style_section)
                        customize(backdrop)
                        InfoSection(R.string.friend_info_section_privacy)
                        SettingsRowView(stringResource(R.string.friends_close_friend), null, null, backdrop,
                            tile = MoriTileIcon(R.drawable.line_icon_heart, MoriTileHue.Rose), onClick = onCloseFriends)
                        SettingsRowView(stringResource(R.string.friends_remove), null, null, backdrop,
                            tile = MoriTileIcon(R.drawable.line_icon_users, MoriTileHue.Slate), onClick = viewModel::askRemove)
                        SettingsRowView(stringResource(R.string.friends_block, shown), null, null, backdrop,
                            tile = MoriTileIcon(R.drawable.line_icon_shield_check, MoriTileHue.Danger), onClick = onBlock)
                        SettingsRowView(stringResource(R.string.friends_report), null, null, backdrop,
                            tile = MoriTileIcon(R.drawable.line_icon_info, MoriTileHue.Danger), onClick = onReport)
                    }
                }
            }
            notice?.let { text ->
                LaunchedEffect(text) { delay(MORI_NOTICE_MILLIS); notice = null }
                MoriNotice(stringResource(text), Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

/** A small all-caps heading over a group of rows on the friend's page. */
@Composable
private fun InfoSection(title: Int) {
    Text(stringResource(title).uppercase(), Modifier.padding(top = 8.dp).moriEntrance(), color = MoriColorPrimitives.globalSecondaryText,
        style = MoriTypography.caption)
}
