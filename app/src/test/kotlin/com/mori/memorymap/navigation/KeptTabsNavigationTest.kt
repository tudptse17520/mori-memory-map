package com.mori.memorymap.navigation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner decision 2026-11-12: smooth tab switching; main tabs stay one level above the Map and are kept alive. */
class KeptTabsNavigationTest {
    private fun signedIn(): AppNavState =
        AppNavigator.navigate(AppNavigator.start(), AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)

    private fun AppNavState.go(to: AppRoute) = AppNavigator.navigate(this, top.route, to)

    @Test
    fun `tabs never pile up and Back from any tab returns to the Map`() {
        val state = signedIn().go(AppRoute.Timeline).go(AppRoute.Friends).go(AppRoute.Profile)
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Profile), state.stack.map { it.route })
        assertEquals(listOf(AppRoute.MemoryMap), AppNavigator.back(state, AppRoute.Profile).stack.map { it.route })
        assertEquals(listOf(AppRoute.MemoryMap), state.go(AppRoute.MemoryMap).stack.map { it.route })
    }

    @Test
    fun `a tab from a deeper screen returns to one level above the Map`() {
        val calendar = signedIn().go(AppRoute.Timeline).go(AppRoute.Calendar)
        val timeline = calendar.stack[1]
        // The same tab: back to its entry as it was.
        assertEquals(listOf(timeline), calendar.go(AppRoute.Timeline).stack.drop(1))
        // Another tab: the deeper screens and the Timeline give way.
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Friends), calendar.go(AppRoute.Friends).stack.map { it.route })
        // The camera from a tab, then another tab from the camera.
        val camera = signedIn().go(AppRoute.Timeline).go(AppRoute.Capture)
        assertEquals(listOf(AppRoute.MemoryMap, AppRoute.Profile), camera.go(AppRoute.Profile).stack.map { it.route })
    }

    @Test
    fun `tabs belong to their Map's group, other screens to none`() {
        val state = signedIn().go(AppRoute.Timeline).go(AppRoute.Calendar)
        val map = state.stack[0]
        assertEquals(map.id, map.tabGroup)
        assertEquals(map.id, state.stack[1].tabGroup)
        assertNull(state.top.tabGroup)
        // A new Map (signed out and in again) is a new group.
        val login = AppNavigator.navigate(state, AppRoute.Calendar, AppRoute.Login, clearStack = true)
        val again = AppNavigator.navigate(login, AppRoute.Login, AppRoute.MemoryMap, clearStack = true)
        assertTrue(again.top.tabGroup != map.id)
        assertEquals(again.top.id, again.top.tabGroup)
    }

    @Test
    fun `a restored stack gets its groups back`() {
        val restored = AppNavigator.decode(listOf("MemoryMap", "Timeline", "Calendar"), sessionActive = true)
        assertEquals(listOf(0L, 0L, null), restored.stack.map { it.tabGroup })
        assertEquals(listOf<Long?>(null), AppNavigator.decode(listOf("Login")).stack.map { it.tabGroup })
    }

    private class Probe : ViewModel() {
        var cleared = false
        override fun onCleared() { cleared = true }
    }

    private fun AppNavViewModel.probe(entry: BackStackEntry): Probe =
        ViewModelProvider.create(storeFor(entry), viewModelFactory { initializer { Probe() } })[Probe::class]

    @Test
    fun `a tab's ViewModels live while its Map does, not while its entry does`() {
        val nav = AppNavViewModel(SavedStateHandle(), sessionActive = { true })
        nav.navigate(AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
        nav.navigate(AppRoute.MemoryMap, AppRoute.Friends)
        val friends = nav.probe(nav.state.value.top)
        nav.navigate(AppRoute.Friends, AppRoute.MemoryMap)
        assertFalse(friends.cleared)
        nav.navigate(AppRoute.MemoryMap, AppRoute.Friends)
        assertSame(friends, nav.probe(nav.state.value.top))
        // A deeper screen's ViewModel still goes with its entry.
        nav.navigate(AppRoute.Friends, AppRoute.FriendInvite)
        val invite = nav.probe(nav.state.value.top)
        nav.back(AppRoute.FriendInvite)
        assertTrue(invite.cleared)
        // Leaving the Map (signed out) clears the kept tabs.
        nav.navigate(AppRoute.Friends, AppRoute.Login, clearStack = true)
        assertTrue(friends.cleared)
        nav.navigate(AppRoute.Login, AppRoute.MemoryMap, clearStack = true)
        nav.navigate(AppRoute.MemoryMap, AppRoute.Friends)
        assertNotSame(friends, nav.probe(nav.state.value.top))
    }
}
