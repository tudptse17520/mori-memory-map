package com.mori.memorymap.feature.control

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.common.MoriInfoPage

/**
 * Features outside Mori+ the owner can pause from Mori Admin (owner 2026-12-03: "trang admin và app đều phải đồng bộ"):
 * the same config/app `flags` map, the same keys as admin/src/pages/live/LiveControl.tsx. Absent means on.
 */
object CoreFeatureFlags {
    const val GROUP_CHATS = "groupChats"
    const val MORI_TAP = "moriTap"
}

/** [content] while Mori Admin leaves [flag] on; otherwise a plain page saying the feature is paused, with back. */
@Composable
internal fun PausableFeature(flag: String, title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    val control by AppControlStore.state.collectAsState()
    if (control.enabled(flag)) content() else MoriInfoPage(title, onBack) {
        Text(stringResource(R.string.feature_paused_title), color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
        Text(stringResource(R.string.feature_paused_body), color = MoriColorPrimitives.globalSecondaryText,
            style = MoriTypography.secondary)
    }
}
