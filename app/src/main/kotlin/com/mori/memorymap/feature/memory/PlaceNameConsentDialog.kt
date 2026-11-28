package com.mori.memorymap.feature.memory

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.mori.memorymap.feature.onboarding.calmBackground

/**
 * The one-time question before any place-name lookup (UI17 D, owner decision; no Figma frame: the account-deletion
 * dialog's frame, inferred). Says plainly that the system Geocoder may send the coordinates to its provider. Only a
 * button answers it (a tap outside or Back keeps the question for later: nothing is looked up meanwhile).
 */
@Composable
fun PlaceNameConsentHost(control: PlaceNameControl) {
    val asking by control.asking.collectAsState()
    if (!asking) return
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false,
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val backdrop = rememberCoreBackdrop()
        val title = stringResource(R.string.place_consent_title)
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp),
            contentAlignment = Alignment.Center) {
            Box(Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(MoriShapes.radius20))
                .semantics { paneTitle = title }) {
                Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(title, Modifier.fillMaxWidth().semantics { heading() }, color = MoriColorPrimitives.globalText,
                        style = MoriTypography.h2)
                    Text(stringResource(R.string.place_consent_body), Modifier.fillMaxWidth(),
                        color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                    val allow = stringResource(R.string.place_consent_allow)
                    val deny = stringResource(R.string.place_consent_deny)
                    MoriCoreButton(allow, { control.decide(true) }, backdrop, unavailable = {
                        CoreUnavailableAction(allow, MoriColorPrimitives.warm, { control.decide(true) })
                    }, Modifier.fillMaxWidth())
                    MoriCoreButton(deny, { control.decide(false) }, backdrop, unavailable = {
                        CoreUnavailableAction(deny, MoriColorPrimitives.warm, { control.decide(false) })
                    }, Modifier.fillMaxWidth(), variant = MoriCoreButtonVariant.Secondary)
                }
            }
        }
    }
}
