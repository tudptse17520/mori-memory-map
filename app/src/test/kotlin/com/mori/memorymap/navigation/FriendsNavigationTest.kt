package com.mori.memorymap.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI16 E: the Friends routes need a session, carry their ids, and are never restored without a session. */
class FriendsNavigationTest {
    private fun routes(state: AppNavState) = state.stack.map { it.route }
    private val map = AppNavigator.navigate(AppNavigator.start(), AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
    private val friends = AppNavigator.navigate(map, AppRoute.MemoryMap, AppRoute.Friends)
    private val all = listOf(AppRoute.Friends, AppRoute.FriendInvite, AppRoute.FriendRequests, AppRoute.FriendManage,
        AppRoute.ShareToFriend, AppRoute.SharedMemoryView)

    @Test
    fun everyFriendsRouteIsBuiltAndNeedsASession() {
        for (route in all) assertTrue(route.name, route.implemented && route.requiresSession)
        assertEquals(RouteArgument.FriendPair, AppRoute.FriendManage.argument)
        assertEquals(RouteArgument.FriendPair, AppRoute.ShareToFriend.argument)
        assertEquals(RouteArgument.ShareId, AppRoute.SharedMemoryView.argument)
        assertNull(friends.unavailable)
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Friends), routes(friends))
    }

    @Test
    fun aFriendFlowStacksAndBacksOut() {
        val manage = AppNavigator.navigate(friends, AppRoute.Friends, AppRoute.FriendManage, argument = "a_b")
        val share = AppNavigator.navigate(manage, AppRoute.FriendManage, AppRoute.ShareToFriend, argument = "a_b")
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Friends, AppRoute.FriendManage, AppRoute.ShareToFriend), routes(share))
        assertEquals("a_b", share.top.argument)
        assertEquals(routes(manage), routes(AppNavigator.back(share, AppRoute.ShareToFriend)))
        // Without its id a route is not entered.
        assertEquals(friends, AppNavigator.navigate(friends, AppRoute.Friends, AppRoute.SharedMemoryView))
    }

    @Test
    fun restoredOnlyWithALiveSession() {
        val view = AppNavigator.navigate(friends, AppRoute.Friends, AppRoute.SharedMemoryView, argument = "s1")
        assertEquals(routes(view), routes(AppNavigator.decode(AppNavigator.encode(view), sessionActive = true)))
        assertEquals(listOf(AppRoute.Onboarding), routes(AppNavigator.decode(AppNavigator.encode(view))))
    }
}
