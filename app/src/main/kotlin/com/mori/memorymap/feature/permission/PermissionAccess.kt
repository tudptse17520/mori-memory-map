package com.mori.memorymap.feature.permission

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * A runtime permission as the OS reports it (docs/figma-to-compose-mapping.md: granted / limited / denied / permanent
 * denial; the education screens themselves grant nothing).
 */
enum class PermissionGrant {
    /** Everything the screen asked for (all photos; precise location). */
    Full,

    /** A partial grant the user chose (API 34+ selected photos; approximate location). Enough to continue. */
    Limited,

    /** Not granted; the system dialog can still be shown. */
    Denied,

    /** Not granted and the system will no longer show the dialog: only Settings can change it. */
    Blocked,
}

/** Rules shared by every permission (unit-tested; no Android types). */
object PermissionRules {
    /**
     * [grant] as shown: denied after an explicit earlier denial ([deniedBefore]) while the system no longer offers a
     * rationale means the dialog will not appear again ([PermissionGrant.Blocked]). A never-denied state stays Denied.
     */
    fun classify(grant: PermissionGrant, showRationale: Boolean, deniedBefore: Boolean): PermissionGrant =
        if (grant == PermissionGrant.Denied && deniedBefore && !showRationale) PermissionGrant.Blocked else grant

    /**
     * Whether the request that just returned ended in an explicit denial: still denied ([reread], from the OS, not the
     * callback map) and a rationale existed before or exists now. A dismissed first dialog (no rationale either side)
     * is not a denial, so it never turns into Blocked. "Để sau" never calls this: it is not a denial.
     */
    fun deniedExplicitly(reread: PermissionGrant, rationaleBefore: Boolean, rationaleAfter: Boolean): Boolean =
        reread == PermissionGrant.Denied && (rationaleBefore || rationaleAfter)

    /** A grant that lets the flow continue (full or the partial grant the user chose). */
    fun allowsContinue(grant: PermissionGrant): Boolean =
        grant == PermissionGrant.Full || grant == PermissionGrant.Limited
}

/** What one education screen asks the OS for, and how the OS answer maps to a [PermissionGrant]. */
interface PermissionKind {
    /** Device-preference key remembering an explicit denial (non-secret, not tied to any account). */
    val key: String

    /** The permissions one request asks for on [sdk]. */
    fun requested(sdk: Int): List<String>

    /** Current grant from [granted] (permission → granted) on [sdk], before [PermissionRules.classify]. */
    fun current(sdk: Int, granted: (String) -> Boolean): PermissionGrant
}

/**
 * A.6 Permission / image 32:194: image read access only (no video, no location metadata: ACCESS_MEDIA_LOCATION is an
 * open owner decision). API 34+ lets the user grant selected photos only (Limited).
 */
object PhotoPermission : PermissionKind {
    const val READ_MEDIA_VISUAL_USER_SELECTED = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
    override val key = "photo_denied_before"

    override fun requested(sdk: Int): List<String> = when {
        sdk >= 34 -> listOf(Manifest.permission.READ_MEDIA_IMAGES, READ_MEDIA_VISUAL_USER_SELECTED)
        sdk >= 33 -> listOf(Manifest.permission.READ_MEDIA_IMAGES)
        else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    override fun current(sdk: Int, granted: (String) -> Boolean): PermissionGrant = when {
        sdk >= 33 && granted(Manifest.permission.READ_MEDIA_IMAGES) -> PermissionGrant.Full
        sdk < 33 && granted(Manifest.permission.READ_EXTERNAL_STORAGE) -> PermissionGrant.Full
        sdk >= 34 && granted(READ_MEDIA_VISUAL_USER_SELECTED) -> PermissionGrant.Limited
        else -> PermissionGrant.Denied
    }
}

/**
 * A.7 Permission / pin 32:212 "Cho phép khi dùng ứng dụng": foreground location only (no background location). Both
 * fine and coarse are asked so that, on API 31+, the system lets the user choose precise or approximate; approximate is
 * Limited and is enough to continue. Whether precise should be asked at all is an open owner decision.
 */
object LocationPermission : PermissionKind {
    override val key = "location_denied_before"

