package com.mori.memorymap.feature.settings

import com.mori.memorymap.designsystem.MoriBottomSheet
import com.mori.memorymap.designsystem.MoriSheetGlyph
import com.mori.memorymap.designsystem.SheetGlyph
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.offset
import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.feature.onboarding.GuideKind
import androidx.compose.foundation.layout.navigationBarsPadding
import com.mori.memorymap.designsystem.MoriStaticGlass
import com.mori.memorymap.designsystem.MoriTileIcon
import com.mori.memorymap.designsystem.MoriTileHue
import com.mori.memorymap.designsystem.MoriRowChevron
import com.mori.memorymap.designsystem.MoriIconTile
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.moriEntrance
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriGhostButton
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.cloud.syncStatusText
import com.mori.memorymap.feature.memory.PlaceNameConsent
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.designsystem.themed
import com.mori.memorymap.designsystem.glyphTint
import com.mori.memorymap.designsystem.moriIconPress

/** Row fill when the glass is unavailable (Mori Glass / Elevated paint, as Timeline cards). */
internal val SettingsRowFallback get() = themed(Color(0xD6F9FAFF), Color(0xD61A2030), Color(0xD6FFFCF5), Color(0xD6221B10))

/**
 * Support 45 Settings 42:1781 (UI14 C): Top navigation (Action/back → B.1 Memory Map, "Cài đặt"), ten Rows (Mori Glass
 * / Elevated, radius 16, padding 16, gap 12; Body title, Secondary line, Icon 24), Button/Ghost "Đăng xuất".
 * Lines are true for this build (inferred, owner to approve): the account's email, the saved appearance, the real
 * storage and version, "Chưa có trong bản này" for Thông báo and Tự động tìm ký ức. Rows with a Figma reaction are
 * buttons that [onOpen] their target (UI15 C: Giao diện, Thông báo/Vị trí, Nhập ảnh, Quyền riêng tư). Row/Giới thiệu
 * shows no icon: Icon/map of this frame exports empty (UI13/UI14 C5) and no 24 dp master exists; no substitute is drawn.
 */
@Composable
internal fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpen: (SettingsTarget) -> Unit,
    onSignedOut: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val consent by viewModel.placeNameConsent.collectAsState()
    val appearance by viewModel.appearance.collectAsState()
        val backdrop = rememberCoreBackdrop()
    LaunchedEffect(state.signedOut) { if (state.signedOut) onSignedOut() }
    MoriEntranceHost {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            SettingsTopNavigation(stringResource(R.string.settings_title), onBack)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, top = 20.dp, end = 20.dp)
                .windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Tự động tìm ký ức (owner 2026-11-16): suggests days of new photos; the person creates the memories.
                val autoFindPrefs = com.mori.memorymap.feature.gallery.AutoFindPrefs.of(androidx.compose.ui.platform.LocalContext.current)
                val autoFind by autoFindPrefs.on.collectAsState()
                var autoFindSheet by remember { mutableStateOf(false) }
                if (autoFindSheet) AutoFindSheet(autoFind, onDismiss = { autoFindSheet = false })
                // Tài khoản and Dung lượng (owner 2026-11-16: no row that looks tappable and does nothing).
                var accountSheet by remember { mutableStateOf(false) }
                var storageSheet by remember { mutableStateOf(false) }
                var askSignOutSheet by remember { mutableStateOf(false) }
                if (accountSheet) InfoSheet(stringResource(R.string.settings_account), onDismiss = { accountSheet = false }) {
                    Text(state.email ?: stringResource(R.string.settings_account_sub), color = MoriColorPrimitives.globalText,
                        style = MoriTypography.body)
                    Text(stringResource(R.string.settings_account_explain), color = MoriColorPrimitives.globalSecondaryText,
                        style = MoriTypography.secondary)
                    MoriGhostButton(stringResource(R.string.settings_account_manage), {
                        accountSheet = false; onOpen(SettingsTarget.Privacy) }, Modifier.fillMaxWidth())
                    MoriGhostButton(stringResource(R.string.profile_sign_out), { askSignOutSheet = true }, Modifier.fillMaxWidth())
                }
                if (askSignOutSheet) com.mori.memorymap.feature.profile.SignOutConfirm(
                    onConfirm = { askSignOutSheet = false; accountSheet = false; viewModel.signOut() },
                    onDismiss = { askSignOutSheet = false })
                // Owner 2026-12-03: the redesigned storage page (StorageLook.kt).
                if (storageSheet) StoragePage(state, viewModel::clearCache) { storageSheet = false }
                for (row in SettingsRow.entries) {
                    val (title, icon) = rowLook(row)
                    val line = when (row) {
                        SettingsRow.Account -> state.email ?: stringResource(R.string.settings_account_sub)
                        SettingsRow.Sync -> stringResource(syncStatusText(state.sync))
                        SettingsRow.Appearance -> stringResource(appearanceName(appearance))
                        SettingsRow.Notifications -> stringResource(R.string.settings_notifications_sub)
                        SettingsRow.AutoFind -> stringResource(if (autoFind) R.string.autofind_on else R.string.autofind_off)
                        SettingsRow.Location -> stringResource(R.string.settings_location_sub)
                        SettingsRow.PlaceNames -> stringResource(when (consent) {
                            PlaceNameConsent.Allowed -> R.string.settings_place_names_on
                            PlaceNameConsent.Denied -> R.string.settings_place_names_off
                            PlaceNameConsent.Unknown -> R.string.settings_place_names_unknown
                        })
                        SettingsRow.Import -> stringResource(R.string.settings_import_sub)
                        SettingsRow.Privacy -> stringResource(R.string.settings_privacy_sub)
                        SettingsRow.Storage -> state.storageBytes?.let { stringResource(R.string.settings_storage_sub,
                            formatStorage(it)) } ?: stringResource(R.string.settings_storage_reading)
                        SettingsRow.Help -> stringResource(R.string.settings_help_sub)
                        SettingsRow.About -> stringResource(R.string.settings_about_sub, state.version)
                    }
                    val onClick = if (row == SettingsRow.PlaceNames) viewModel::togglePlaceNames
                        else if (row == SettingsRow.AutoFind) ({ autoFindSheet = true })
                        else if (row == SettingsRow.Account) ({ accountSheet = true })
                        else if (row == SettingsRow.Storage) ({ storageSheet = true })
                        else row.target.takeIf { it != SettingsTarget.None }?.let { target -> { onOpen(target) } }
                    // Owner 2026-12-03: "Tên địa điểm" is a playful switch (MoriFunSwitch); the row still toggles it.
                    SettingsRowView(stringResource(title), line, null, backdrop, tile = icon,
                        trailing = if (row == SettingsRow.PlaceNames) ({
                            com.mori.memorymap.designsystem.MoriFunSwitch(consent == PlaceNameConsent.Allowed)
                        }) else null, onClick = onClick)
                }
                // Mori+ (owner request 2026-11-13): whether friends see the Mori+ badge; shown once Mori+ is on.
                com.mori.memorymap.feature.plus.PlusBadgeSettingsRow()
                var askSignOut by remember { mutableStateOf(false) }
                MoriGhostButton(stringResource(R.string.profile_sign_out), { askSignOut = true }, Modifier.fillMaxWidth())
                if (askSignOut) {
                    com.mori.memorymap.feature.profile.SignOutConfirm(onConfirm = { askSignOut = false; viewModel.signOut() },
                        onDismiss = { askSignOut = false })
                }
            }
        }
    }
    }
}

