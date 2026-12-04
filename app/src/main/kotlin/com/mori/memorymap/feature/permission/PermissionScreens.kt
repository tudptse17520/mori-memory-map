package com.mori.memorymap.feature.permission

import com.mori.memorymap.designsystem.moriFloat
import com.mori.memorymap.designsystem.moriGlint
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.moriEntrance
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriCoreSoftCapsule
import com.mori.memorymap.designsystem.MoriGhostButton
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.onboarding.windowAnchoredOnboardingBackground

/**
 * A.6 Permission / image 32:194 (after a confirmed registration). Prototype: "Cho phép truy cập ảnh" → A.7 32:212
 * ([onContinue], only when the re-read OS grant allows it), "Để sau" → Memory Map 32:354 ([onLater]).
 */
@Composable
internal fun PermissionImageScreen(onContinue: () -> Unit, onLater: () -> Unit) = PermissionEducationScreen(
    PermissionEducation(PhotoPermission, R.drawable.onboarding_photo_friends, R.drawable.permission_image_icon,
        R.string.permission_image_title, R.string.permission_image_body, R.string.permission_image_allow,
        R.string.permission_image_status_full, R.string.permission_image_status_limited,
        R.string.permission_image_status_denied, R.string.permission_image_status_blocked),
    onContinue, onLater)

/**
 * A.7 Permission / pin 32:212. Prototype: "Cho phép khi dùng ứng dụng" → A.8 Permission / bell 32:230 ([onContinue],
 * only when the re-read OS grant allows it), "Để sau" → Memory Map 32:354 ([onLater]). Foreground location only.
 */
@Composable
internal fun PermissionLocationScreen(onContinue: () -> Unit, onLater: () -> Unit) = PermissionEducationScreen(
    PermissionEducation(LocationPermission, R.drawable.onboarding_photo_beach, R.drawable.permission_pin_icon,
        R.string.permission_location_title, R.string.permission_location_body, R.string.permission_location_allow,
        R.string.permission_location_status_full, R.string.permission_location_status_limited,
        R.string.permission_location_status_denied, R.string.permission_location_status_blocked),
    onContinue, onLater)

/**
 * A.8 Permission / bell 32:230 (after A.7). Prototype: "Bật thông báo" → A.9 Memory Map 32:251 ([onContinue], only when
 * the re-read OS grant allows it), "Để sau" → Memory Map 32:354 ([onLater]). Asks for POST_NOTIFICATIONS on a tap only
 * (API 33+); nothing is sent (no channel, no push service). The Notification preview over the photo is the frame's
 * illustration of a reminder, announced as an example, never a real memory.
 */
@Composable
internal fun PermissionNotificationsScreen(onContinue: () -> Unit, onLater: () -> Unit) = PermissionEducationScreen(
    PermissionEducation(NotificationPermission, R.drawable.onboarding_photo_university, R.drawable.permission_bell_icon,
        R.string.permission_bell_title, R.string.permission_bell_body, R.string.permission_bell_allow,
        R.string.permission_bell_status_full, R.string.permission_bell_status_full,
        R.string.permission_bell_status_denied, R.string.permission_bell_status_blocked,
        preview = R.string.permission_bell_preview_title to R.string.permission_bell_preview_body),
    onContinue, onLater)

/** Content of one permission education frame (A.6 / A.7 / A.8 share the layout; only these differ). */
internal class PermissionEducation(
    val kind: PermissionKind,
    @DrawableRes val photo: Int,
    @DrawableRes val icon: Int,
    @StringRes val title: Int,
    @StringRes val body: Int,
    @StringRes val allow: Int,
    @StringRes val statusFull: Int,
    @StringRes val statusLimited: Int,
    @StringRes val statusDenied: Int,
    @StringRes val statusBlocked: Int,
    /** A.8 Notification preview 32:240 (title, body) over the photo; null for A.6 / A.7. */
    val preview: Pair<Int, Int>? = null,
)

