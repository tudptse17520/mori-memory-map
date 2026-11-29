package com.mori.memorymap.feature.detail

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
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
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.settings.SettingsRowView
import com.mori.memorymap.feature.share.shareTextOf

/** Whether [memory] can offer "Kèm tên địa điểm" (UI17 E3): it has a location and a place name. Pure. */
fun canSharePlace(memory: Memory): Boolean = memory.location != null && !memory.placeName.isNullOrBlank()

/**
 * What Share will send, before the system share sheet opens (UI17 E3, owner decision; no Figma frame: the dialog frame
 * of the deletion dialogs, inferred): the photo, and exactly the text that goes with it ([shareTextOf]). The row
 * "Kèm tên địa điểm" is off by default and offered only when the memory has a place name; coordinates are never sent.
 */
@Composable
internal fun SharePreviewDialog(memory: Memory, withPlace: Boolean, onToggle: () -> Unit, onShare: () -> Unit,
    onCancel: () -> Unit) {
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false)) {
        val backdrop = rememberCoreBackdrop()
        val title = stringResource(R.string.share_preview_title)
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp),
            contentAlignment = Alignment.Center) {
            Box(Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(MoriShapes.radius20))
                .semantics { paneTitle = title }) {
                Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(title, Modifier.fillMaxWidth().semantics { heading() }, color = MoriColorPrimitives.globalText,
                        style = MoriTypography.h2)
                    Text(stringResource(R.string.share_preview_photo), color = MoriColorPrimitives.globalSecondaryText,
                        style = MoriTypography.secondary)
                    val text = shareTextOf(memory, withPlace) ?: stringResource(R.string.share_preview_no_text)
                    Text(stringResource(R.string.share_preview_text, text), color = MoriColorPrimitives.globalText,
                        style = MoriTypography.body)
                    if (canSharePlace(memory)) {
                        SettingsRowView(stringResource(R.string.share_with_place),
                            stringResource(if (withPlace) R.string.share_with_place_on else R.string.share_with_place_off),
                            null, backdrop, onClick = onToggle)
                    }
                    val share = stringResource(R.string.share_preview_send)
                    MoriCoreButton(share, onShare, backdrop, unavailable = {
                        CoreUnavailableAction(share, MoriColorPrimitives.warm, onShare)
                    }, Modifier.fillMaxWidth())
                    val cancel = stringResource(R.string.share_preview_cancel)
                    MoriCoreButton(cancel, onCancel, backdrop, unavailable = {
                        CoreUnavailableAction(cancel, MoriColorPrimitives.warm, onCancel)
                    }, Modifier.fillMaxWidth(), variant = MoriCoreButtonVariant.Secondary)
                }
            }
        }
    }
}
