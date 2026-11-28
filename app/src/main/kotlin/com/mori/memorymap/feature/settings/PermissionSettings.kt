package com.mori.memorymap.feature.settings

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import com.mori.memorymap.R
import com.mori.memorymap.feature.permission.CameraPermission
import com.mori.memorymap.feature.permission.LocationPermission
import com.mori.memorymap.feature.permission.PermissionGrant
import com.mori.memorymap.feature.permission.PhotoPermission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The four cards of 47 Permission Settings 42:1912, in Figma order. */
enum class AppPermission { Camera, Photos, Location, Notifications }

/** What a card says (Figma: "Đã cho phép", "Giới hạn", "Chưa cho phép"). */
enum class PermissionStatus(@param:StringRes val text: Int) {
    Allowed(R.string.permissions_allowed),

    /** Selected photos only (API 34+), or approximate location. */
    Limited(R.string.permissions_limited),

    /** Denied, permanently or not: either way only the system can change it from here. */
    NotAllowed(R.string.permissions_not_allowed),
}

fun statusOf(grant: PermissionGrant): PermissionStatus = when (grant) {
    PermissionGrant.Full -> PermissionStatus.Allowed
    PermissionGrant.Limited -> PermissionStatus.Limited
    PermissionGrant.Denied, PermissionGrant.Blocked -> PermissionStatus.NotAllowed
}

/** Notifications as the user set them for Mori (the app switch; on API 33+ it is off until POST_NOTIFICATIONS). */
fun notificationGrant(enabled: Boolean): PermissionGrant = if (enabled) PermissionGrant.Full else PermissionGrant.Denied

/**
 * The card's second line: what Mori does with the permission in this build. Figma's lines are kept where true; two
 * are replaced (inferred, owner to approve): Ảnh with full access (the grid lists the library, only chosen photos are
 * used) and Thông báo (Figma promises reminders; this build sends none).
 */
@StringRes
fun purposeOf(permission: AppPermission, status: PermissionStatus): Int = when (permission) {
    AppPermission.Camera -> R.string.permissions_camera_purpose
    AppPermission.Photos -> if (status == PermissionStatus.Limited) R.string.permissions_photos_purpose_limited
        else R.string.permissions_photos_purpose
    AppPermission.Location -> R.string.permissions_location_purpose
    AppPermission.Notifications -> R.string.permissions_notifications_purpose
}

/** The OS state of every permission of the screen, read fresh on each call. */
fun interface PermissionStatusSource {
    fun read(): Map<AppPermission, PermissionGrant>
}

@Immutable
data class PermissionSettingsUiState(val statuses: Map<AppPermission, PermissionStatus> = emptyMap())

/**
 * 47 Permission Settings (UI15 C2): the real grants of Mori, read again on every resume (the user may have changed
 * them in the system screen "Mở cài đặt thiết bị" opens). Shows state only; it grants or asks nothing.
 */
class PermissionSettingsViewModel(private val source: PermissionStatusSource) : ViewModel() {
    private val mutable = MutableStateFlow(PermissionSettingsUiState())
    val state: StateFlow<PermissionSettingsUiState> = mutable.asStateFlow()

    fun refresh() {
        val grants = source.read()
        mutable.value = PermissionSettingsUiState(AppPermission.entries.associateWith {
            statusOf(grants[it] ?: PermissionGrant.Denied)
        })
    }
}

/** [PermissionStatusSource] on the OS: the same rules as the education screens, and the app's notification switch. */
internal class AndroidPermissionStatusSource(context: Context) : PermissionStatusSource {
    private val app = context.applicationContext

    override fun read(): Map<AppPermission, PermissionGrant> {
        val sdk = Build.VERSION.SDK_INT
        val granted = { permission: String ->
            ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED
        }
        return mapOf(
            AppPermission.Camera to CameraPermission.current(sdk, granted),
            AppPermission.Photos to PhotoPermission.current(sdk, granted),
            AppPermission.Location to LocationPermission.current(sdk, granted),
            AppPermission.Notifications to notificationGrant(NotificationManagerCompat.from(app).areNotificationsEnabled()),
        )
    }
}
