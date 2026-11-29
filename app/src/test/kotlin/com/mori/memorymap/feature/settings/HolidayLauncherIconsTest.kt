package com.mori.memorymap.feature.settings

import org.junit.Assert.*
import org.junit.Test

class HolidayLauncherIconsTest {
    private class Aliases(vararg initial: HolidayTheme) : LauncherAliasAccess {
        val active = initial.map { it.launcherAlias() }.toMutableSet()
        val events = mutableListOf<String>()
        var failEnable = false
        override fun enabled(alias: String) = alias in active
        override fun enable(alias: String) {
            if (failEnable) throw SecurityException()
            active += alias; events += "enable $alias"
        }
        override fun disable(alias: String) {
            active -= alias; events += "disable $alias"
            assertTrue("never zero icons", active.isNotEmpty())
        }
    }
    @Test fun everyHolidayAndOrdinaryDayHasOneDistinctAlias() {
        assertEquals(HolidayTheme.entries.size, HolidayTheme.entries.map { it.launcherAlias() }.toSet().size)
    }
    @Test fun changingAndEndingAHolidayEnablesTheNewIconBeforeDisablingTheOldOne() {
        val aliases = Aliases(HolidayTheme.None)
        for (theme in HolidayTheme.entries.reversed()) {
            assertTrue(updateLauncherIcon(theme, aliases))
            assertEquals(setOf(theme.launcherAlias()), aliases.active)
        }
        assertTrue(aliases.events.first().startsWith("enable"))
    }
    @Test fun resumingWithTheSameDayDoesNotNotifyTheLauncherAgain() {
        val aliases = Aliases(HolidayTheme.Christmas)
        assertTrue(updateLauncherIcon(HolidayTheme.Christmas, aliases))
        assertTrue(aliases.events.isEmpty())
    }
    @Test fun aRefusedNewIconKeepsTheOldLaunchableIcon() {
        val aliases = Aliases(HolidayTheme.None).also { it.failEnable = true }
        assertFalse(updateLauncherIcon(HolidayTheme.Tet, aliases))
        assertEquals(setOf(HolidayTheme.None.launcherAlias()), aliases.active)
    }
    @Test fun repairsMultipleAliasesLeftByAnInterruptedOlderUpdate() {
        val aliases = Aliases(HolidayTheme.None, HolidayTheme.Tet, HolidayTheme.Christmas)
        assertTrue(updateLauncherIcon(HolidayTheme.Tet, aliases))
        assertEquals(setOf(HolidayTheme.Tet.launcherAlias()), aliases.active)
    }
    @Test fun moriPlusShowsItsIconOnOrdinaryDaysAndHolidaysStillWin() {
        val aliases = Aliases(HolidayTheme.None)
        assertTrue(updateLauncherIcon(HolidayTheme.None, aliases, plus = true))
        assertEquals(setOf(PLUS_LAUNCHER_ALIAS), aliases.active)
        assertTrue(updateLauncherIcon(HolidayTheme.Tet, aliases, plus = true))
        assertEquals(setOf(HolidayTheme.Tet.launcherAlias()), aliases.active)
        assertTrue(updateLauncherIcon(HolidayTheme.None, aliases, plus = false))
        assertEquals(setOf(HolidayTheme.None.launcherAlias()), aliases.active)
        assertEquals(LAUNCHER_ALIASES.size, LAUNCHER_ALIASES.toSet().size)
    }
}
