package com.mori.memorymap.feature.auth

import com.mori.memorymap.designsystem.moriGlint
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.moriEntrance
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriCoreButtonVariant
import com.mori.memorymap.designsystem.MoriCoreInteractiveBadge
import com.mori.memorymap.designsystem.MoriGhostButton
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreFocusRing
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.designsystem.glyphTint

/** Required-field messages per field (the generic rules live in [AuthValidation]). */
@Composable
private fun errorText(error: FieldError?, required: Int): String? = when (error) {
    null -> null
    FieldError.Required -> stringResource(required)
    FieldError.InvalidEmail -> stringResource(R.string.error_email_invalid)
    FieldError.PasswordTooShort -> stringResource(R.string.error_password_short)
    FieldError.PasswordTooLong -> stringResource(R.string.error_password_long)
    FieldError.PasswordMismatch -> stringResource(R.string.error_confirmation_mismatch)
}

/** Acts on a confirmed success exactly once (state-based: a recreation does not replay it; see AppNavigator). */
@Composable
private fun OnSuccess(viewModel: AuthFormViewModel, succeeded: Boolean, onSuccess: () -> Unit) {
    LaunchedEffect(succeeded) {
        if (succeeded) {
            onSuccess()
            viewModel.successHandled()
        }
    }
}

/** Primary CTA (10:3) on the screen backdrop; disabled (flat 10:7) while a request runs. */
@Composable
private fun AuthPrimaryButton(label: String, enabled: Boolean, backdrop: CoreBackdropHandle, onClick: () -> Unit) {
    MoriCoreButton(label, onClick, backdrop, unavailable = {
        CoreUnavailableAction(label, MoriColorPrimitives.warm, onClick, enabled)
    }, modifier = Modifier.moriEntrance().fillMaxWidth().moriGlint(MoriShapes.radius16), enabled = enabled)
}

/**
 * Support 5 / 05 Login 42:1241. Prototype: "Quên mật khẩu?" → 42:1274, "Đăng nhập" / Google → Memory Map 32:354
 * (only after a confirmed success), "Chưa có tài khoản? Đăng ký" → Register 32:159.
 */
@Composable
internal fun LoginScreen(
    viewModel: LoginViewModel,
    onForgotPassword: () -> Unit,
    onRegister: () -> Unit,
    onSignedIn: (newAccount: Boolean) -> Unit,
    onPhone: () -> Unit = {},
) {
    val backdrop = rememberCoreBackdrop()
    val state by viewModel.uiState.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    val busy = state.submit.submitting
    BackHandler(enabled = busy || state.submit.succeeded) { }
    OnSuccess(viewModel, state.submit.succeeded) { onSignedIn(state.submit.newAccount) }
    val submit = { if (viewModel.submit()) keyboard?.hide() }
    val passwordFocus = remember { FocusRequester() }
    AuthScaffold(backdrop, contentSpacing = 16.dp) {
        com.mori.memorymap.designsystem.MoriBrandLogo(Modifier.moriEntrance(EntranceStyle.Pop).size(80.dp))
        AuthHeading(R.string.login_title, R.string.login_subtitle)
        AuthFieldLabel(R.string.field_email)
        AuthField(viewModel.email, R.string.hint_email, R.drawable.auth_icon_user, backdrop,
            errorText(state.errors[LoginViewModel.EMAIL], R.string.error_email_required), busy, ImeAction.Next, {},
            label = R.string.field_email, keyboardType = KeyboardType.Email, next = passwordFocus)
        AuthFieldLabel(R.string.field_password)
        AuthField(viewModel.password, R.string.hint_password, R.drawable.auth_icon_lock,
            backdrop, errorText(state.errors[LoginViewModel.PASSWORD], R.string.error_password_required), busy,
            ImeAction.Done, submit, label = R.string.field_password, secret = true, focusRequester = passwordFocus)
        MoriGhostButton(stringResource(R.string.login_forgot), onForgotPassword, Modifier.moriEntrance().fillMaxWidth(), enabled = !busy)
        AuthStatus(submitStatusText(state.submit,
            if (viewModel.lastWasGoogle) R.string.status_not_configured_google else R.string.status_not_configured_login))
        AuthPrimaryButton(stringResource(R.string.login_cta), !busy, backdrop) { submit() }
        Text(stringResource(R.string.login_or), Modifier.moriEntrance().fillMaxWidth(), color = MoriColorPrimitives.globalSecondaryText,
            style = MoriTypography.caption, textAlign = TextAlign.Center)
        val google = stringResource(R.string.login_google)
        MoriCoreButton(google, { viewModel.submitGoogle() }, backdrop, unavailable = {
            CoreUnavailableAction(google, MoriColorPrimitives.warm, { viewModel.submitGoogle() }, !busy)
        }, modifier = Modifier.moriEntrance().fillMaxWidth(), variant = MoriCoreButtonVariant.Secondary, enabled = !busy)
        MoriGhostButton(stringResource(R.string.phone_login), onPhone, Modifier.moriEntrance().fillMaxWidth(), enabled = !busy)
        MoriGhostButton(stringResource(R.string.login_to_register), onRegister, Modifier.moriEntrance().fillMaxWidth(), enabled = !busy)
    }
}