/** Figma 32:194 / 32:212 geometry (393 wide frame): photo 313 × 270 at x 40 / y 24 of the 330 story frame, badge 44 at
 * the photo's bottom edge − 24, content padding 20 / gap 16, actions 40 above the bottom (gap 8). */
@Composable
internal fun CapturePermissionSetup(camera: Boolean, onNext: () -> Unit) = PermissionEducationScreen(
    PermissionEducation(
        if (camera) CameraPermission else MicrophonePermission,
        R.drawable.onboarding_photo_friends,
        R.drawable.permission_image_icon,
        if (camera) R.string.permissions_camera else R.string.permissions_microphone,
        if (camera) R.string.permissions_camera_purpose else R.string.permissions_microphone_purpose,
        if (camera) R.string.capture_allow else R.string.permission_allow_microphone,
        R.string.permission_image_status_full, R.string.permission_image_status_limited,
        R.string.permissions_not_allowed, R.string.permission_capture_blocked,
    ), onNext, onNext,
)

private val PhotoMargin = 40.dp
private const val PHOTO_ASPECT = 313f / 270f
private val StoryTop = 24.dp
private val BadgeOverlap = 24.dp
private val StoryBottomGap = 16.dp // 330 − (24 + 270 − 24 + 44)
private val ContentPadding = 20.dp
private val ActionsBottom = 40.dp
private val PreviewInset = 10.dp // x 50 in the 393 frame: 10 inside the photo
private val PreviewAbovePhotoBottom = 94.dp // top 200 vs photo bottom 24 + 270

/**
 * Shared permission education. The CTA asks the OS (system dialog) and continues only when the re-read grant allows
 * it; a denial keeps the user here with the real status. Permanently denied: the CTA opens the app's Settings page.
 * The state is re-read on every resume. "Để sau" is not a denial and records nothing. The screen grants nothing.
 * Recreation never re-launches the dialog: requests start only from a tap, and a pending request is remembered.
 */
