package com.mori.memorymap.navigation

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The real restore path (SavedStateHandle → AppNavViewModel), not only the pure decode (UI03.7 #2 / UI04 A1). */
class AppNavViewModelTest {
    private fun saved(vararg stack: String, drafts: Map<String, String> = emptyMap()) =
        SavedStateHandle(mapOf("nav.stack" to arrayListOf(*stack)) + drafts)

    private fun routes(viewModel: AppNavViewModel) = viewModel.state.value.stack.map { it.route }

    @Test
    fun aPermissionStackWithoutALiveSessionStartsOverAtOnboardingAndForgetsTheRest() {
        val handle = saved("Permission", "PermissionLocation", drafts = mapOf("draft.Register.name" to "Mai"))
        val trace = mutableListOf<String>()
        val viewModel = AppNavViewModel(handle, sessionActive = { false }, trace = { trace += it })
        assertEquals(listOf(AppRoute.Onboarding), routes(viewModel))
        // The rewritten stack is what a later process death restores: never the rejected one, never Register.
        assertEquals(arrayListOf("Onboarding"), handle.get<ArrayList<String>>("nav.stack"))
        assertNull(handle.get<String>("draft.Register.name"))
        assertEquals("restore saved=[Permission, PermissionLocation] session=false decoded=[Onboarding]", trace.single())
    }

    @Test
    fun withTheRealSessionThePermissionStackComesBack() {
        val viewModel = AppNavViewModel(saved("Permission", "PermissionLocation"), sessionActive = { true })
        assertEquals(listOf(AppRoute.Permission, AppRoute.PermissionLocation), routes(viewModel))
    }

    @Test
    fun theSessionIsAskedOnceAtRestoreAndAGuestStackKeepsItsDrafts() {
        var asked = 0
        val handle = saved("Onboarding", "Register", drafts = mapOf("draft.Register.name" to "Mai"))
        val viewModel = AppNavViewModel(handle, sessionActive = { asked++; false })
        assertEquals(listOf(AppRoute.Onboarding, AppRoute.Register), routes(viewModel))
        assertEquals("Mai", handle.get<String>("draft.Register.name"))
        assertEquals(1, asked)
    }

    @Test
    fun eachSaveIsWrittenAtOnceSoAProcessDeathRightAfterANavigationRestoresIt() {
        val handle = SavedStateHandle()
        val viewModel = AppNavViewModel(handle, sessionActive = { true })
        viewModel.navigate(AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
        assertEquals(arrayListOf("MemoryMap"), handle.get<ArrayList<String>>("nav.stack"))
        assertEquals(listOf(AppRoute.MemoryMap), routes(AppNavViewModel(handle, sessionActive = { true })))
    }

    @Test
    fun enteringTheMapRequiresAnAccountEvenAfterRestoringOrGoingBack() {
        var authenticated = false
        val nav = AppNavViewModel(SavedStateHandle(), sessionActive = { authenticated })
        nav.navigate(AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
        assertEquals(listOf(AppRoute.Onboarding), routes(nav))
        nav.navigate(AppRoute.Onboarding, AppRoute.Login, clearStack = true)
        nav.navigate(AppRoute.Login, AppRoute.Register)
        nav.navigate(AppRoute.Register, AppRoute.Permission, clearStack = true)
        assertEquals(listOf(AppRoute.Onboarding), routes(nav))
        authenticated = true
        nav.navigate(AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
        nav.navigate(AppRoute.MemoryMap, AppRoute.Timeline)
        authenticated = false
        nav.checkSession()
        nav.back(AppRoute.Onboarding)
        assertEquals(listOf(AppRoute.Onboarding), routes(nav))
    }
}
