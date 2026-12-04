package com.mori.memorymap.feature.settings

import kotlinx.coroutines.launch
import com.mori.memorymap.designsystem.MoriTileIcon
import com.mori.memorymap.designsystem.MoriTileHue
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MORI_NOTICE_MILLIS
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriDestructiveButton
import com.mori.memorymap.designsystem.MoriNotice
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.profile.DeleteAccountDialog
import com.mori.memorymap.feature.profile.DeletionStep
import com.mori.memorymap.feature.profile.ProfileState
import com.mori.memorymap.feature.profile.ProfileViewModel
import kotlinx.coroutines.delay

/**
 * The facts of this build shown under "Trên bản này" (UI15 C3, inferred section, owner to approve). Each is true of
 * the code: memories and photos stay in Mori's storage (no upload service), a photo leaves only through Share, the
 * map loads Vietmap tiles, place names come from the system Geocoder (which may send coordinates to its provider),
 * the account lives in Firebase Authentication.
 */
val PRIVACY_FACTS: List<Int> = listOf(R.string.privacy_fact_device, R.string.privacy_fact_share,
    R.string.privacy_fact_map, R.string.privacy_fact_places, R.string.privacy_fact_journey, R.string.privacy_fact_account)

/**
 * Support 46 Privacy 42:1854 (UI15 C3), from Settings Row/Quyền riêng tư and Profile Row/Quyền riêng tư: Top
 * navigation ("Quyền riêng tư", Action/back → the screen it came from), Privacy/Private, H1 "Ký ức của bạn. Quyết định
 * của bạn.", the rows (Settings row style), the location note and Button/Destructive "Xóa tài khoản".
 * Lines true for this build: Ký ức mặc định "Chỉ mình tôi" (the only audience), Chia sẻ vị trí "Tắt" (Mori shares no
 * location with anyone), Vị trí nền: "Luôn luôn · Hành trình" when Journey has location all the time (2026-12-03), else
 * "Khi dùng ứng dụng" or not allowed; Ký ức chung says "Chưa có trong bản
 * này" (Figma's "Luôn hỏi trước khi chia sẻ" describes shared memories, not built). Bạn thân, Người bị chặn and Xuất
 * dữ liệu (no Figma reaction, nothing built) say so when tapped. Added (inferred): "Trên bản này" ([PRIVACY_FACTS])
 * and "Chính sách quyền riêng tư" (no URL from the owner yet). "Xóa tài khoản" runs Profile's deletion
 * ([DeleteAccountDialog], UI08 C2); afterwards [onSignedOut].
 */
@Composable
internal fun PrivacyScreen(viewModel: ProfileViewModel, onBack: () -> Unit, onSignedOut: () -> Unit,
    onCloseFriends: () -> Unit, onBlocked: () -> Unit, onExport: () -> Unit,
    /** Owner 2026-11-16: every row works. Shared memories and live location, read for real. */
    extras: PrivacyExtrasViewModel? = null, onLive: () -> Unit = {}, onOpenShare: (String) -> Unit = {},
    onPermissions: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val plus = com.mori.memorymap.feature.plus.rememberPlusOn()
    val more by (extras?.state ?: kotlinx.coroutines.flow.MutableStateFlow(PrivacyExtras())).collectAsState()
    androidx.lifecycle.compose.LifecycleResumeEffect(extras) { extras?.refresh(); onPauseOrDispose { } }
    var sheet by remember { mutableStateOf(0) }
    val state by viewModel.state.collectAsState()
    LaunchedEffect(state) { if (state == ProfileState.SignedOut) onSignedOut() }
    val backdrop = rememberCoreBackdrop()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            SettingsTopNavigation(stringResource(R.string.privacy_title), onBack)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)
                .windowInsetsPadding(WindowInsets.navigationBars), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.privacy_heading), Modifier.semantics { heading() },
                    color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
                val off = stringResource(R.string.privacy_off)
                // Owner request 2026-11-11: line icons on coloured tiles instead of Figma's filled glyphs.
                // Owner 2026-11-16: each row does what it says.
                if (plus) {
                    val live = more.liveWith
                    SettingsRowView(stringResource(R.string.privacy_share_location),
                        if (live == null || live == 0) off else pluralStringResource(R.plurals.privacy_live_with, live, live), null,
                        backdrop, tile = MoriTileIcon(R.drawable.line_icon_map_pin, MoriTileHue.Rose), onClick = onLive)
                }
                val shared = more.shares
                SettingsRowView(stringResource(R.string.privacy_shared_memories),
                    if (shared == null) stringResource(R.string.friends_loading) else pluralStringResource(R.plurals.privacy_shared_count, shared.size, shared.size),
                    null, backdrop, tile = MoriTileIcon(R.drawable.line_icon_users, MoriTileHue.Azure), onClick = { sheet = 2 })
                val located = remember(more) {
                    androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                }
                // Journey recording (owner decision 2026-12-03) is the only use of location "all the time".
                val always = remember(more) { com.mori.memorymap.feature.journey.JourneyService.fine(context) &&
                    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q &&
                    com.mori.memorymap.feature.journey.JourneyService.always(context) }
                SettingsRowView(stringResource(R.string.privacy_background_location),
                    stringResource(when { always -> R.string.privacy_background_always; located -> R.string.privacy_background_while_using
                        else -> R.string.permissions_not_allowed }),
                    null, backdrop, tile = MoriTileIcon(R.drawable.line_icon_locate, MoriTileHue.Mint), onClick = onPermissions)
                Text(stringResource(R.string.privacy_location_note), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary)
                for ((title, action) in listOf(
                    R.string.privacy_close_friends to onCloseFriends,
                    R.string.privacy_blocked to onBlocked,
                    R.string.privacy_export to onExport,
                )) {
                    SettingsRowView(stringResource(title), null, null, backdrop, chevron = true, onClick = action)
                }
                SettingsRowView(stringResource(R.string.privacy_policy), null, null, backdrop, chevron = true, onClick = { sheet = 3 })
                PrivacyFacts()
                MoriDestructiveButton(stringResource(R.string.privacy_delete_account), viewModel::startDeletion,
                    Modifier.fillMaxWidth())
                // UI17 B3 (owner decision): the memories on this device stay.
                Text(stringResource(R.string.privacy_delete_keeps), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary)
            }
        }
    }
    when (sheet) {
        2 -> SharedMemoriesSheet(more.shares.orEmpty(), onOpen = { sheet = 0; onOpenShare(it.id) }, onDismiss = { sheet = 0 })
        3 -> PolicySheet(onDismiss = { sheet = 0 })
    }
    val deletion by viewModel.deletion.collectAsState()
    if (deletion.step != DeletionStep.Closed && state is ProfileState.Ready) {
        DeleteAccountDialog(deletion, viewModel.deletionPassword, viewModel::continueDeletion,
            { viewModel.confirmDeletion() }, viewModel::dismissDeletion)
    }
}

/** "Trên bản này" (inferred): a Title and one Secondary line per fact, read as one group. */
@Composable
private fun PrivacyFacts() {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.privacy_facts_title), Modifier.semantics { heading() },
            color = MoriColorPrimitives.globalText, style = MoriTypography.title)
        for (@StringRes fact in PRIVACY_FACTS) {
            Text(stringResource(fact), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
    }
}