/** Top navigation of the Support screens (42:1784, 42:1916, 42:1858, 1076:3833): Action/back 44 + Title, height 64. */
@Composable
internal fun SettingsTopNavigation(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val back = stringResource(R.string.detail_back)
    val interaction = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).guideAnchor(back, GuideKind.Back)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onBack).semantics { contentDescription = back },
            contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.detail_icon_back), null, Modifier.size(24.dp).moriIconPress(interaction),
                colorFilter = glyphTint(R.drawable.detail_icon_back))
        }
        Text(title, Modifier.weight(1f).guideAnchor(title, GuideKind.Screen).semantics { heading() }, color = MoriColorPrimitives.globalText,
            style = MoriTypography.title)
        trailing?.invoke()
    }
}

/** Owner request 2026-11-11: each row its own line icon on a coloured tile (Figma's filled glyphs replaced). */
private fun rowLook(row: SettingsRow): Pair<Int, MoriTileIcon> = when (row) {
    SettingsRow.Account -> R.string.settings_account to MoriTileIcon(R.drawable.line_icon_user_round, MoriTileHue.Coral)
    SettingsRow.Sync -> R.string.sync_title to MoriTileIcon(R.drawable.line_icon_cloud, MoriTileHue.Azure)
    SettingsRow.Appearance -> R.string.settings_appearance to MoriTileIcon(R.drawable.line_icon_palette, MoriTileHue.Violet)
    SettingsRow.Notifications -> R.string.settings_notifications to MoriTileIcon(R.drawable.line_icon_bell, MoriTileHue.Gold)
    SettingsRow.AutoFind -> R.string.settings_autofind to MoriTileIcon(R.drawable.line_icon_scan_search, MoriTileHue.Mint)
    SettingsRow.Location -> R.string.settings_location to MoriTileIcon(R.drawable.line_icon_map_pin, MoriTileHue.Rose)
    SettingsRow.PlaceNames -> R.string.settings_place_names to MoriTileIcon(R.drawable.line_icon_map_pinned, MoriTileHue.Coral)
    SettingsRow.Import -> R.string.settings_import to MoriTileIcon(R.drawable.line_icon_image_down, MoriTileHue.Azure)
    SettingsRow.Privacy -> R.string.settings_privacy to MoriTileIcon(R.drawable.line_icon_shield_check, MoriTileHue.Mint)
    SettingsRow.Storage -> R.string.settings_storage to MoriTileIcon(R.drawable.line_icon_hard_drive, MoriTileHue.Slate)
    SettingsRow.Help -> R.string.settings_help to MoriTileIcon(R.drawable.line_icon_life_buoy, MoriTileHue.Gold)
    SettingsRow.About -> R.string.settings_about to MoriTileIcon(R.drawable.line_icon_info, MoriTileHue.Violet)
}

