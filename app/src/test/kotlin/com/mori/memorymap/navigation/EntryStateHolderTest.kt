package com.mori.memorymap.navigation

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI12 D: per-entry UI state (Timeline list position) lives exactly as long as its back-stack entry. */
class EntryStateHolderTest {
    private class Position(var index: Int = 0)

    @Test
    fun aValueIsCreatedOnceAndKeptForItsEntryAndKey() {
        val holder = EntryStateHolder()
        var created = 0
        val first = holder.get(3L, "list") { created++; Position() }
        first.index = 17
        assertSame(first, holder.get(3L, "list") { created++; Position() })
        assertEquals(17, holder.get(3L, "list") { Position() }.index)
        assertEquals(1, created)
    }

    @Test
    fun entriesAndKeysNeverShareAValue() {
        val holder = EntryStateHolder()
        val a = holder.get(1L, "list") { Position() }
        assertNotSame(a, holder.get(2L, "list") { Position() })
        assertNotSame(a, holder.get(1L, "other") { Position() })
    }

    @Test
    fun retainDropsTheValuesOfEntriesThatLeftTheStack() {
        val holder = EntryStateHolder()
        holder.get(1L, "list") { Position(5) }
        holder.get(2L, "list") { Position(9) }
        holder.retain(setOf(1L))
        assertEquals(setOf(1L), holder.entryIds)
        assertEquals(5, holder.get(1L, "list") { Position() }.index)
        assertEquals(0, holder.get(2L, "list") { Position() }.index)
    }

    @Test
    fun theTimelinePositionSurvivesCameraBackAndOtherTabsButNotLeavingItsMap() {
        val nav = AppNavViewModel(SavedStateHandle(), sessionActive = { true })
        nav.navigate(AppRoute.Onboarding, AppRoute.MemoryMap, clearStack = true)
        nav.navigate(AppRoute.MemoryMap, AppRoute.Timeline)
        val timeline = nav.state.value.top
        val position = nav.entryState(timeline, "timeline.list") { Position() }.apply { index = 23 }

        nav.navigate(AppRoute.Timeline, AppRoute.Capture)
        val camera = nav.state.value.top
        assertNotSame(position, nav.entryState(camera, "timeline.list") { Position() })
        nav.back(AppRoute.Capture)
        assertEquals(timeline, nav.state.value.top)
        assertSame(position, nav.entryState(timeline, "timeline.list") { Position() })
        assertEquals(23, nav.entryState(timeline, "timeline.list") { Position() }.index)

        // Owner decision 2026-11-12: the main tabs are kept alive, so another tab and back keeps the position, even
        // though the Timeline comes back as a new entry.
        nav.navigate(AppRoute.Timeline, AppRoute.MemoryMap)
        nav.navigate(AppRoute.MemoryMap, AppRoute.Friends)
        nav.navigate(AppRoute.Friends, AppRoute.Timeline)
        val again = nav.state.value.top
        assertTrue(again.id != timeline.id)
        assertSame(position, nav.entryState(again, "timeline.list") { Position() })

        // A new Memory Map (signed out, signed in again) starts every tab afresh; the old values are gone.
        nav.navigate(AppRoute.Timeline, AppRoute.Login, clearStack = true)
        nav.navigate(AppRoute.Login, AppRoute.MemoryMap, clearStack = true)
        nav.navigate(AppRoute.MemoryMap, AppRoute.Timeline)
        assertEquals(0, nav.entryState(nav.state.value.top, "timeline.list") { Position() }.index)
        assertEquals(0, nav.entryState(again, "timeline.list") { Position() }.index)
    }
}
