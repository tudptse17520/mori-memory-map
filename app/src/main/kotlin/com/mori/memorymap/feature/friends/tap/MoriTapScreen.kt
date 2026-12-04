package com.mori.memorymap.feature.friends.tap

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.MoriActionSheet
import com.mori.memorymap.designsystem.MoriBottomSheet
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriSheetAction
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.friends.Button
import com.mori.memorymap.feature.friends.FriendsFrame
import com.mori.memorymap.feature.friends.Heading
import com.mori.memorymap.feature.friends.InviteMethod
import com.mori.memorymap.feature.friends.Secondary
import com.mori.memorymap.feature.friends.Status

@Composable
internal fun MoriTapScreen(
    model: MoriTapViewModel,
    current: Boolean,
    onBack: () -> Unit,
    onChat: (String) -> Unit,
    onProfile: (String) -> Unit,
    onRequests: () -> Unit,
    onInviteMethod: (InviteMethod) -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val transport = remember(activity) { activity?.let(::MoriTapNfc) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val visible = current && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    val view = LocalView.current
    var methodsOpen by remember { mutableStateOf(false) }
    val leave = {
        model.dispatch(TapAction.Cancel)
        onBack()
    }
    BackHandler(enabled = current, onBack = leave)

    LaunchedEffect(visible, methodsOpen, state.phase, state.capabilities) {
        model.dispatch(if (visible && !methodsOpen) TapAction.Listen else TapAction.PauseListening)
    }

    // Owner 2026-12-03: touching works without NFC too — Bluetooth when the phones nearly touch, and the bump itself.
    val context = androidx.compose.ui.platform.LocalContext.current
    val nearbyScope = androidx.compose.runtime.rememberCoroutineScope()
    val ble = remember(context) { MoriTapBle(context) }
    val bump = remember(context) { MoriTapBump(context, nearbyScope) }
    var blePermitted by remember { mutableStateOf(ble.permitted()) }
    val askBle = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { blePermitted = ble.permitted() }
    val nearbyOffer = state.offer
    if (visible && state.phase == TapPhase.Intro && nearbyOffer != null) {
        LifecycleResumeEffect(nearbyOffer, blePermitted) {
            val found: (String) -> Unit = { peer -> model.dispatch(TapAction.Nearby(peer)) }
            val running = listOfNotNull(
                if (blePermitted && ble.supported()) ble.start(nearbyOffer, found) else null,
                if (bump.supported()) bump.start(nearbyOffer, onBump = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }, onFound = found) else null,
            )
            onPauseOrDispose { running.forEach { runCatching { it.close() } } }
        }
    }

    if (current && activity != null && transport != null) {
        LifecycleResumeEffect(transport) {
            fun refresh() = model.dispatch(TapAction.Hardware(transport.capabilities()))
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) { refresh() }
            }
            ContextCompat.registerReceiver(activity, receiver, IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED),
                ContextCompat.RECEIVER_EXPORTED)
            refresh()
            onPauseOrDispose { activity.unregisterReceiver(receiver) }
        }
        val radio = state.radio
        val offer = state.offer
        if (radio != null && state.capabilities?.supports(radio.role) == true) {
            LifecycleResumeEffect(transport, radio, offer) {
                val active = runCatching {
                    val reading = { model.dispatch(TapAction.Reading(radio)) }
                    // Both phones on this screen: take turns offering my code and reading theirs (no roles to choose).
                    if (radio.automatic && offer != null && state.capabilities?.supports(TapRole.Share) == true) {
                        transport.alternate(offer, radio.deadline) { token -> model.dispatch(TapAction.Read(radio, token, true)) }
                    } else when (radio.role) {
                        TapRole.Share -> transport.share(checkNotNull(radio.token), radio.deadline, reading)
                        TapRole.Connect -> transport.connect(radio.automatic, reading) { token, stop ->
                            model.dispatch(TapAction.Read(radio, token, stop))
                        }
                    }
                }.getOrElse {
                    model.dispatch(TapAction.RadioFailed(radio))
                    null
                }
                onPauseOrDispose {
                    active?.close()
                    if (radio.automatic) model.dispatch(TapAction.PauseListening)
                }
            }
        }
    }

    FriendsFrame(stringResource(R.string.mori_tap_name), leave) { backdrop ->
        AnimatedContent(
            targetState = state,
            contentKey = { if (it.phase == TapPhase.Exchanging) TapPhase.Waiting else it.phase },
            transitionSpec = {
                fadeIn(MoriMotion.smartAnimate()) togetherWith fadeOut(MoriMotion.smartAnimate())
            },
            label = "moriTap",
        ) { shown ->
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (shown.phase) {
                    TapPhase.Intro, TapPhase.Error -> {
                        val cap = shown.capabilities
                        if (cap?.reader == true) {
                            TapNfcStatus(cap.enabled)
                        }
                        TapPhones(repeatApproach = shown.phase == TapPhase.Intro && cap?.enabled == true,
                            exchanging = false, animate = visible && state.phase == shown.phase)
                        Heading(stringResource(R.string.mori_tap_title))
                        if (shown.phase == TapPhase.Intro && cap?.enabled == true && cap.hce) {
                            Secondary(stringResource(R.string.mori_tap_choose_roles))
                        }
                        if (shown.radio?.automatic == true) {
                            Secondary(stringResource(R.string.mori_tap_auto_listening))
                        }
                        shown.notice?.let { TapFeedback(stringResource(it.message())) }
                        if (shown.phase == TapPhase.Intro) {
                            Secondary(stringResource(R.string.mori_tap_nearby_body))
                            if (ble.supported() && !blePermitted) {
                                Button(stringResource(R.string.mori_tap_ble_allow), backdrop, primary = false) { askBle.launch(ble.permissions()) }
                            } else if (ble.supported() && !ble.enabled()) {
                                TapFeedback(stringResource(R.string.mori_tap_ble_off))
                            }
                        }
                        if (cap?.reader == false && shown.notice != TapNotice.NoNfc) {
                            TapFeedback(stringResource(R.string.mori_tap_no_nfc))
                        } else if (cap?.reader == true && !cap.enabled) {
                            Button(stringResource(R.string.mori_tap_settings), backdrop) {
                                runCatching { activity?.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
                                    .recoverCatching { activity?.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
                            }
                        } else {
                            if (cap?.hce == false && shown.notice != TapNotice.NoHce) {
                                TapFeedback(stringResource(R.string.mori_tap_no_hce))
                            }
                            if (shown.notice == TapNotice.AlreadyFriends) {
                                shown.match?.let { match -> Button(stringResource(R.string.mori_tap_chat), backdrop) { onChat(match.pair) } }
                            }
                            if (shown.notice == TapNotice.Pending) {
                                Button(stringResource(R.string.friends_requests_title), backdrop, onClick = onRequests)
                            }
                            TapRoleButtons(shown, model, backdrop)
                        }
                    }
                    TapPhase.Preparing, TapPhase.Waiting, TapPhase.Exchanging, TapPhase.Identifying -> {
                        val waiting = shown.phase == TapPhase.Waiting || shown.phase == TapPhase.Exchanging
                        TapPhones(repeatApproach = waiting,
                            exchanging = shown.phase == TapPhase.Exchanging || shown.phase == TapPhase.Identifying,
                            animate = visible && state.radio != null && state.radio == shown.radio)
                        Heading(stringResource(when (shown.phase) {
                            TapPhase.Preparing -> R.string.mori_tap_preparing
                            TapPhase.Identifying -> R.string.mori_tap_loading
                            TapPhase.Exchanging -> R.string.mori_tap_exchanging
                            else -> if (shown.role == TapRole.Share) R.string.mori_tap_ready_share else R.string.mori_tap_ready_connect
                        }))
                        if (waiting) {
                            Secondary(stringResource(R.string.mori_tap_position))
                            Secondary(stringResource(if (shown.role == TapRole.Share)
                                R.string.mori_tap_peer_connect else R.string.mori_tap_peer_share))
                            if (shown.capabilities?.secureNfc == true) Secondary(stringResource(R.string.mori_tap_keep_unlocked))
                        }
                        shown.notice?.let { TapFeedback(stringResource(it.message())) }
                        if (waiting) shown.role?.let { role ->
                            val next = if (role == TapRole.Share) TapRole.Connect else TapRole.Share
                            if (shown.capabilities?.hce == true || next == TapRole.Connect) {
                                Button(stringResource(if (next == TapRole.Connect) R.string.mori_tap_switch_connect
                                    else R.string.mori_tap_switch_share), backdrop, primary = false) {
                                    model.dispatch(TapAction.Start(next))
                                }
                            }
                        }
                        Button(stringResource(R.string.mori_tap_cancel), backdrop, primary = false) { model.dispatch(TapAction.Cancel) }
                    }
                    TapPhase.Review -> shown.match?.let { match ->
                        TapIllustrationPanel {
                            TapAvatars(match, linked = match.iConfirmed || match.theyConfirmed || shown.busy)
                        }
                        Heading(stringResource(R.string.mori_tap_detected))
                    }
                    TapPhase.Connected -> shown.match?.let { match ->
                        TapSuccess(match, visible, model.successPending, playOnce = model::playSuccessOnce, haptic = {
                            view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
                                else HapticFeedbackConstants.KEYBOARD_TAP)
                        })
                        Button(stringResource(R.string.mori_tap_say_hi), backdrop) { onChat(match.pair) }
                        Button(stringResource(R.string.mori_tap_profile), backdrop, primary = false) { onProfile(match.pair) }
                        Button(stringResource(R.string.mori_tap_done), backdrop, primary = false, onClick = leave)
                    }
                }
                if (shown.phase != TapPhase.Connected && shown.phase != TapPhase.Review) {
                    Button(stringResource(R.string.mori_tap_fallback), backdrop, primary = false) {
                        model.dispatch(TapAction.Cancel)
                        methodsOpen = true
                    }
                }
            }
        }
    }

    if (visible && state.phase == TapPhase.Review) {
        state.match?.let { match ->
            // Owner 2026-12-03: the full-screen connection moment (MoriTapConnect.kt).
            TapConnectPopup(match, state.busy, state.notice?.let { stringResource(it.message()) },
                onConfirm = { model.dispatch(TapAction.Confirm) }, onCancel = { model.dispatch(TapAction.Cancel) })
        }
    }
    // Owner 2026-12-03: opening Mori Tap asks to turn on NFC and Bluetooth when they are off (MoriTapReady.kt).
    var radioTick by remember { mutableStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { radioTick++; blePermitted = ble.permitted(); onPauseOrDispose { } }
    val nfcReady = state.capabilities?.let { if (!it.reader) RadioReady.Missing else if (!it.enabled) RadioReady.Off else RadioReady.Ready }
    val bleReady = remember(radioTick, blePermitted) {
        when { !ble.supported() -> RadioReady.Missing; !blePermitted -> RadioReady.NeedsPermission; !ble.enabled() -> RadioReady.Off; else -> RadioReady.Ready }
    }
    var readyAsked by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var readyOpen by remember { mutableStateOf(false) }
    LaunchedEffect(visible, nfcReady, bleReady) {
        if (visible && !readyAsked && nfcReady != null && tapNeedsSetup(nfcReady, bleReady)) { readyAsked = true; readyOpen = true }
    }
    if (visible && readyOpen && nfcReady != null) MoriTapReadyPopup(nfcReady, bleReady, ble.permissions(),
        onChanged = { radioTick++; blePermitted = ble.permitted() }) { readyOpen = false }
    if (visible && methodsOpen) {
        MoriActionSheet(stringResource(R.string.mori_tap_fallback), listOf(
            MoriSheetAction(stringResource(R.string.mori_tap_method_qr)) { onInviteMethod(InviteMethod.Qr) },
            MoriSheetAction(stringResource(R.string.mori_tap_method_code)) { onInviteMethod(InviteMethod.Code) },
            MoriSheetAction(stringResource(R.string.mori_tap_method_share)) { onInviteMethod(InviteMethod.Link) },
        )) { methodsOpen = false }
    }
}

