package com.mori.memorymap.feature.detail

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriCoreButtonVariant
import com.mori.memorymap.designsystem.MoriDestructiveButton
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.onboarding.calmBackground

/**
 * "Xoá ký ức này?" (UI17 C, owner decision; no Figma frame: built like the account deletion dialog, inferred). Says
 * what goes: the photos and note on this device, and the cloud copy when sync is on. Button/Destructive "Xoá",
 * Button/Secondary "Giữ lại". Not dismissible while deleting.
 */
@Composable
internal fun DeleteMemoryDialog(step: DeleteStep, onConfirm: () -> Unit, onKeep: () -> Unit) {
    val busy = step == DeleteStep.Deleting
    Dialog(onDismissRequest = onKeep, properties = DialogProperties(dismissOnBackPress = !busy,
        dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val backdrop = rememberCoreBackdrop()
        val title = stringResource(R.string.detail_delete_title)
        Box(Modifier.fillMaxSize().pointerInput(busy) { detectTapGestures { if (!busy) onKeep() } }
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(MoriShapes.radius20))
                .pointerInput(Unit) { detectTapGestures {} }
                .semantics { paneTitle = title }) {
                Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(title, Modifier.fillMaxWidth().semantics { heading() }, color = MoriColorPrimitives.globalText,
                        style = MoriTypography.h2)
                    Text(stringResource(R.string.detail_delete_body), Modifier.fillMaxWidth(),
                        color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                    if (step == DeleteStep.Deleting || step == DeleteStep.Failed) {
                        Text(stringResource(if (busy) R.string.detail_deleting else R.string.detail_delete_failed),
                            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                            color = MoriColorPrimitives.warm, style = MoriTypography.caption)
                    }
                    MoriDestructiveButton(stringResource(R.string.detail_delete_confirm), { if (!busy) onConfirm() },
                        Modifier.fillMaxWidth())
                    val keep = stringResource(R.string.detail_delete_keep)
                    MoriCoreButton(keep, onKeep, backdrop, unavailable = {
                        CoreUnavailableAction(keep, MoriColorPrimitives.warm, onKeep, !busy)
                    }, Modifier.fillMaxWidth(), variant = MoriCoreButtonVariant.Secondary, enabled = !busy)
                }
            }
        }
    }
}