@Composable
private fun PermissionEducationScreen(content: PermissionEducation, onContinue: () -> Unit, onLater: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val access = remember(activity, content.kind) { AndroidPermissionAccess(activity, content.kind) }
    var grant by remember { mutableStateOf(access.current()) }
    // Status line only after the user acted here (a request or Settings), never on first entry.
    var acted by rememberSaveable { mutableStateOf(false) }
    var requesting by rememberSaveable { mutableStateOf(false) }
    var rationaleBefore by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(access) {
        // Dialog results are delivered before onResume: a request still marked pending here has no result coming.
        requesting = false
        grant = access.current()
        onPauseOrDispose { }
    }
    androidx.compose.runtime.LaunchedEffect(grant) {
        if (PermissionRules.allowsContinue(grant)) onContinue()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        requesting = false
        acted = true
        grant = access.afterRequest(rationaleBefore)
    }
    val onAllow = {
        when (grant) {
            PermissionGrant.Full, PermissionGrant.Limited -> onContinue()
            PermissionGrant.Denied -> if (!requesting) {
                requesting = true
                rationaleBefore = access.showRationale()
                launcher.launch(access.requested.toTypedArray())
            }
            PermissionGrant.Blocked -> {
                acted = true
                activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", activity.packageName, null)))
            }
        }
    }
    val backdrop = rememberCoreBackdrop()
    val density = LocalDensity.current
    val bottom = maxOf(ActionsBottom, with(density) { WindowInsets.navigationBars.getBottom(this).toDp() } + 8.dp)
    // The scroll area starts below the status bar, so scrolled content never runs under the system icons (small
    // screens / large text); the window-anchored background keeps the two areas seamless (as in AuthScaffold).
    MoriEntranceHost {
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))) {
        val viewport = maxHeight
        val photoWidth = maxWidth - PhotoMargin * 2
        val photoHeight = photoWidth / PHOTO_ASPECT
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // Backdrop source: frame background + photo (the badge's Soft glass samples both).
            Box(Modifier.matchParentSize().coreBackdropSource(backdrop, 0).windowAnchoredOnboardingBackground()) {
                Image(painterResource(content.photo), contentDescription = null,
                    Modifier.padding(start = PhotoMargin, top = StoryTop).moriEntrance(EntranceStyle.Drop).moriFloat(1.3f, 3.dp)
                        .size(photoWidth, photoHeight)
                        .clip(RoundedCornerShape(MoriShapes.radius20)), contentScale = ContentScale.Crop)
            }
            Column(Modifier.fillMaxWidth().heightIn(min = viewport)) {
                // zIndex: Figma draws the Notification preview above the badge (they overlap by 12).
                Box(Modifier.fillMaxWidth().height(StoryTop + photoHeight - BadgeOverlap).zIndex(1f)) {
                    content.preview?.let { (title, body) ->
                        NotificationPreview(title, body, backdrop, Modifier.moriEntrance(EntranceStyle.Drop).padding(horizontal = PhotoMargin + PreviewInset)
                            .offset(y = StoryTop + photoHeight - PreviewAbovePhotoBottom))
                    }
                }
                Box(Modifier.fillMaxWidth().moriEntrance(EntranceStyle.Pop), contentAlignment = Alignment.TopCenter) { IconBadge(content.icon, backdrop) }
                Spacer(Modifier.height(StoryBottomGap))
                Column(Modifier.fillMaxWidth().padding(ContentPadding), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(stringResource(content.title), Modifier.moriEntrance().fillMaxWidth().semantics { heading() },
                        color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
                    Text(stringResource(content.body), Modifier.moriEntrance().fillMaxWidth(),
                        color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                    if (acted) {
                        Text(stringResource(statusText(content, grant)), Modifier.fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite },
                            color = MoriColorPrimitives.warm, style = MoriTypography.caption)
                    }
                }
                Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
                Column(Modifier.fillMaxWidth().padding(start = ContentPadding, end = ContentPadding, bottom = bottom),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val allow = stringResource(content.allow)
                    MoriCoreButton(allow, onAllow, backdrop, unavailable = {
                        CoreUnavailableAction(allow, MoriColorPrimitives.warm, onAllow)
                    }, modifier = Modifier.moriEntrance().fillMaxWidth().moriGlint(MoriShapes.radius16))
                    MoriGhostButton(stringResource(R.string.permission_later), onLater, Modifier.moriEntrance().fillMaxWidth())
                }
            }
        }
    }
    }
}

private fun statusText(content: PermissionEducation, grant: PermissionGrant): Int = when (grant) {
    PermissionGrant.Full -> content.statusFull
    PermissionGrant.Limited -> content.statusLimited
    PermissionGrant.Denied -> content.statusDenied
    PermissionGrant.Blocked -> content.statusBlocked
}

/**
 * Notification preview 32:240: Soft glass, radius 16, padding 16, gap 4, Title + Secondary. An illustration of a
 * reminder: read as one example, not as a memory of the user.
 */
@Composable
private fun NotificationPreview(@StringRes title: Int, @StringRes body: Int, backdrop: CoreBackdropHandle, modifier: Modifier) {
    val description = stringResource(R.string.permission_bell_preview_a11y)
    val content: @Composable BoxScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(title), color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            Text(stringResource(body), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
    }
    MoriCoreGlassPanel(CoreSurface.Soft, backdrop, MoriShapes.radius16, unavailable = { content() },
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }, content = content)
}

/** Action/image 32:201 / Action/pin 32:219 / Action/bell 32:237: 44 dp Soft glass circle, padding 10, icon 24 (decorative, no action). */
@Composable
private fun IconBadge(@DrawableRes icon: Int, backdrop: CoreBackdropHandle) {
    val content: @Composable BoxScope.() -> Unit = {
        Image(painterResource(icon), contentDescription = null, Modifier.padding(10.dp).size(24.dp),
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MoriColorPrimitives.deepWarm))
    }
    MoriCoreSoftCapsule(backdrop, unavailable = { content() }, Modifier.clearAndSetSemantics {}, content = content)
}
