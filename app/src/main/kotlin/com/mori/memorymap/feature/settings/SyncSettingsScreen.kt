package com.mori.memorymap.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriCoreButtonVariant
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.cloud.SyncSettingsViewModel
import com.mori.memorymap.feature.cloud.syncStatusText
import com.mori.memorymap.feature.onboarding.calmBackground

/** What the screen says sync does, each line true of this build (UI16 D1; inferred, owner to approve). */
val SYNC_FACTS: List<Pair<Int, Int>> = listOf(
    R.string.sync_what_title to R.string.sync_what_body,
    R.string.sync_who_title to R.string.sync_who_body,
    R.string.sync_off_title to R.string.sync_off_body,
)

/**
 * "Đồng bộ ký ức" (UI16 D1). Figma has no sync row or screen: built from the Support screens' frames (Top navigation,
 * H2, Mori Glass / Soft cards as Appearance 1076:3828, Button/Primary or /Secondary), inferred, owner to approve. Off by
 * default; "Bật đồng bộ" turns it on for the signed-in account only; the status line is live and honest.
 */
@Composable
internal fun SyncSettingsScreen(viewModel: SyncSettingsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val backdrop = rememberCoreBackdrop()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            SettingsTopNavigation(stringResource(R.string.sync_title), onBack)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)
                .windowInsetsPadding(WindowInsets.navigationBars), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.sync_heading), Modifier.semantics { heading() },
                    color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
                Text(stringResource(syncStatusText(state.status)), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MoriColorPrimitives.warm, style = MoriTypography.body)
                for ((title, body) in SYNC_FACTS) SyncFactCard(stringResource(title), stringResource(body), backdrop)
                if (state.refused) {
                    Text(stringResource(R.string.sync_refused), color = MoriColorPrimitives.warm,
                        style = MoriTypography.secondary)
                }
                val label = stringResource(if (state.enabled) R.string.sync_turn_off else R.string.sync_turn_on)
                val toggle = { viewModel.setEnabled(!state.enabled) }
                MoriCoreButton(label, toggle, backdrop, unavailable = {
                    CoreUnavailableAction(label, MoriColorPrimitives.warm, toggle)
                }, Modifier.fillMaxWidth(),
                    variant = if (state.enabled) MoriCoreButtonVariant.Secondary else MoriCoreButtonVariant.Primary)
            }
        }
    }
}

/** A Title and a Secondary line, read as one stop (the Appearance card frame without its border). */
@Composable
private fun SyncFactCard(title: String, body: String, backdrop: CoreBackdropHandle) {
    val content: @Composable BoxScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            Text(body, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
    }
    val shape = RoundedCornerShape(MoriShapes.radius16)
    MoriCoreGlassPanel(CoreSurface.Soft, backdrop, MoriShapes.radius16, unavailable = {
        Box(Modifier.matchParentSize().background(SettingsRowFallback, shape))
        content()
    }, Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, content = content)
}
