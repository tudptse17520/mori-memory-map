package com.mori.memorymap.feature.plus

import android.content.Context
import com.mori.memorymap.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.compose.runtime.collectAsState
import com.google.firebase.auth.FirebaseAuth
import com.mori.memorymap.navigation.SignOutLock

/**
 * Whether this person has Mori+ (owner request 2026-11-13: when upgraded, the app icon turns premium and a Mori+ badge
 * shows, which friends may see). Debug and explicitly opted-in tester APKs can preview [active]. Play builds ignore the stored preview choice.
 */
class MoriPlusStatus private constructor(context: Context, val canPreview: Boolean) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val uidFlow = MutableStateFlow<String?>(null)
    private val activeFlow = MutableStateFlow(false)
    private val showFlow = MutableStateFlow(true)
    private val welcomedFlow = MutableStateFlow(false)

    val accountUid: StateFlow<String?> = uidFlow.asStateFlow()

    init {
        val uid = signedInUid(context)
        // The old device-wide settings can only be carried into the session present at upgrade.
        val keys = listOf(KEY_PREVIEW, KEY_SHOW_FRIENDS, KEY_SYNCED, KEY_WELCOMED)
        if (keys.any(prefs::contains)) {
            prefs.edit().apply {
                for (key in keys) {
                    if (prefs.contains(key) && uid != null && !prefs.contains(accountPreference(uid, key))) {
                        putBoolean(accountPreference(uid, key), prefs.getBoolean(key, false))
                    }
                    remove(key)
                }
            }.apply()
        }
        bindAccount(uid)
    }

    internal fun bindAccount(uid: String?) {
        if (uidFlow.value == uid) return
        val preview = uid != null && canPreview && prefs.getBoolean(accountPreference(uid, KEY_PREVIEW), false)
        showFlow.value = uid == null || prefs.getBoolean(accountPreference(uid, KEY_SHOW_FRIENDS), true)
        welcomedFlow.value = uid != null && (!prefs.getBoolean(accountPreference(uid, KEY_WELCOME_PENDING), false) ||
            prefs.getBoolean(accountPreference(uid, KEY_WELCOMED), false))
        activeFlow.value = preview
        uidFlow.value = uid
    }

    /** Mori+ is on for this person. */
    val active: StateFlow<Boolean> = activeFlow.asStateFlow()

    /** Friends may see the badge (the person's own choice; on by default once Mori+ is on). */
    val showToFriends: StateFlow<Boolean> = showFlow.asStateFlow()

    /** The welcome ([MoriPlusWelcome]) was shown for this upgrade. */
    val welcomed: StateFlow<Boolean> = welcomedFlow.asStateFlow()

    fun markWelcomed() {
        val uid = uidFlow.value ?: return
        if (!activeFlow.value) return
        skipRestoredWelcome(uid)
    }

    /** A restored entitlement is not a new upgrade. */
    internal fun skipRestoredWelcome(uid: String) {
        prefs.edit().remove(accountPreference(uid, KEY_WELCOME_PENDING))
            .putBoolean(accountPreference(uid, KEY_WELCOMED), true).apply()
        if (uidFlow.value == uid) welcomedFlow.value = true
    }

    /** What the person's profile should tell friends: the badge only with Mori+ and their consent. */
    val badgeForFriends: Boolean get() = badgeForFriends(activeFlow.value, showFlow.value)

    /** Preview Mori+ on a development or opt-in tester build. */
    fun setPreview(on: Boolean) {
        if (!canPreview) return
        val uid = uidFlow.value ?: return
        if (activeFlow.value == on) return
        // Turning Mori+ off resets the welcome, so the next upgrade is celebrated again.
        prefs.edit().putBoolean(accountPreference(uid, KEY_PREVIEW), on)
            .putBoolean(accountPreference(uid, KEY_WELCOME_PENDING), on)
            .putBoolean(accountPreference(uid, KEY_WELCOMED), false).apply()
        welcomedFlow.value = false
        activeFlow.value = on
    }

    fun setShowToFriends(on: Boolean) {
        val uid = uidFlow.value ?: return
        prefs.edit().putBoolean(accountPreference(uid, KEY_SHOW_FRIENDS), on).apply()
        showFlow.value = on
    }

    /** The badge value last written to the person's profile, so it is written again only when it changes. */
    internal fun syncedBadge(uid: String): Boolean? = accountPreference(uid, KEY_SYNCED).let { key ->
        if (prefs.contains(key)) prefs.getBoolean(key, false) else null
    }

    internal fun setSyncedBadge(uid: String, value: Boolean) {
        prefs.edit().putBoolean(accountPreference(uid, KEY_SYNCED), value).apply()
    }

    companion object {
        const val FILE = "mori-plus"
        private const val KEY_PREVIEW = "preview"
        private const val KEY_SHOW_FRIENDS = "showToFriends"
        private const val KEY_SYNCED = "syncedBadge"
        private const val KEY_WELCOMED = "welcomed"
        private const val KEY_WELCOME_PENDING = "welcomePending"
        @Volatile private var instance: MoriPlusStatus? = null
        internal fun signedInUid(context: Context): String? = if (SignOutLock.of(context).locked) null else runCatching {
            FirebaseAuth.getInstance().currentUser?.takeUnless { it.isAnonymous }?.uid
        }.getOrNull()
        fun of(context: Context): MoriPlusStatus = instance ?: synchronized(this) {
            instance ?: MoriPlusStatus(context.applicationContext, (BuildConfig.DEBUG || BuildConfig.MORI_PLUS_PREVIEW)).also { instance = it }
        }
    }
}

internal fun accountPreference(uid: String, key: String): String = "account/$uid/$key"

/** Friends see the badge only when Mori+ is on and the person allows it. Pure. */
fun badgeForFriends(active: Boolean, showToFriends: Boolean): Boolean = active && showToFriends

/**
 * Whether Mori+ is on for this person, for the screens (owner 2026-11-17: plain Mori cannot use a Mori+ feature until
 * the Mori+ preview switch is on; a release build has no switch and no purchase yet, so there they are introduced only).
 */
@androidx.compose.runtime.Composable
fun rememberPlusOn(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val status = androidx.compose.runtime.remember(context) { MoriPlusStatus.of(context) }
    return status.active.collectAsState().value
}
