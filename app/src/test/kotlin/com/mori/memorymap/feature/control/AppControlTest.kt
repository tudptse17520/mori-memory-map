package com.mori.memorymap.feature.control

import com.mori.memorymap.feature.plus.PlusDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppControlTest {
    @Test
    fun groupChatsAndMoriTapFollowTheAdminSwitches() {
        // Owner 2026-12-03: Admin and the app stay in sync; absent means on, false pauses the feature.
        assertTrue(AppControl.parse(mapOf("flags" to emptyMap<String, Boolean>())).enabled(CoreFeatureFlags.GROUP_CHATS))
        val off = AppControl.parse(mapOf("flags" to mapOf(CoreFeatureFlags.GROUP_CHATS to false, CoreFeatureFlags.MORI_TAP to false)))
        assertFalse(off.enabled(CoreFeatureFlags.GROUP_CHATS))
        assertFalse(off.enabled(CoreFeatureFlags.MORI_TAP))
        assertEquals("groupChats", CoreFeatureFlags.GROUP_CHATS) // the key admin/src/pages/live/LiveControl.tsx writes
        assertEquals("moriTap", CoreFeatureFlags.MORI_TAP)
    }

    @Test
    fun maintenanceStartsOnScheduleAndUnlocksAtTheEndEvenWithACachedConfiguration() {
        val control = AppControl.parse(mapOf("maintenanceWindow" to mapOf(
            "startsAt" to 10_000L, "endsAt" to 20_000L, "kind" to "upgrade",
        )))
        assertFalse(control.isMaintaining(9_999))
        assertTrue(control.isMaintaining(10_000))
        assertEquals(1L, control.maintenanceWindow?.secondsLeft(19_999))
        assertFalse(control.isMaintaining(20_000))
        assertTrue(control.copy(maintenance = true).isMaintaining(20_000))
    }
    @Test
    fun apkUpdatesRequireANewerVersionBoundedSizeAndSha256() {
        val next = ApkRelease(27, 1024, "ab".repeat(32))
        assertTrue(next.isNewerThan(26))
        assertFalse(next.isNewerThan(27))
        assertFalse(next.isNewerThan(28))
        assertFalse(next.copy(size = 0).isNewerThan(26))
        assertFalse(next.copy(size = Long.MAX_VALUE).isNewerThan(26))
        assertFalse(next.copy(sha256 = "ab").isNewerThan(26))
    }

    @Test
    fun nothingWrittenMeansNoChange() {
        val c = AppControl.parse(null)
        assertFalse(c.maintenance)
        assertFalse(c.needsUpdate(17))
        assertTrue(c.enabled(PlusDestination.World))
        assertNull(c.announcement)
    }

    @Test
    fun maintenanceAndMinimumVersion() {
        val c = AppControl.parse(mapOf("maintenance" to true, "maintenanceMessage" to "  Bảo trì 15 phút  ", "minVersionCode" to 18L))
        assertTrue(c.maintenance)
        assertEquals("Bảo trì 15 phút", c.maintenanceMessage)
        assertTrue(c.needsUpdate(17))
        assertFalse(c.needsUpdate(18))
    }

    @Test
    fun onlyFeaturesSwitchedOffAreOff() {
        val c = AppControl.parse(mapOf("flags" to mapOf("world3d" to false, "capsules" to true, "jar" to "no", 3 to false)))
        assertFalse(c.enabled(PlusDestination.World))
        assertTrue(c.enabled(PlusDestination.Capsules))
        assertTrue(c.enabled(PlusDestination.Jar))
        assertTrue(c.enabled(PlusDestination.Live))
    }

    @Test
    fun everyMoriPlusFeatureHasItsOwnSwitch() {
        val keys = PlusDestination.entries.map { AppControl.flagOf(it) }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun announcementShowsOnlyWhenActiveAndComplete() {
        val base = mapOf("id" to "an1", "title" to "Chào", "body" to "Nội dung", "audience" to "plus", "active" to true)
        val c = AppControl.parse(mapOf("announcement" to base))
        assertEquals(Announcement("an1", "Chào", "Nội dung", plusOnly = true), c.announcement)
        assertNull(AppControl.parse(mapOf("announcement" to base + ("active" to false))).announcement)
        assertNull(AppControl.parse(mapOf("announcement" to base + ("title" to ""))).announcement)
        assertFalse(AppControl.parse(mapOf("announcement" to base + ("audience" to "all"))).announcement!!.plusOnly)
    }

    @Test
    fun wrongTypesAreIgnored() {
        val c = AppControl.parse(mapOf("maintenance" to "yes", "minVersionCode" to "99", "flags" to listOf(1)))
        assertFalse(c.maintenance)
        assertEquals(0, c.minVersionCode)
        assertTrue(c.flags.isEmpty())
    }
}
