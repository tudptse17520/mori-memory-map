package com.mori.memorymap.feature.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriStaticGlass
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriCoreButtonVariant
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.onboarding.calmBackground

/**
 * Support 47 Permission Settings 42:1912 (UI15 C2), from Settings Row/Thông báo and Row/Vị trí: Top navigation
 * ("Quyền truy cập", Action/back → Settings), H2 "Bạn luôn có quyền lựa chọn.", four Permission cards (Mori Glass /
 * Elevated, radius 20, padding 16, gap 8: Icon 24 + Title, the status, the purpose) and Button/Secondary "Mở cài đặt
 * thiết bị", which opens the system screen of Mori's own permissions (no Figma reaction; the label says so). The
 * statuses are read from the OS on every resume, so a change made there shows on return. Nothing is granted here.
 */
@Composable
internal fun PermissionSettingsScreen(viewModel: PermissionSettingsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    val backdrop = rememberCoreBackdrop()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            SettingsTopNavigation(stringResource(R.string.permissions_title), onBack)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)
                .windowInsetsPadding(WindowInsets.navigationBars), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.permissions_heading), Modifier.semantics { heading() },
                    color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
                for (permission in AppPermission.entries) {
                    val status = state.statuses[permission] ?: continue
                    val look = permissionLook(permission)
                    PermissionCard(stringResource(look.title), stringResource(status.text),
                        stringResource(purposeOf(permission, status)), look, backdrop)
                }
                val open = stringResource(R.string.permissions_open_settings)
                val openSettings = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                MoriCoreButton(open, openSettings, backdrop, unavailable = {
                    CoreUnavailableAction(open, MoriColorPrimitives.warm, openSettings)
                }, Modifier.fillMaxWidth(), variant = MoriCoreButtonVariant.Secondary)
            }
        }
    }
}

/** A permission's title, its line glyph and the two colours of its tile. */
private data class PermissionLook(val title: Int, @DrawableRes val glyph: Int, val from: Color, val to: Color)

/**
 * Owner 2026-11-18 ("đẹp, hiện đại và đẳng cấp"): each permission wears a white line glyph on its own soft gradient
 * tile instead of the flat 24 dp icons of 42:1925 / A.6–A.8 (those stay on the permission education screens).
 */
private fun permissionLook(permission: AppPermission): PermissionLook = when (permission) {
    AppPermission.Camera -> PermissionLook(R.string.permissions_camera, R.drawable.permission_glyph_camera,
        Color(0xFFFF8F66), Color(0xFFEE4F5C))
    AppPermission.Photos -> PermissionLook(R.string.permissions_photos, R.drawable.permission_glyph_photos,
        Color(0xFFD07BE8), Color(0xFF7259E6))
    AppPermission.Location -> PermissionLook(R.string.permissions_location, R.drawable.permission_glyph_location,
        Color(0xFF3ED2B0), Color(0xFF1C8FA8))
    AppPermission.Notifications -> PermissionLook(R.string.permissions_notifications,
        R.drawable.permission_glyph_notifications, Color(0xFFFFC555), Color(0xFFFF7F3F))
}

/** The rounded gradient tile with a soft top light and a shadow in its own colour. Static: drawn once. */
@Composable
private fun PermissionIconTile(look: PermissionLook) {
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.size(40.dp).shadow(6.dp, shape, ambientColor = look.to, spotColor = look.to)
        .clip(shape).background(Brush.linearGradient(listOf(look.from, look.to)))
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.Transparent), endY = 60f))
        .border(1.dp, Color.White.copy(alpha = 0.28f), shape),
        contentAlignment = Alignment.Center) {
        Image(painterResource(look.glyph), null, Modifier.size(22.dp))
    }
}

/** Permission/Camera 42:1923…: one accessible stop reading the title, the status and the purpose. */
@Composable
private fun PermissionCard(title: String, status: String, purpose: String, look: PermissionLook,
    backdrop: CoreBackdropHandle) {
    val content: @Composable BoxScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                PermissionIconTile(look)
                Text(title, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            }
            Text(status, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            Text(purpose, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
    }
    val shape = RoundedCornerShape(MoriShapes.radius20)
    MoriStaticGlass(MoriShapes.radius20, Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, content)
}