@Composable
private fun TapReviewPopup(match: TapMatch, busy: Boolean, notice: TapNotice?, dispatch: (TapAction) -> Unit) {
    val cancel = { dispatch(TapAction.Cancel) }
    MoriBottomSheet(onDismissRequest = cancel, dismissEnabled = !busy) {
        val backdrop = rememberCoreBackdrop()
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
            .padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TapIllustrationPanel { TapAvatars(match, linked = match.iConfirmed || match.theyConfirmed || busy) }
            Heading(stringResource(if (match.iConfirmed) R.string.mori_tap_wait_consent else R.string.mori_tap_review,
                match.theirs.name))
            TapFeedback(stringResource(if (busy) R.string.mori_tap_confirming else if (match.theyConfirmed)
                R.string.mori_tap_peer_yes else R.string.mori_tap_peer_waiting))
            notice?.let { TapFeedback(stringResource(it.message())) }
            if (!match.iConfirmed) Button(stringResource(R.string.mori_tap_confirm), backdrop, enabled = !busy) {
                dispatch(TapAction.Confirm)
            }
            Button(stringResource(if (match.iConfirmed) R.string.mori_tap_cancel else R.string.mori_tap_decline),
                backdrop, primary = false, enabled = !busy, onClick = cancel)
        }
    }
}

