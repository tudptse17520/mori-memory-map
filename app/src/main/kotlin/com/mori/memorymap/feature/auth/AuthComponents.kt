package com.mori.memorymap.feature.auth

import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.feature.onboarding.GuideKind
import com.mori.memorymap.feature.common.PrivacyExplainSheet
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.designsystem.moriGlint
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.moriEntrance
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.isSensitiveData
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreSoftCapsule
import com.mori.memorymap.designsystem.MoriCoreSoftField
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.coreFocusRing
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.glyphTint
import com.mori.memorymap.feature.onboarding.windowAnchoredOnboardingBackground

/**
 * Shared frame of the auth screens (32:159 / 42:1241 / 42:1274: same fills as onboarding; the host draws them full
 * screen). The status bar and [topBar] (Forgot Password's top navigation) stay fixed; the page below them scrolls, so
 * content never runs under the system status icons. The scrolled page is the explicit backdrop source behind every
 * glass input and button: it spans the scrolled content (glass never samples outside its source) and draws the frame
 * fills anchored to the window, identical to the host background (no seam). The bottom keeps clear of the navigation
 * bar or the IME, whichever is taller, so the focused field and the CTA stay reachable with the keyboard open.
 */
@Composable
internal fun AuthScaffold(
    backdrop: CoreBackdropHandle,
    contentSpacing: Dp,
    topBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()
        .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
        .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom))) {
        topBar?.invoke()
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val viewport = maxHeight
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Box(Modifier.matchParentSize().coreBackdropSource(backdrop, 0).windowAnchoredOnboardingBackground())
                MoriEntranceHost {
                    Column(Modifier.fillMaxWidth().heightIn(min = viewport).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(contentSpacing), content = content)
                }
            }
        }
    }
}

