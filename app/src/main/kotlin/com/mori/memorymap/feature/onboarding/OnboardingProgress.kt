package com.mori.memorymap.feature.onboarding

import android.content.SharedPreferences

/**
 * Whether this device has already finished or skipped Onboarding, so a later cold start goes from the splash straight
 * to the guest destination (Memory Map). A device preference, never a session: having seen Onboarding grants no
 * account state and no session-only route (owner decision UI03.8 #4: SharedPreferences, no dependency).
 */
interface OnboardingProgress {
    /** True once Onboarding was finished or skipped on this device. */
    suspend fun hasSeenOnboarding(): Boolean

    suspend fun hasSeenFilm(): Boolean = hasSeenOnboarding()

    suspend fun markFilmSeen() = Unit

    /** Records that Onboarding was finished or skipped. */
    suspend fun markSeen()
}

/** First launch every time (tests, previews). */
object NoOnboardingProgress : OnboardingProgress {
    override suspend fun hasSeenOnboarding() = false
    override suspend fun markSeen() = Unit
}

/**
 * One boolean in its own preferences file (`mori_onboarding`), separate from permissions and from anything
 * account-related. Migration: installs from before this flag existed have no entry and see Onboarding once more; an
 * entry of an unexpected type (never written by this app) is read as "not seen" instead of crashing.
 */
class SharedPreferencesOnboardingProgress(private val preferences: SharedPreferences) : OnboardingProgress {
    override suspend fun hasSeenOnboarding(): Boolean = try {
        preferences.getBoolean(KEY, false)
    } catch (_: ClassCastException) {
        false
    }

    override suspend fun markSeen() {
        preferences.edit().putBoolean(KEY, true).apply()
    }

    override suspend fun hasSeenFilm(): Boolean = (runCatching { preferences.getBoolean(FILM_KEY, false) }.getOrDefault(false)) || hasSeenOnboarding()

    override suspend fun markFilmSeen() {
        preferences.edit().putBoolean(FILM_KEY, true).apply()
    }

    companion object {
        const val FILE = "mori_onboarding"
        const val KEY = "onboarding_seen"
        private const val FILM_KEY = "first_film_seen"
    }
}