@Composable
private fun TapNfcStatus(enabled: Boolean) {
    Row(
        Modifier.fillMaxWidth().background(MoriColorPrimitives.surface, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val dot = if (enabled) MoriColorPrimitives.warm else MoriColorPrimitives.globalSecondaryText
        Box(Modifier.size(8.dp).background(dot, CircleShape))
        Secondary(stringResource(if (enabled) R.string.mori_tap_status_on else R.string.mori_tap_status_off))
    }
}

@Composable
private fun TapFeedback(message: String) {
    Box(Modifier.fillMaxWidth().background(MoriColorPrimitives.surface, RoundedCornerShape(16.dp))
        .padding(horizontal = 16.dp, vertical = 12.dp)) {
        Status(message)
    }
}

@Composable
private fun ColumnScope.TapRoleButtons(state: TapUi, model: MoriTapViewModel, backdrop: CoreBackdropHandle) {
    val role = state.role
    if (role != null && (role == TapRole.Connect || state.capabilities?.hce == true)) {
        Button(stringResource(R.string.mori_tap_retry), backdrop) { model.dispatch(TapAction.Start(role)) }
    }
    if (state.capabilities?.hce == true && role != TapRole.Share) {
        Button(stringResource(R.string.mori_tap_share), backdrop) { model.dispatch(TapAction.Start(TapRole.Share)) }
    }
    if (role != TapRole.Connect) {
        Button(stringResource(R.string.mori_tap_connect), backdrop, primary = state.capabilities?.hce != true) {
            model.dispatch(TapAction.Start(TapRole.Connect))
        }
    }
}

private fun TapNotice.message() = when (this) {
    TapNotice.NoNfc -> R.string.mori_tap_no_nfc
    TapNotice.Off -> R.string.mori_tap_off
    TapNotice.NoHce -> R.string.mori_tap_no_hce
    TapNotice.Locked -> R.string.mori_tap_keep_unlocked
    TapNotice.Radio -> R.string.mori_tap_radio_failed
    TapNotice.Lost -> R.string.mori_tap_lost
    TapNotice.Expired -> R.string.mori_tap_expired
    TapNotice.Offline -> R.string.mori_tap_offline
    TapNotice.AlreadyFriends -> R.string.mori_tap_already
    TapNotice.Pending -> R.string.mori_tap_pending
    TapNotice.Own -> R.string.mori_tap_own
    TapNotice.Unavailable -> R.string.mori_tap_unavailable
    TapNotice.ShareUnavailable -> R.string.mori_tap_share_unavailable
    TapNotice.Declined -> R.string.mori_tap_declined
    TapNotice.SignIn -> R.string.mori_tap_sign_in
    TapNotice.Server -> R.string.mori_tap_error
}