/** H1 title (explicit Figma line break) + Secondary subtitle. */
@Composable
internal fun AuthHeading(@StringRes title: Int, @StringRes subtitle: Int) {
    Text(stringResource(title), Modifier.moriEntrance().fillMaxWidth().semantics { heading() },
        color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
    Text(stringResource(subtitle), Modifier.moriEntrance().fillMaxWidth(), color = MoriColorPrimitives.globalSecondaryText,
        style = MoriTypography.secondary)
}

/**
 * Visible field label (Secondary 14/20, Text colour). The editor also carries its own stable accessible label.
 */
@Composable
internal fun AuthFieldLabel(@StringRes label: Int) {
    Text(stringResource(label), Modifier.moriEntrance(), color = MoriColorPrimitives.globalText, style = MoriTypography.secondary)
}

/**
 * Whether the keyboard action key runs the field's own callback: Done (forms) and Search (UI17 phone finding: the
 * Search key on the Search screen did not save the query to recent searches). Pure.
 */
internal fun imeRunsCallback(imeAction: ImeAction): Boolean = imeAction == ImeAction.Done || imeAction == ImeAction.Search

/** Character a hidden password is exposed as to accessibility services (the platform password bullet). */
private const val PASSWORD_MASK = '•'

/**
 * Input/Text Field 10:45 or Input/Password 10:49 on the shared Soft glass input surface: 20 dp icon, gap 12,
 * Secondary 14/20 text, placeholder in Secondary colour. [secret] masks the text (never transformed) and adds the
 * technical show/hide toggle; Figma has no visibility control. Errors appear under the field and in its semantics.
 */
@Composable
internal fun AuthField(
    state: TextFieldState,
    @StringRes placeholder: Int,
    @DrawableRes icon: Int,
    backdrop: CoreBackdropHandle,
    error: String?,
    readOnly: Boolean,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    @StringRes label: Int,
    secret: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    focusRequester: FocusRequester? = null,
    next: FocusRequester? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    var revealed by remember { mutableStateOf(false) }
    val textStyle = MoriTypography.secondary.copy(color = MoriColorPrimitives.globalText)
    // IME Next goes to the next *input* ([next]): the default "next focusable" of a password field is its show/hide
    // toggle, which swallowed the following typing (UI02 runtime finding). TAB still reaches the toggle.
    val action = KeyboardActionHandler { default ->
        when {
            imeRunsCallback(imeAction) -> { onImeAction(); if (imeAction == ImeAction.Search) default() }
            imeAction == ImeAction.Next && next != null -> next.requestFocus()
            else -> default()
        }
    }
    val accessibleLabel = stringResource(label)
    // Semantics of the editor node itself (the transformation changes no input). Compose 1.10 runs this after the
    // field's own semantics, so it can refine them:
    // - label/error: the editor merges its children, so Compose exposes the label as a stable first child that TalkBack
    //   reads with the field, empty or filled ("Edit box. Email"; verified on API 37, UI02-FIX);
    // - secret: isSensitiveData hides the node from services that are not accessibility tools (API 34+);
    // - secret and hidden: the editable text is exposed as bullets of the same length, like a platform View password
    //   field (Compose 1.10.4 exposed the raw text, and TalkBack spoke typed characters; UI02-FIX). Indices, selection,
    //   IME, autofill data and the set-text action are unchanged. Revealed: the real text, like a visible password.
    val accessibility = remember(accessibleLabel, error, secret, revealed) {
        object : InputTransformation {
            override fun TextFieldBuffer.transformInput() = Unit
            override fun SemanticsPropertyReceiver.applySemantics() {
                contentDescription = accessibleLabel
                if (secret) isSensitiveData = true
                if (secret && !revealed) editableText = AnnotatedString(PASSWORD_MASK.toString().repeat(state.text.length))
                if (error != null) error(error)
            }
        }
    }
    val fieldSemantics = if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier
    // The text field only brings its cursor into view; keep the whole field visible when it gains focus and while the
    // IME opens or changes height (at large font scales the field was half under the keyboard; UI02 runtime finding).
    val bringIntoView = remember { BringIntoViewRequester() }
    val focused by interactionSource.collectIsFocusedAsState()
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused, imeBottom) { if (focused) bringIntoView.bringIntoView() }
    MoriCoreSoftField(backdrop, interactionSource, Modifier.moriEntrance().fillMaxWidth().guideAnchor(accessibleLabel, GuideKind.Field).bringIntoViewRequester(bringIntoView),
        isError = error != null) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = if (secret) 4.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(icon), contentDescription = null, Modifier.size(20.dp), colorFilter = glyphTint(icon))
            Box(Modifier.weight(1f).padding(start = 12.dp, top = 18.dp, bottom = 18.dp)) {
                // Placeholder is visual decoration outside the editor's semantics subtree.
                // The field's stable label must be exposed even after the placeholder disappears.
                if (state.text.isEmpty()) {
                    Text(stringResource(placeholder), Modifier.clearAndSetSemantics {},
                        color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                }
                if (secret) {
                    BasicSecureTextField(state, fieldSemantics.fillMaxWidth(), readOnly = readOnly,
                        inputTransformation = accessibility,
                        textStyle = textStyle,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction,
                            autoCorrectEnabled = false),
                        onKeyboardAction = action, interactionSource = interactionSource,
                        cursorBrush = SolidColor(MoriColorPrimitives.warm),
                        decorator = { inner -> inner() },
                        textObfuscationMode = if (revealed) TextObfuscationMode.Visible else TextObfuscationMode.Hidden)
                } else {
                    BasicTextField(state, fieldSemantics.fillMaxWidth(), readOnly = readOnly, textStyle = textStyle,
                        inputTransformation = accessibility,
                        keyboardOptions = KeyboardOptions(capitalization = capitalization,
                            autoCorrectEnabled = keyboardType != KeyboardType.Email, keyboardType = keyboardType,
                            imeAction = imeAction),
                        onKeyboardAction = action, lineLimits = TextFieldLineLimits.SingleLine,
                        interactionSource = interactionSource, cursorBrush = SolidColor(MoriColorPrimitives.warm),
                        decorator = { inner -> inner() })
                }
            }
            if (secret) PasswordToggle(revealed) { revealed = !revealed }
        }
    }
    if (error != null) {
        // Read through the field's error semantics; visually repeated under the field.
        Text(error, Modifier.clearAndSetSemantics {}, color = MoriColorPrimitives.warm, style = MoriTypography.caption)
    }
}

/** Technical show/hide control: 48 dp target, Caption Violet text, explicit accessibility label and focus ring. */
@Composable
private fun PasswordToggle(revealed: Boolean, onToggle: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val description = stringResource(if (revealed) R.string.password_hide_description else R.string.password_show_description)
    Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        .coreFocusRing(interactionSource, MoriShapes.radius16)
        .clickable(interactionSource, indication = null, role = Role.Button, onClick = onToggle)
        .semantics(mergeDescendants = true) {
            contentDescription = description
            role = Role.Button
        }, contentAlignment = Alignment.Center) {
        Text(stringResource(if (revealed) R.string.password_hide else R.string.password_show),
            Modifier.clearAndSetSemantics {}, color = MoriColorPrimitives.warm, style = MoriTypography.caption)
    }
}

