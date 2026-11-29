package com.mori.memorymap.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppNavigatorTest {
    private fun routes(state: AppNavState) = state.stack.map { it.route }

    private fun go(state: AppNavState, vararg steps: Pair<AppRoute, AppRoute>) =
        steps.fold(state) { s, (from, to) -> AppNavigator.navigate(s, from, to) }

    @Test
    fun notificationOpensTheRightConversationEvenWhenAnotherChatIsOnTheStack() {
        val map = AppNavigator.navigate(AppNavigator.start(), AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
        val friends = AppNavigator.navigate(map, AppRoute.MemoryMap, AppRoute.Friends)
        val first = AppNavigator.navigate(friends, AppRoute.Friends, AppRoute.Chat, argument = "first")
        val second = AppNavigator.navigate(first, AppRoute.Chat, AppRoute.Chat, argument = "second")
        assertEquals("second", second.top.argument)
        assertNotEquals(first.top.id, second.top.id)
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Friends, AppRoute.Chat), routes(second))
        val detail = AppNavigator.navigate(second, AppRoute.Chat, AppRoute.FriendManage, argument = "second")
        assertEquals("first", AppNavigator.navigate(detail, AppRoute.FriendManage, AppRoute.Chat, argument = "first").top.argument)
    }

    @Test
    fun openingASecondMemoryFromAReactionReplacesThePreviousDetail() {
        val map = AppNavigator.navigate(AppNavigator.start(), AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
        val first = AppNavigator.navigate(map, AppRoute.MemoryMap, AppRoute.MemoryDetail, argument = "first")
        val second = AppNavigator.navigate(first, AppRoute.MemoryDetail, AppRoute.MemoryDetail, argument = "second")

        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.MemoryDetail), routes(second))
        assertEquals("second", second.top.argument)
        assertNotEquals(first.top.id, second.top.id)
        assertEquals(second, AppNavigator.navigate(second, AppRoute.MemoryDetail, AppRoute.MemoryDetail, argument = "second"))
    }

    @Test
    fun onboardingReachesRegisterAndLoginAndBackReturnsToTheCaller() {
        val start = AppNavigator.start()
        assertEquals(listOf(AppRoute.Onboarding), routes(start))
        val register = go(start, AppRoute.Onboarding to AppRoute.Register)
        assertEquals(listOf(AppRoute.Onboarding, AppRoute.Register), routes(register))
        assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.back(register, AppRoute.Register)))
        val forgot = go(start, AppRoute.Onboarding to AppRoute.Login, AppRoute.Login to AppRoute.ForgotPassword)
        assertEquals(listOf(AppRoute.Onboarding, AppRoute.Login, AppRoute.ForgotPassword), routes(forgot))
        assertEquals(listOf(AppRoute.Onboarding, AppRoute.Login), routes(AppNavigator.back(forgot, AppRoute.ForgotPassword)))
    }

    @Test
    fun aSecondTapFromTheOutgoingScreenIsDropped() {
        val login = go(AppNavigator.start(), AppRoute.Onboarding to AppRoute.Login)
        val register = AppNavigator.navigate(login, AppRoute.Login, AppRoute.Register)
        // Double tap on "Đăng ký": the second request still names Login, which is no longer on top.
        assertEquals(register, AppNavigator.navigate(register, AppRoute.Login, AppRoute.Register))
        assertEquals(register, AppNavigator.navigate(register, AppRoute.Login, AppRoute.ForgotPassword))
        // A late Back from a screen that is already gone does not pop the new top.
        assertEquals(register, AppNavigator.back(register, AppRoute.ForgotPassword))
    }

    @Test
    fun aRouteAlreadyOnTheStackIsReturnedToInsteadOfDuplicated() {
        val deep = go(AppNavigator.start(), AppRoute.Onboarding to AppRoute.Login, AppRoute.Login to AppRoute.Register)
        val again = AppNavigator.navigate(deep, AppRoute.Register, AppRoute.Login)
        assertEquals(listOf(AppRoute.Onboarding, AppRoute.Login), routes(again))
        // The returned-to entry keeps its identity (its ViewModel and form survive).
        assertEquals(deep.stack[1], again.top)
    }

    @Test
    fun destinationsNotBuiltYetAreReportedNotFaked() {
        val map = AppNavigator.navigate(AppNavigator.start(), AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
        val search = AppNavigator.navigate(map, AppRoute.MemoryMap, AppRoute.Audience)
        assertEquals(routes(map), routes(search))
        assertEquals(AppRoute.Audience, search.unavailable?.route)
        // A clearStack request to a missing screen keeps the stack intact.
        val bell = AppNavigator.navigate(map, AppRoute.MemoryMap, AppRoute.Audience, clearStack = true)
        assertEquals(routes(map), routes(bell))
        assertEquals(AppRoute.Audience, bell.unavailable?.route)
        // Two equal reports are distinct; a stale acknowledgement does not hide the newer one.
        val twice = AppNavigator.navigate(search, AppRoute.MemoryMap, AppRoute.Audience)
        assertNotEquals(search.unavailable, twice.unavailable)
        assertEquals(twice, AppNavigator.noticeShown(twice, search.unavailable!!.serial))
        assertNull(AppNavigator.noticeShown(twice, twice.unavailable!!.serial).unavailable)
    }

    @Test
    fun everyMemoryMapReactionIsReportedUntilItsScreenExists() {
        val map = AppNavigator.navigate(AppNavigator.start(), AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
        // Camera (Capture, UI04), Timeline (UI05) and Profile (UI06, with a session) are built; "Cá nhân" opens Login for a
        // guest (AuthEntryNavigationTest).
        // The other reactions are still reported.
        // UI16 E: Friends is built (with a session; FriendsNavigationTest).
        // Owner request 2026-11-04: the bell opens Notifications ("Ngày này năm trước").
        val next = AppNavigator.navigate(map, AppRoute.MemoryMap, AppRoute.Audience)
        assertEquals(listOf(AppRoute.MemoryMap), routes(next))
        assertEquals(AppRoute.Audience, next.unavailable?.route)
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Notifications),
            routes(AppNavigator.navigate(map, AppRoute.MemoryMap, AppRoute.Notifications)))
    }

    @Test
    fun skipLaterAndSignInMakeMemoryMapTheRootSoBackLeavesTheApp() {
        // Onboarding "Bỏ qua" → Memory Map as a guest.
        val skip = AppNavigator.navigate(AppNavigator.start(), AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
        assertEquals(listOf(AppRoute.MemoryMap), routes(skip))
        assertEquals(skip, AppNavigator.back(skip, AppRoute.MemoryMap))
        // Login success → Memory Map; credentials are never behind it.
        val login = go(AppNavigator.start(), AppRoute.Onboarding to AppRoute.Login)
        val signedIn = AppNavigator.navigate(login, AppRoute.Login, AppRoute.MemoryMap, clearStack = true)
        assertEquals(listOf(AppRoute.MemoryMap), routes(signedIn))
        // Register success → Permission (photo) → Permission (location) → "Để sau" → Memory Map.
        val register = go(AppNavigator.start(), AppRoute.Onboarding to AppRoute.Register)
        val photo = AppNavigator.navigate(register, AppRoute.Register, AppRoute.Permission, clearStack = true)
        val location = AppNavigator.navigate(photo, AppRoute.Permission, AppRoute.PermissionLocation)
        assertEquals(listOf(AppRoute.Permission, AppRoute.PermissionLocation), routes(location))
        assertEquals(listOf(AppRoute.Permission), routes(AppNavigator.back(location, AppRoute.PermissionLocation)))
        val later = AppNavigator.navigate(location, AppRoute.PermissionLocation, AppRoute.MemoryMap, clearStack = true)
        assertEquals(listOf(AppRoute.MemoryMap), routes(later))
        // Photo "Để sau" skips location too.
        assertEquals(listOf(AppRoute.MemoryMap),
            routes(AppNavigator.navigate(photo, AppRoute.Permission, AppRoute.MemoryMap, clearStack = true)))
        // Location "Cho phép khi dùng ứng dụng" leads to A.8 32:230 (UI05); Back returns to A.7; both A.8 actions
        // replace the onboarding stack with the Memory Map, and the bell needs the same session to be restored.
        val bell = AppNavigator.navigate(location, AppRoute.PermissionLocation, AppRoute.PermissionNotifications)
        assertEquals(routes(location) + AppRoute.PermissionNotifications, routes(bell))
        assertNull(bell.unavailable)
        assertEquals(routes(location), routes(AppNavigator.back(bell, AppRoute.PermissionNotifications)))
        assertEquals(listOf(AppRoute.MemoryMap), routes(AppNavigator.navigate(bell, AppRoute.PermissionNotifications,
            AppRoute.MemoryMap, clearStack = true)))
        assertEquals(routes(bell), routes(AppNavigator.decode(AppNavigator.encode(bell), sessionActive = true)))
        assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.decode(AppNavigator.encode(bell))))
        // A double tap on "Để sau": the second request comes from a screen that is gone.
        assertEquals(later, AppNavigator.navigate(later, AppRoute.PermissionLocation, AppRoute.MemoryMap, clearStack = true))
    }

    @Test
    fun clearStackReplacesTheWholeStackForABuiltDestination() {
        val forgot = go(AppNavigator.start(), AppRoute.Onboarding to AppRoute.Login, AppRoute.Login to AppRoute.ForgotPassword)
        val replaced = AppNavigator.navigate(forgot, AppRoute.ForgotPassword, AppRoute.Register, clearStack = true)
        assertEquals(listOf(AppRoute.Register), routes(replaced))
        // Ids stay unique after replacement.
        assertEquals(forgot.stack.size, forgot.stack.map { it.id }.toSet().size)
        assertEquals(true, replaced.top.id !in forgot.stack.map { it.id })
        val restored = AppNavigator.decode(AppNavigator.encode(replaced))
        assertEquals(routes(replaced), routes(restored))
        assertEquals(restored, AppNavigator.back(restored, AppRoute.Register))
        val pushed = AppNavigator.navigate(restored, AppRoute.Register, AppRoute.Login)
        val restoredAgain = AppNavigator.decode(AppNavigator.encode(pushed))
        assertEquals(listOf(AppRoute.Register), routes(AppNavigator.back(restoredAgain, AppRoute.Login)))
    }

    @Test
    fun backOnTheRootIsLeftToTheRootScreen() {
        val start = AppNavigator.start()
        assertEquals(start, AppNavigator.back(start, AppRoute.Onboarding))
    }

    @Test
    fun restorationKeepsTheStackAndRejectsUnknownOrUnbuiltRoutes() {
        val forgot = go(AppNavigator.start(), AppRoute.Onboarding to AppRoute.Login, AppRoute.Login to AppRoute.ForgotPassword)
        assertEquals(routes(forgot), routes(AppNavigator.decode(AppNavigator.encode(forgot))))
        assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.decode(null)))
        assertEquals(listOf(AppRoute.Login), routes(AppNavigator.decode(listOf("Login"))))
        assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.decode(listOf("Login", "Login"))))
        assertEquals(listOf(AppRoute.Onboarding, AppRoute.Login),
            routes(AppNavigator.decode(listOf("Onboarding", "Nope", "Filters", "Login"))))
    }

    private val forgot = go(AppNavigator.start(), AppRoute.Onboarding to AppRoute.Login,
        AppRoute.Login to AppRoute.ForgotPassword)

    @Test
    fun resetLinkSentNeedsTheConfirmedAddressAndReturnsToLogin() {
        // Without the confirmed address the screen is not entered at all.
        assertEquals(forgot, AppNavigator.navigate(forgot, AppRoute.ForgotPassword, AppRoute.ResetLinkSent))
        val sent = AppNavigator.navigate(forgot, AppRoute.ForgotPassword, AppRoute.ResetLinkSent,
            argument = "kiemthu.mori@example.com")
        assertEquals(AppRoute.ResetLinkSent, sent.top.route)
        assertEquals("kiemthu.mori@example.com", sent.top.argument)
        // Figma 42:1295: Back and "Trở về đăng nhập" go to Login 42:1241 (not to Forgot Password).
        val back = AppNavigator.back(sent, AppRoute.ResetLinkSent)
        assertEquals(listOf(AppRoute.Onboarding, AppRoute.Login), routes(back))
        assertEquals(forgot.stack[1], back.top)
        // Arguments are only kept by routes that declare one.
        assertNull(AppNavigator.navigate(forgot, AppRoute.ForgotPassword, AppRoute.Register, argument = "x").top.argument)
    }

    @Test
    fun argumentsSurviveSaveAndRestore() {
        val sent = AppNavigator.navigate(forgot, AppRoute.ForgotPassword, AppRoute.ResetLinkSent,
            argument = "kiemthu.mori@example.com")
        val restored = AppNavigator.decode(AppNavigator.encode(sent))
        assertEquals(sent.stack.map { it.route to it.argument }, restored.stack.map { it.route to it.argument })
        assertEquals(listOf(AppRoute.Onboarding, AppRoute.Login), routes(AppNavigator.back(restored, AppRoute.ResetLinkSent)))
        // A link-sent entry without its address is invalid: start over rather than show an empty confirmation.
        assertEquals(listOf(AppRoute.Onboarding),
            routes(AppNavigator.decode(listOf("Onboarding", "Login", "ForgotPassword", "ResetLinkSent"))))
    }

    @Test
    fun routesThatNeedASessionAreRestoredOnlyWithALiveSession() {
        val register = go(AppNavigator.start(), AppRoute.Onboarding to AppRoute.Register)
        val permission = AppNavigator.navigate(register, AppRoute.Register, AppRoute.Permission, clearStack = true)
        assertEquals(listOf(AppRoute.Permission), routes(permission))
        val saved = AppNavigator.encode(permission)
        // A saved route is not proof of sign-in: no session (production today) → start over.
        assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.decode(saved)))
        assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.decode(saved, sessionActive = false)))
        // With a live session from the real session source the replacement root round-trips.
        val restored = AppNavigator.decode(saved, sessionActive = true)
        assertEquals(listOf(AppRoute.Permission), routes(restored))
        assertEquals(restored, AppNavigator.back(restored, AppRoute.Permission))
        // The location step needs the session as well.
        val location = AppNavigator.encode(AppNavigator.navigate(restored, AppRoute.Permission, AppRoute.PermissionLocation))
        assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.decode(location)))
        assertEquals(listOf(AppRoute.Permission, AppRoute.PermissionLocation),
            routes(AppNavigator.decode(location, sessionActive = true)))
    }

    @Test
    fun removedFeaturesRestoreTheirCallerAndMemoryArgument() {
        for (retired in listOf("Games", "Postcard")) {
            val state = AppNavigator.decode(listOf("MemoryMap", "Search", "MemoryDetail\u0000saved-memory", retired), sessionActive = true)
            assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Search, AppRoute.MemoryDetail), routes(state))
            assertEquals("saved-memory", state.top.argument)
            val search = AppNavigator.back(state, AppRoute.MemoryDetail)
            assertEquals(AppRoute.Search, search.top.route)
            assertEquals(AppRoute.MemoryMap, AppNavigator.back(search, AppRoute.Search).top.route)
        }
    }

    @Test
    fun legacyMapStacksRequireASignedInAccount() {
        assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.decode(listOf("MemoryMap"))))
        assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.decode(listOf("MemoryMap", "Login"))))
        assertEquals(listOf(AppRoute.MemoryMap),
            routes(AppNavigator.decode(listOf("MemoryMap", "Filters"), sessionActive = true)))
    }
}
