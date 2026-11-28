package com.mori.memorymap.designsystem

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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mori.memorymap.feature.onboarding.calmBackground

/**
 * A two-button question in Mori's dialog style (the one of "Xoá ký ức này?"): title, body, the main action (warm, or
 * Button/Destructive when [destructive]) and a Secondary "stay" action. Back and a tap outside choose [onDismiss].
 * Used for "Đăng xuất?" and "Thoát Mori?" (owner requests 2026-11-04; no Figma frame: inferred).
 */
@Composable
internal fun MoriConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    dismiss: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false)) {
        val backdrop = rememberCoreBackdrop()
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.widthIn(max = 500.dp).fillMaxWidth().moriEntrance(EntranceStyle.Pop, order = 0)
                .clip(RoundedCornerShape(28.dp))
                .pointerInput(Unit) { detectTapGestures {} }
                .semantics { paneTitle = title }) {
                Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(title, Modifier.fillMaxWidth().semantics { heading() }, color = MoriColorPrimitives.globalText,
                        style = MoriTypography.h2)
                    Text(body, Modifier.fillMaxWidth(), color = MoriColorPrimitives.globalSecondaryText,
                        style = MoriTypography.secondary)
                    if (destructive) {
                        MoriDestructiveButton(confirm, onConfirm, Modifier.fillMaxWidth())
                    } else {
                        MoriCoreButton(confirm, onConfirm, backdrop, unavailable = {
                            CoreUnavailableAction(confirm, MoriColorPrimitives.warm, onConfirm)
                        }, Modifier.fillMaxWidth())
                    }
                    MoriCoreButton(dismiss, onDismiss, backdrop, unavailable = {
                        CoreUnavailableAction(dismiss, MoriColorPrimitives.warm, onDismiss)
                    }, Modifier.fillMaxWidth(), variant = MoriCoreButtonVariant.Secondary)
                }
            }
        }
    }
}