/**
 * Form-level status above the CTA: submitting, or a repository failure in plain words. Announced politely; never a
 * silent button or an endless spinner.
 */
@Composable
internal fun AuthStatus(text: String?) {
    if (text == null) return
    Text(text, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        color = MoriColorPrimitives.warm, style = MoriTypography.caption)
}

@Composable
internal fun submitStatusText(submit: SubmitState, @StringRes notConfigured: Int): String? = when {
    submit.submitting -> stringResource(R.string.status_submitting)
    else -> authErrorText(submit.error, notConfigured)
}

@Composable
internal fun authErrorText(error: AuthError?, @StringRes notConfigured: Int): String? = when (error) {
    null -> null
    AuthError.NotConfigured -> stringResource(notConfigured)
    AuthError.Network -> stringResource(R.string.status_network)
    AuthError.ServiceUnavailable -> stringResource(R.string.status_service_unavailable)
    AuthError.InvalidCredentials -> stringResource(R.string.status_invalid_credentials)
    AuthError.AccountExists -> stringResource(R.string.status_account_exists)
    AuthError.UnexpectedAccount -> stringResource(R.string.status_unexpected_account)
    AuthError.Cancelled -> stringResource(R.string.status_cancelled)
    AuthError.RateLimited -> stringResource(R.string.status_rate_limited)
    AuthError.RecentLoginRequired -> stringResource(R.string.status_recent_login)
    AuthError.CloudDataNotDeleted -> stringResource(R.string.status_cloud_not_deleted)
}

/**
 * Privacy/Private 10:65: Soft glass capsule 150 × 36, Icon/lock 16 + Caption "Chỉ mình tôi", centred, gap 8. Owner
 * request 2026-11-12: it opens "Ai thấy được ký ức này?" ([PrivacyExplainSheet]); it sinks under the finger and a
 * light passes over it once after it appears, so it reads as something to tap.
 */
@Composable
internal fun PrivacyBadge(
    backdrop: CoreBackdropHandle,
    audience: com.mori.memorymap.feature.memory.Audience = com.mori.memorymap.feature.memory.Audience.Private,
    /** Owner 2026-11-16: where the audience can be changed, a tap chooses it ([AudienceSheet]); elsewhere it explains. */
    onChange: ((com.mori.memorymap.feature.memory.Audience) -> Unit)? = null,
    sheetTitle: Int = R.string.audience_sheet_title,
) {
    var open by remember { mutableStateOf(false) }
    if (open) {
        if (onChange != null) com.mori.memorymap.feature.memory.AudienceSheet(audience, sheetTitle,
            onPick = { onChange(it); open = false }, onDismiss = { open = false })
        else PrivacyExplainSheet(onDismiss = { open = false })
    }
    val interaction = remember { MutableInteractionSource() }
    val hint = stringResource(if (onChange != null) R.string.audience_change_hint else R.string.privacy_badge_hint)
    val content: @Composable BoxScope.() -> Unit = {
        Row(Modifier.widthIn(min = 150.dp).heightIn(min = 36.dp).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically) {
            if (audience == com.mori.memorymap.feature.memory.Audience.Private)
                Image(painterResource(R.drawable.auth_icon_lock_small), contentDescription = null, Modifier.size(16.dp),
                    colorFilter = glyphTint(R.drawable.auth_icon_lock_small))
            else Image(painterResource(com.mori.memorymap.feature.memory.audienceIcon(audience)), contentDescription = null,
                Modifier.size(16.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MoriColorPrimitives.warm))
            androidx.compose.animation.AnimatedContent(audience, label = "audience") { a ->
                Text(stringResource(com.mori.memorymap.feature.memory.audienceLabel(a)),
                    color = if (a == com.mori.memorymap.feature.memory.Audience.Private) MoriColorPrimitives.globalSecondaryText
                        else MoriColorPrimitives.warm, style = MoriTypography.caption)
            }
        }
    }
    Box(Modifier.moriEntrance(EntranceStyle.Pop).moriPress(interaction).moriGlint(MoriShapes.radius999)
        .clickable(interaction, indication = null, role = Role.Button, onClickLabel = hint) { open = true }) {
        MoriCoreSoftCapsule(backdrop, unavailable = { content() }, content = content)
    }
}
