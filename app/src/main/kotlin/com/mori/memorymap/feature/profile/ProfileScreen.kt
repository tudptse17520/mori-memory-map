package com.mori.memorymap.feature.profile

import com.mori.memorymap.feature.onboarding.guideAnchor

import com.mori.memorymap.designsystem.MoriStaticGlass
import com.mori.memorymap.designsystem.MoriTileIcon
import com.mori.memorymap.designsystem.MoriTileHue
import com.mori.memorymap.designsystem.MoriRowChevron
import com.mori.memorymap.designsystem.MoriIconTile
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.moriEntrance
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.mori.memorymap.feature.more.YearCover
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.designsystem.glyphTint
import com.mori.memorymap.feature.map.MainBottomNav
import com.mori.memorymap.feature.map.MainTab
import com.mori.memorymap.feature.map.mainBottomNavHeight
import com.mori.memorymap.feature.onboarding.calmBackground
import java.time.Year

/** Where I.1 Profile leads (prototype reactions; Edit profile has none). The host maps these to routes. */
enum class ProfileDestination { YearStatistics, EditProfile, SavedMemories, Settings, MoriPlus, Passport }

/**
 * I.1 Profile 34:1487 for the signed-in account: avatar initials, name, email and "Tham gia từ" from the provider only.
 * Figma's statistics (memories / places / friends) and collections are sample content that needs data this build does
 * not have: not shown. The rows lead to screens that are not built (reported by the host). "Đăng xuất" is not in Figma
 * (technical addition, owner decision UI06.8): it ends the session and returns to the guest Memory Map. "Xoá tài khoản"
 * under it is not in Figma either (UI08 C2, approval pending UI08.8): [DeleteAccountDialog].
 */
@Composable
internal fun ProfileScreen(
    viewModel: ProfileViewModel,
    onSelect: (MainTab) -> Unit,
    onNavigate: (ProfileDestination) -> Unit,
    onSignedOut: () -> Unit,
    extras: ProfileExtrasStore? = null,
    qr: com.mori.memorymap.feature.friends.InviteViewModel? = null,
    /** A Mori+ feature from the shelf on this screen (owner 2026-11-17). */
    onPlus: (com.mori.memorymap.feature.plus.PlusDestination) -> Unit = {},
) {
    val state by viewModel.state.collectAsState()
    // Also when shown again: the Profile tab stays alive behind the other tabs (KeptTabs).
    val shown = com.mori.memorymap.designsystem.tabShown()
    LaunchedEffect(state, shown) { if (shown && state == ProfileState.SignedOut) onSignedOut() }
    val backdrop = rememberCoreBackdrop()
    val density = LocalDensity.current
    val minNav = mainBottomNavHeight()
    var navHeight by remember { mutableStateOf(minNav) }
    var qrOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val profile = (state as? ProfileState.Ready)?.header
    if (shown && qrOpen && qr != null && profile != null) {
        val qrName = profile.name.takeIf { it.isNotBlank() && '@' !in it } ?: "Mori"
        com.mori.memorymap.feature.friends.InviteQrSheet(qr, qrName) { qrOpen = false }
    }
    var askSignOut by remember { mutableStateOf(false) }
    if (askSignOut) SignOutConfirm(onConfirm = { askSignOut = false; viewModel.signOut() }, onDismiss = { askSignOut = false })
    MoriEntranceHost(once = "profile") {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = navHeight + 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            when (val current = state) {
                is ProfileState.Ready -> ProfileContent(current.header, extras, backdrop, onNavigate, { askSignOut = true },
                    viewModel::startDeletion, onPlus, if (qr != null) ({ qrOpen = true }) else null)
                else -> Text(stringResource(R.string.profile_loading), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).onSizeChanged {
            navHeight = maxOf(minNav, with(density) { it.height.toDp() })
        }) {
            MainBottomNav(MainTab.Profile, backdrop, onSelect)
        }
    }
    }
    val deletion by viewModel.deletion.collectAsState()
    if (deletion.step != DeletionStep.Closed && state is ProfileState.Ready) {
        DeleteAccountDialog(deletion, viewModel.deletionPassword, viewModel::continueDeletion,
            { viewModel.confirmDeletion() }, viewModel::dismissDeletion)
    }
}

