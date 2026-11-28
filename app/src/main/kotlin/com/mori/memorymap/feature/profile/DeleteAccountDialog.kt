package com.mori.memorymap.feature.profile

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
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mori.memorymap.R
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
import com.mori.memorymap.feature.auth.AuthError
import com.mori.memorymap.feature.auth.AuthField
import com.mori.memorymap.feature.auth.AuthFieldLabel
import com.mori.memorymap.feature.auth.AuthStatus
import com.mori.memorymap.feature.auth.authErrorText
import com.mori.memorymap.feature.onboarding.calmBackground

/**
 * Account deletion (UI08 C2). Not in Figma: a technical addition the owner still has to approve (UI08.8), built only
 * from existing parts (Calm background, H2/Secondary text, Core buttons, the Login password field). Two steps:
 * Confirm says plainly what is deleted (the account and its sign-in, permanently) and what is not (memories kept on
 * this device); Verify proves the account again (password, else Google) and deletes. Closing (Huỷ, Back, outside) is
 * refused while the provider is deleting.
 */
@Composable
internal fun DeleteAccountDialog(
    state: DeletionState,
    password: TextFieldState,
    onContinue: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val busy = state.submit.submitting
    // The dialog window spans the screen and keeps its card inside the safe area (status bar, navigation, keyboard):
    // at 360 x 640 dp and font 200 % the platform-sized window let the card run under the status bar when the keyboard
    // opened (UI08 F). The card has the screen's 20 dp side margins and scrolls when taller than the space left.
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(dismissOnBackPress = !busy,
        dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val backdrop = rememberCoreBackdrop()
        val title = stringResource(if (state.step == DeletionStep.Confirm) R.string.delete_title else R.string.delete_verify_title)
        Box(Modifier.fillMaxSize().pointerInput(busy) { detectTapGestures { if (!busy) onDismiss() } }
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(MoriShapes.radius20))
                .pointerInput(Unit) { detectTapGestures {} } // a tap on the card is not a tap outside
                .semantics { paneTitle = title }) {
                Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(title, Modifier.fillMaxWidth().semantics { heading() }, color = MoriColorPrimitives.globalText,
                        style = MoriTypography.h2)
                    when (state.step) {
                        DeletionStep.Verify -> VerifyContent(state, password, backdrop, onConfirm)
                        else -> {
                            Text(stringResource(R.string.delete_body), Modifier.fillMaxWidth(),
                                color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                            DialogButton(stringResource(R.string.delete_continue), backdrop, enabled = true, onContinue)
                        }
                    }
                    DialogButton(stringResource(R.string.delete_cancel), backdrop, enabled = !busy, onDismiss,
                        MoriCoreButtonVariant.Secondary)
                }
            }
        }
    }
}

@Composable
private fun VerifyContent(state: DeletionState, password: TextFieldState, backdrop: CoreBackdropHandle,
    onConfirm: () -> Unit) {
    val busy = state.submit.submitting
    Text(stringResource(when {
        state.phoneOnly -> R.string.phone_delete_help
        state.hasPassword -> R.string.delete_verify_password_body
        else -> R.string.delete_verify_google_body
    }),
        Modifier.fillMaxWidth(), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
    if (state.hasPassword) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AuthFieldLabel(R.string.field_password)
            AuthField(password, R.string.hint_password, R.drawable.auth_icon_lock, backdrop, error = null,
                readOnly = busy, imeAction = ImeAction.Done, onImeAction = onConfirm, label = R.string.field_password,
                secret = true)
        }
    }
    AuthStatus(deletionStatusText(state))
    DialogButton(stringResource(if (state.hasPassword || state.phoneOnly) R.string.delete_confirm else R.string.delete_confirm_google),
        backdrop, enabled = !busy && (!state.hasPassword || password.text.isNotEmpty()), onConfirm)
}

/** Deletion wording: a wrong password / other Google account is named as such (the account is known here). */
@Composable
private fun deletionStatusText(state: DeletionState): String? = when {
    state.submit.submitting -> stringResource(R.string.delete_deleting)
    state.submit.error == AuthError.InvalidCredentials ->
        stringResource(if (state.hasPassword) R.string.delete_wrong_password else R.string.delete_google_mismatch)
    else -> authErrorText(state.submit.error, R.string.status_not_configured_google)
}

@Composable
private fun DialogButton(label: String, backdrop: CoreBackdropHandle, enabled: Boolean, onClick: () -> Unit,
    variant: MoriCoreButtonVariant = MoriCoreButtonVariant.Primary) {
    MoriCoreButton(label, onClick, backdrop, unavailable = {
        CoreUnavailableAction(label, MoriColorPrimitives.warm, onClick, enabled)
    }, modifier = Modifier.fillMaxWidth(), variant = variant, enabled = enabled)
}
