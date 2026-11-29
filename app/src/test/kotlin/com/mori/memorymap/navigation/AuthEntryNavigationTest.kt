package com.mori.memorymap.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI05 B: the "Cá nhân" tab of a guest opens Login above the Memory Map (technical addition; never a session). */
class AuthEntryNavigationTest {
    private fun routes(state: AppNavState) = state.stack.map { it.route }
    private val map = AppNavigator.navigate(AppNavigator.start(), AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
    private val login = AppNavigator.navigate(AppNavigator.start(), AppRoute.Onboarding, AppRoute.Login, clearStack = true)

    @Test
    fun signedOutUsersCanRegisterOrResetTheirPasswordAndReturnToLogin() {
        for (route in listOf(AppRoute.Register, AppRoute.ForgotPassword, AppRoute.PhoneLogin)) {
            val form = AppNavigator.navigate(login, AppRoute.Login, route)
            val restored = AppNavigator.decode(AppNavigator.encode(form))
            assertEquals(listOf(AppRoute.Login, route), routes(restored))
            assertEquals(listOf(AppRoute.Login), routes(AppNavigator.back(restored, route)))
        }
    }

    @Test
    fun aLateRegistrationResultCannotReplaceThePasswordRecoveryScreen() {
        val registration = AppNavigator.navigate(login, AppRoute.Login, AppRoute.Register)
        val returned = AppNavigator.back(registration, AppRoute.Register)
        val recovery = AppNavigator.navigate(returned, AppRoute.Login, AppRoute.ForgotPassword)
        val lateResult = AppNavigator.navigate(recovery, AppRoute.Register, AppRoute.Permission, clearStack = true)

        assertEquals(recovery, lateResult)
        val restored = AppNavigator.decode(AppNavigator.encode(lateResult), sessionActive = false)
        assertEquals(listOf(AppRoute.Login, AppRoute.ForgotPassword), routes(restored))
        assertEquals(listOf(AppRoute.Login), routes(AppNavigator.back(restored, AppRoute.ForgotPassword)))
    }

    @Test
    fun withASessionTheTabOpensTheProfileAndSignOutLeavesNoSessionRoute() {
        assertEquals(AppRoute.Profile, AppNavigator.profileEntry(sessionActive = true))
        val profile = AppNavigator.navigate(map, AppRoute.MemoryMap, AppNavigator.profileEntry(sessionActive = true))
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Profile), routes(profile))
        assertNull(profile.unavailable)
        // Restored with the real session: kept. After sign-out (no session): never restored.
        assertEquals(routes(profile), routes(AppNavigator.decode(AppNavigator.encode(profile), sessionActive = true)))
        assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.decode(AppNavigator.encode(profile))))
        // Owner request 2026-11-04: the Profile rows open their screens above the Profile.
        for (to in listOf(AppRoute.LifeStatistics, AppRoute.EditProfile, AppRoute.SavedMemories)) {
            assertEquals(routes(profile) + to, routes(AppNavigator.navigate(profile, AppRoute.Profile, to)))
        }
        // UI15 C3: Row/Quyền riêng tư opens Support 46 Privacy above the Profile; Back returns to it.
        val privacy = AppNavigator.navigate(profile, AppRoute.Profile, AppRoute.PrivacySettings)
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Profile, AppRoute.PrivacySettings), routes(privacy))
        assertEquals(routes(profile), routes(AppNavigator.back(privacy, AppRoute.PrivacySettings)))
        // UI14 C: Row/Cài đặt opens Support 45 Settings, above the Profile.
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Profile, AppRoute.Settings),
            routes(AppNavigator.navigate(profile, AppRoute.Profile, AppRoute.Settings)))
    }

    @Test
    fun signingOutOpensIntroductionAndNeverReturnsToTheAccount() {
        val profile = AppNavigator.navigate(map, AppRoute.MemoryMap, AppNavigator.profileEntry(sessionActive = true))
        val settings = AppNavigator.navigate(profile, AppRoute.Profile, AppRoute.Settings)
        val intro = AppNavigator.navigate(settings, AppRoute.Settings, AppRoute.Onboarding, clearStack = true)
        val login = AppNavigator.navigate(intro, AppRoute.Onboarding, AppRoute.Login, clearStack = true)
        assertEquals(listOf(AppRoute.Onboarding), routes(intro))
        assertEquals(listOf(AppRoute.Login), routes(login))
        assertFalse(routes(login).any { it.requiresSession })
        // Back on that Login asks to leave the app instead of opening the map.
        assertEquals(RootBackAction.AskExit, rootBackAction(AppRoute.Login, login.stack.size, null, 0))
        // Every sign-out path of the host (Profile, Settings, Privacy) goes there and locks the app.
        val host = java.io.File(System.getProperty("user.dir"),
            "src/main/kotlin/com/mori/memorymap/navigation/MoriAppHost.kt").readText()
        assertEquals(3, Regex("""onSignedOut = \{ signedOutToOnboarding\(navigation, route, onboarding, SignOutLock.of\(context\), AccountTraces.of\(context\)\) \}""")
            .findAll(host).count())
        assertFalse(host.contains("onSignedOut = { navigation.navigate(route, AppRoute.MemoryMap, clearStack = true) }"))
    }
}