@Composable
private fun ProfileContent(
    header: ProfileHeader,
    extras: ProfileExtrasStore?,
    backdrop: CoreBackdropHandle,
    onNavigate: (ProfileDestination) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    onPlus: (com.mori.memorymap.feature.plus.PlusDestination) -> Unit,
    onQr: (() -> Unit)?,
) {
    Row(Modifier.fillMaxWidth().moriEntrance(EntranceStyle.Pop), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        if (extras != null) {
            val version by extras.avatarVersion.collectAsState()
            AvatarImage(extras.avatarFile, version, Modifier.size(40.dp)) { Avatar(header.initials, header.name) }
        } else Avatar(header.initials, header.name)
        if (onQr != null) com.mori.memorymap.feature.friends.InviteQrIcon(onQr)
    }
    val plus by com.mori.memorymap.feature.plus.MoriPlusStatus.of(androidx.compose.ui.platform.LocalContext.current).active.collectAsState()
    Row(Modifier.moriEntrance().fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(header.name, Modifier.weight(1f, fill = false).semantics { heading() }, color = MoriColorPrimitives.globalText,
            style = MoriTypography.h1)
        // Mori+ (owner request 2026-11-13): the badge by one's own name.
        if (plus) com.mori.memorymap.designsystem.MoriPlusBadge(celebrate = remember { com.mori.memorymap.designsystem.PlusBadgeMoments.first("profile") })
    }
    val details = listOfNotNull(header.email, header.joinedYear?.let { stringResource(R.string.profile_join_year, it) })
    if (details.isNotEmpty()) {
        Text(details.joinToString("\n"), Modifier.moriEntrance().fillMaxWidth(), color = MoriColorPrimitives.globalSecondaryText,
            style = MoriTypography.secondary)
    }
    val year = Year.now().value
    YearCover(year, stringResource(R.string.profile_year_cta, year), Modifier.moriEntrance()) {
        onNavigate(ProfileDestination.YearStatistics)
    }
    // Owner request 2026-11-11: modern line icons on coloured tiles for every row (Figma's filled glyphs, and its blank
    // lock and settings icons, replaced), the tile first and a chevron last.
    // Mori+ (owner request 2026-11-12): the paid features, first among the rows.
    // Owner 2026-11-18: with Mori+ the row says the plan is active (a green label); plain Mori sees only this row,
    // which introduces Mori+, and no Mori+ feature elsewhere.
    ProfileRow(R.string.plus_title, MoriTileIcon(R.drawable.line_icon_crown, MoriTileHue.Gold), backdrop,
        status = if (plus) stringResource(R.string.plus_subscribed) else null) { onNavigate(ProfileDestination.MoriPlus) }
    if (plus) {
        ProfileRow(R.string.plus_passport, MoriTileIcon(R.drawable.line_icon_stamp, MoriTileHue.Coral), backdrop) {
            onPlus(com.mori.memorymap.feature.plus.PlusDestination.Passport)
        }
        com.mori.memorymap.feature.plus.PlusShelf(R.string.plus_shelf_yours, com.mori.memorymap.feature.plus.ProfileShelf, onPlus)
    }
    ProfileRow(R.string.profile_edit, MoriTileIcon(R.drawable.line_icon_user_round_pen, MoriTileHue.Coral), backdrop) { onNavigate(ProfileDestination.EditProfile) }
    ProfileRow(R.string.profile_saved, MoriTileIcon(R.drawable.line_icon_heart, MoriTileHue.Rose), backdrop) { onNavigate(ProfileDestination.SavedMemories) }
    ProfileRow(R.string.profile_settings, MoriTileIcon(R.drawable.line_icon_settings, MoriTileHue.Azure), backdrop) { onNavigate(ProfileDestination.Settings) }
    ProfileRow(R.string.profile_sign_out, MoriTileIcon(R.drawable.line_icon_log_out, MoriTileHue.Violet), backdrop, onClick = onSignOut)
    ProfileRow(R.string.profile_delete_account, MoriTileIcon(R.drawable.line_icon_trash_2, MoriTileHue.Danger), backdrop, onClick = onDeleteAccount)
}

/** Avatar/Initials 46:2694: 40 dp SoftViolet circle, initials in Title / DeepViolet. */
@Composable
private fun Avatar(initials: String, name: String) {
    val description = stringResource(R.string.profile_avatar, name)
    Box(Modifier.size(40.dp).background(MoriColorPrimitives.softWarm, CircleShape)
        .clearAndSetSemantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        // The avatar is a picture (its description carries the name): its initials keep the Figma size in dp so that two
        // letters still fit the 40 dp circle at large font scales (UI06 E: "WL" was clipped to "W" at 200 %).
        val fixed = with(LocalDensity.current) { MoriTypography.title.copy(fontSize = 18.dp.toSp(), lineHeight = 26.dp.toSp()) }
        Text(initials, color = MoriColorPrimitives.deepWarm, style = fixed, maxLines = 1)
    }
}

/** Row 34:1523…: Mori Glass / Elevated, radius 16; the icon tile, the Body label and a chevron (owner 2026-11-11). */
@Composable
private fun ProfileRow(@StringRes label: Int, tile: MoriTileIcon, backdrop: CoreBackdropHandle, status: String? = null,
    onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val content: @Composable BoxScope.() -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            MoriIconTile(tile, useFeatureColour = true, interaction = interaction)
            Text(stringResource(label), Modifier.weight(1f), color = MoriColorPrimitives.globalText,
                style = MoriTypography.body)
            // A green pill (owner 2026-11-18: "Đã đăng ký gói" on the Mori+ row once upgraded).
            status?.let {
                Text(it, Modifier.background(PlanGreen, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
                    color = Color.White, style = MoriTypography.caption, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    maxLines = 1)
            }
            MoriRowChevron()
        }
    }
    // Painted glass, not the refraction: the rows scroll and enter over the calm background, where resampling the
    // backdrop every frame showed almost nothing and dropped frames on the Samsung (owner 2026-11-13: "chưa mượt").
    MoriStaticGlass(MoriShapes.radius16,
        Modifier.moriEntrance().fillMaxWidth().heightIn(min = 56.dp).guideAnchor(label)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick), content)
}

/** The green of "Đã đăng ký gói" (white text on it stays readable: contrast above 4.5:1). */
private val PlanGreen = Color(0xFF1E8E4E)