    override fun requested(sdk: Int): List<String> =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    override fun current(sdk: Int, granted: (String) -> Boolean): PermissionGrant = when {
        granted(Manifest.permission.ACCESS_FINE_LOCATION) -> PermissionGrant.Full
        granted(Manifest.permission.ACCESS_COARSE_LOCATION) -> PermissionGrant.Limited
        else -> PermissionGrant.Denied
    }
}

/**
 * Reads the real OS state of [kind] for this app. The only thing it stores is whether a request once ended in an
 * explicit denial (a non-secret device preference, separate from any account or session), needed to tell a permanent
 * denial from a dialog that was never answered.
 */
internal class AndroidPermissionAccess(private val activity: Activity, private val kind: PermissionKind) {
    private val preferences = activity.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    val requested: List<String> get() = kind.requested(Build.VERSION.SDK_INT)

    private fun granted(): PermissionGrant = kind.current(Build.VERSION.SDK_INT) {
        ContextCompat.checkSelfPermission(activity, it) == PackageManager.PERMISSION_GRANTED
    }

    fun showRationale(): Boolean = requested.any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }

    /** Current state as shown (re-read on every call: the user may have changed it in Settings). */
    fun current(): PermissionGrant =
        PermissionRules.classify(granted(), showRationale(), preferences.getBoolean(kind.key, false))

    /** After the system dialog returned; [rationaleBefore] was read right before launching it. */
    fun afterRequest(rationaleBefore: Boolean): PermissionGrant {
        if (PermissionRules.deniedExplicitly(granted(), rationaleBefore, showRationale())) {
            preferences.edit().putBoolean(kind.key, true).apply()
        }
        return current()
    }

    private companion object {
        const val PREFERENCES = "mori_permissions"
    }
}

/**
 * B.2 Camera 32:448: the camera only, asked when the camera opens (the user's intent to take a photo). No microphone
 * (no video in this build), no storage permission (photos are written to the app's private storage).
 */
/** Sound for video memories (owner approval 2026-11-09), asked the first time the shutter is held to record. */
object MicrophonePermission : PermissionKind {
    override val key = "microphone_denied_before"

    override fun requested(sdk: Int): List<String> = listOf(Manifest.permission.RECORD_AUDIO)

    override fun current(sdk: Int, granted: (String) -> Boolean): PermissionGrant =
        if (granted(Manifest.permission.RECORD_AUDIO)) PermissionGrant.Full else PermissionGrant.Denied
}

object CameraPermission : PermissionKind {
    override val key = "camera_denied_before"

    override fun requested(sdk: Int): List<String> = listOf(Manifest.permission.CAMERA)

    override fun current(sdk: Int, granted: (String) -> Boolean): PermissionGrant =
        if (granted(Manifest.permission.CAMERA)) PermissionGrant.Full else PermissionGrant.Denied
}

/**
 * A.8 Permission / bell 32:230 "Bật thông báo": POST_NOTIFICATIONS, a runtime permission from API 33 only. Below 33 there
 * is nothing to ask (the user controls notifications in Settings), so the grant is Full and the CTA just continues.
 * Granting it sends nothing: this build has no notification channel, no push service and no reminders.
 */
object NotificationPermission : PermissionKind {
    override val key = "notifications_denied_before"

    override fun requested(sdk: Int): List<String> =
        if (sdk >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()

    override fun current(sdk: Int, granted: (String) -> Boolean): PermissionGrant = when {
        sdk < 33 -> PermissionGrant.Full
        granted(Manifest.permission.POST_NOTIFICATIONS) -> PermissionGrant.Full
        else -> PermissionGrant.Denied
    }
}
