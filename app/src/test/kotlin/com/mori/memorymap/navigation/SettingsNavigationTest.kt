package com.mori.memorymap.navigation

import com.mori.memorymap.feature.settings.SettingsRow
import com.mori.memorymap.feature.settings.SettingsTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI15 C5: each Settings row with a Figma reaction opens its screen above Settings, and Back returns to Settings. */
class SettingsNavigationTest {
    private fun routes(state: AppNavState) = state.stack.map { it.route }
    private val map = AppNavigator.navigate(AppNavigator.start(), AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
    private val profile = AppNavigator.navigate(map, AppRoute.MemoryMap, AppNavigator.profileEntry(sessionActive = true))
    private val settings = AppNavigator.navigate(profile, AppRoute.Profile, AppRoute.Settings)

    @Test
    fun everyRowLeadsToItsFigmaTarget() {
        val expected = mapOf(
            SettingsRow.Appearance to AppRoute.Appearance,
            SettingsRow.Notifications to AppRoute.NotificationPreferences,
            SettingsRow.Location to AppRoute.PermissionSettings,
            SettingsRow.Import to AppRoute.Import,
            SettingsRow.Privacy to AppRoute.PrivacySettings,
            SettingsRow.Sync to AppRoute.SyncSettings,
            SettingsRow.Help to AppRoute.Help,
            SettingsRow.About to AppRoute.About,
        )
        for (row in SettingsRow.entries) {
            assertEquals(row.name, expected[row], settingsRoute(row.target))
        }
        assertNull(settingsRoute(SettingsTarget.None))
    }

    @Test
    fun theTargetsOpenAboveSettingsAndBackReturnsToIt() {
        for (to in listOf(AppRoute.PermissionSettings, AppRoute.PrivacySettings, AppRoute.Appearance, AppRoute.SyncSettings)) {
            val open = AppNavigator.navigate(settings, AppRoute.Settings, to)
            assertNull(to.name, open.unavailable)
            assertEquals(routes(settings) + to, routes(open))
            assertEquals(routes(settings), routes(AppNavigator.back(open, to)))
        }
    }

    @Test
    fun theTargetsNeedASessionAndAreNeverRestoredWithoutOne() {
        for (to in listOf(AppRoute.PermissionSettings, AppRoute.PrivacySettings, AppRoute.Appearance, AppRoute.SyncSettings)) {
            assertTrue(to.name, to.implemented && to.requiresSession)
            val open = AppNavigator.navigate(settings, AppRoute.Settings, to)
            assertEquals(routes(open), routes(AppNavigator.decode(AppNavigator.encode(open), sessionActive = true)))
            assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.decode(AppNavigator.encode(open))))
        }
    }

    @Test
    fun notificationPreferencesRestoreAboveSettingsOnlyWithTheSession() {
        val target = requireNotNull(settingsRoute(SettingsRow.Notifications.target))
        val open = AppNavigator.navigate(settings, AppRoute.Settings, target)
        assertEquals(AppRoute.NotificationPreferences, open.top.route)
        val saved = AppNavigator.encode(open)

        val restored = AppNavigator.decode(saved, sessionActive = true)
        assertEquals(routes(settings) + AppRoute.NotificationPreferences, routes(restored))
        assertEquals(routes(settings), routes(AppNavigator.back(restored, AppRoute.NotificationPreferences)))
        assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.decode(saved, sessionActive = false)))
    }
}