/** A.5 Register 32:159. Prototype: "Tạo tài khoản" → Permission / image 32:194, only after a confirmed success. */
@Composable
internal fun RegisterScreen(viewModel: RegisterViewModel, onRegistered: () -> Unit) {
    val backdrop = rememberCoreBackdrop()
    val state by viewModel.uiState.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    val busy = state.submit.submitting
    BackHandler(enabled = busy || state.submit.succeeded) { }
    OnSuccess(viewModel, state.submit.succeeded, onRegistered)
    val submit = { if (viewModel.submit()) keyboard?.hide() }
    val emailFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val confirmationFocus = remember { FocusRequester() }
    AuthScaffold(backdrop, contentSpacing = 12.dp) {
        AuthHeading(R.string.register_title, R.string.register_subtitle)
        AuthFieldLabel(R.string.field_name)
        AuthField(viewModel.name, R.string.hint_name, R.drawable.auth_icon_user, backdrop,
            errorText(state.errors[RegisterViewModel.NAME], R.string.error_name_required), busy, ImeAction.Next, {},
            label = R.string.field_name, capitalization = KeyboardCapitalization.Words, next = emailFocus)
        AuthFieldLabel(R.string.field_email)
        AuthField(viewModel.email, R.string.hint_email, R.drawable.auth_icon_user, backdrop,
            errorText(state.errors[RegisterViewModel.EMAIL], R.string.error_email_required), busy, ImeAction.Next, {},
            label = R.string.field_email, keyboardType = KeyboardType.Email, focusRequester = emailFocus, next = passwordFocus)
        AuthFieldLabel(R.string.field_password)
        AuthField(viewModel.password, R.string.hint_new_password, R.drawable.auth_icon_lock,
            backdrop, errorText(state.errors[RegisterViewModel.PASSWORD], R.string.error_password_required), busy,
            ImeAction.Next, {}, label = R.string.field_password, secret = true, focusRequester = passwordFocus, next = confirmationFocus)
        Text(stringResource(R.string.new_password_help), color = MoriColorPrimitives.globalSecondaryText,
            style = MoriTypography.secondary)
        AuthFieldLabel(R.string.field_confirm_password)
        AuthField(viewModel.confirmation, R.string.hint_confirm_password,
            R.drawable.auth_icon_lock, backdrop,
            errorText(state.errors[RegisterViewModel.CONFIRMATION], R.string.error_confirmation_required), busy,
            ImeAction.Done, submit, label = R.string.field_confirm_password, secret = true, focusRequester = confirmationFocus)
        AuthStatus(submitStatusText(state.submit, R.string.status_not_configured_register))
        AuthPrimaryButton(stringResource(R.string.register_cta), !busy, backdrop) { submit() }
    }
}

/**
 * Support 7 / 07 Forgot Password 42:1274. Prototype: Action/back → Login 42:1241; "Gửi liên kết" → 42:1295 with the
 * confirmed address, only after a confirmed request.
 */