/**
 * Row 42:1791… (also the rows of 46 Privacy): one accessible stop (title and line); a button only when the row has a
 * Figma reaction. [line] null: a title-only row (Privacy Row/Bạn thân…).
 */
@Composable
internal fun SettingsRowView(title: String, line: String?, @DrawableRes icon: Int?, backdrop: CoreBackdropHandle,
    tile: MoriTileIcon? = null, chevron: Boolean? = null, trailing: (@Composable () -> Unit)? = null, onClick: (() -> Unit)?) {
    val withChevron = chevron ?: (tile != null && onClick != null)
    val interaction = remember { MutableInteractionSource() }
    val content: @Composable BoxScope.() -> Unit = {
        // With a [tile] (Profile, Settings, Privacy; owner 2026-11-11): the tile first, the words, a chevron when it opens.
        Row(Modifier.fillMaxWidth().padding(horizontal = if (tile != null) 14.dp else 16.dp, vertical = if (tile != null) 12.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(if (tile != null) 14.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (tile != null) MoriIconTile(tile, useFeatureColour = true, interaction = interaction)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = MoriColorPrimitives.globalText, style = MoriTypography.body)
                if (line != null) {
                    Text(line, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                }
            }
            when {
                trailing != null -> trailing()
                icon != null -> Image(painterResource(icon), null, Modifier.size(24.dp), colorFilter = glyphTint(icon))
                withChevron -> MoriRowChevron()
                tile == null -> Spacer(Modifier.size(24.dp))
            }
        }
    }
    val base = Modifier.moriEntrance().fillMaxWidth()
    val modifier = if (onClick != null) base.guideAnchor(title, body = line)
        .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
        else base.semantics(mergeDescendants = true) {}
    // Painted glass for long scrolling lists (Settings, Privacy, Friends): see ProfileRow (owner 2026-11-13).
    MoriStaticGlass(MoriShapes.radius16, modifier, content)
}

/** "Tự động tìm ký ức": what it does, and the switch; turning it on asks for the photos and notifications it needs. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun AutoFindSheet(on: Boolean, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = com.mori.memorymap.feature.gallery.AutoFindPrefs.of(context)
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) {
        com.mori.memorymap.feature.gallery.AutoFind.schedule(context)
    }
    MoriBottomSheet(onDismissRequest = onDismiss,
        containerColor = MoriColorPrimitives.cream) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.settings_autofind), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText,
                style = MoriTypography.h2)
            Text(stringResource(R.string.autofind_explain), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = { next ->
                    prefs.set(next)
                    com.mori.memorymap.feature.gallery.AutoFind.schedule(context)
                    if (next) ask.launch(buildList {
                        add(if (android.os.Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_IMAGES
                            else android.Manifest.permission.READ_EXTERNAL_STORAGE)
                        if (android.os.Build.VERSION.SDK_INT >= 33) add(android.Manifest.permission.POST_NOTIFICATIONS)
                    }.toTypedArray())
                }).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.autofind_switch), Modifier.weight(1f), color = MoriColorPrimitives.globalText, style = MoriTypography.body)
                val shift by animateDpAsState(if (on) 21.dp else 3.dp, label = "autoFindSwitch")
                Box(Modifier.size(49.dp, 29.dp).background(if (on) MoriColorPrimitives.softWarm else MoriColorPrimitives.surface, CircleShape),
                    contentAlignment = Alignment.CenterStart) {
                    val ink = MoriColorPrimitives.deepWarm
                    Box(Modifier.offset(x = shift).size(24.dp).background(if (on) ink else MoriColorPrimitives.globalSecondaryText, CircleShape),
                        contentAlignment = Alignment.Center) {
                        if (on) MoriSheetGlyph(SheetGlyph.Check, MoriColorPrimitives.cream, Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

/** A small sheet of facts and actions for a Settings row (Tài khoản, Dung lượng). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun InfoSheet(title: String, onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    MoriBottomSheet(onDismissRequest = onDismiss,
        containerColor = MoriColorPrimitives.cream) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
            content()
        }
    }
}

@Composable
private fun StorageLine(label: String, bytes: Long?) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = MoriColorPrimitives.globalText, style = MoriTypography.body)
        Text(bytes?.let { formatStorage(it) } ?: stringResource(R.string.settings_storage_reading_short),
            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.body)
    }
}