@Composable
internal fun ForgotPasswordScreen(
    viewModel: ForgotPasswordViewModel,
    onBack: () -> Unit,
    onRequested: (email: String) -> Unit,
) {
    val backdrop = rememberCoreBackdrop()
    val state by viewModel.uiState.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    val busy = state.submit.submitting
    OnSuccess(viewModel, state.submit.succeeded) { viewModel.requestedEmail?.let(onRequested) }
    val submit = { if (viewModel.submit()) keyboard?.hide() }
    AuthScaffold(backdrop, contentSpacing = 24.dp, topBar = { AuthTopBar(R.string.forgot_top_title, onBack) }) {
        Image(painterResource(R.drawable.auth_icon_lock_large), contentDescription = null, Modifier.moriEntrance(EntranceStyle.Pop).size(48.dp),
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MoriColorPrimitives.warm))
        AuthHeading(R.string.forgot_title, R.string.forgot_body)
        AuthField(viewModel.email, R.string.hint_email, R.drawable.auth_icon_user, backdrop,
            errorText(state.errors[ForgotPasswordViewModel.EMAIL], R.string.error_email_required), busy,
            ImeAction.Done, submit, label = R.string.field_email, keyboardType = KeyboardType.Email)
        AuthStatus(submitStatusText(state.submit, R.string.status_not_configured_reset))
        AuthPrimaryButton(stringResource(R.string.forgot_cta), !busy, backdrop) { submit() }
    }
}

/**
 * Support 7b Reset link sent 42:1295. Prototype: Action/back and "Trở về đăng nhập" → Login 42:1241. "Gửi lại liên
 * kết" (no prototype reaction) repeats the real reset request for the same address and reports its actual outcome.
 */
@Composable
internal fun ResetLinkSentScreen(viewModel: ResetLinkSentViewModel, onBackToLogin: () -> Unit) {
    val backdrop = rememberCoreBackdrop()
    val state by viewModel.state.collectAsState()
    AuthScaffold(backdrop, contentSpacing = 24.dp, topBar = { AuthTopBar(R.string.reset_sent_top_title, onBackToLogin) }) {
        SuccessBadge(backdrop)
        Text(stringResource(R.string.reset_sent_title), Modifier.moriEntrance().fillMaxWidth().semantics { heading() },
            color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
        Text(stringResource(R.string.reset_sent_body, viewModel.email), Modifier.moriEntrance().fillMaxWidth(),
            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        AuthPrimaryButton(stringResource(R.string.reset_sent_cta), true, backdrop, onBackToLogin)
        MoriGhostButton(stringResource(R.string.reset_sent_resend), { viewModel.resend() }, Modifier.moriEntrance().fillMaxWidth(),
            enabled = !state.submitting)
        AuthStatus(if (state.succeeded) stringResource(R.string.status_reset_resent)
            else submitStatusText(state, R.string.status_not_configured_reset))
    }
}

/** Success 42:1306: 72 dp Interactive glass circle, padding 16, Icon/check 40 (decorative). */
@Composable
private fun SuccessBadge(backdrop: CoreBackdropHandle) {
    val content: @Composable BoxScope.() -> Unit = {
        Image(painterResource(R.drawable.reset_check_icon), contentDescription = null, Modifier.padding(16.dp).size(40.dp),
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MoriColorPrimitives.deepWarm))
    }
    Box(Modifier.moriEntrance(EntranceStyle.Pop)) { MoriCoreInteractiveBadge(backdrop, unavailable = { content() }, Modifier.clearAndSetSemantics {}, content = content) }
}

/** Top navigation 42:1279 / 42:1300: Action/back 44 dp (48 dp target) with Icon/back 24, gap 12, Title 18/26. */
@Composable
private fun AuthTopBar(@StringRes title: Int, onBack: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val description = stringResource(R.string.action_back)
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).coreFocusRing(interactionSource, MoriShapes.radius16)
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onBack)
            .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.auth_icon_back), contentDescription = null, Modifier.size(24.dp),
                colorFilter = glyphTint(R.drawable.auth_icon_back))
        }
        Text(stringResource(title), Modifier.padding(start = 10.dp).semantics { heading() },
            color = MoriColorPrimitives.globalText, style = MoriTypography.title)
    }
}
