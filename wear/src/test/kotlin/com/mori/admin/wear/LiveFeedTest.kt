package com.mori.admin.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveFeedTest {
    private val today = "2026-11-14"
    private val now = 1_000_000_000_000L
    private fun p(uid: String, days: List<String> = emptyList(), plus: Boolean = false, created: Long? = null) = Profile(uid, "Tên $uid", days, created, plus)
    private fun snap(profiles: List<Profile> = emptyList(), reports: List<ReportDoc> = emptyList(), control: Control = Control()) =
        LiveSnapshot(profiles.associateBy { it.uid }, reports.associateBy { it.id }, control)

    @Test
    fun aPhoneOpeningMoriANewProfileAndTheBadgeAreNamed() {
        val before = snap(listOf(p("a", listOf("2026-11-13")), p("b", plus = false)))
        val after = snap(listOf(p("a", listOf("2026-11-13", today)), p("b", plus = true), p("c")))
        val kinds = LiveFeed.diff(before, after, today, now).map { it.kind to it.subject }.toSet()
        assertEquals(setOf(ChangeKind.Opened to "Tên a", ChangeKind.PlusOn to "Tên b", ChangeKind.NewProfile to "Tên c"), kinds)
    }

    @Test
    fun reportsArrivingAndHandledAreReportedByReason() {
        val before = snap(reports = listOf(ReportDoc("r1", "spam", "profile", "open", 1)))
        val after = snap(reports = listOf(ReportDoc("r1", "spam", "profile", "resolved", 1), ReportDoc("r2", "harassment", "share", "open", 2)))
        val changes = LiveFeed.diff(before, after, today, now)
        assertTrue(changes.any { it.kind == ChangeKind.Resolved && it.subject == "spam" })
        assertTrue(changes.any { it.kind == ChangeKind.NewReport && it.subject == "harassment" })
    }

    @Test
    fun everyAppSwitchFromThePageShowsUp() {
        val before = snap(control = Control(maintenance = false, minVersionCode = 0, paused = setOf("jar"), announcement = null))
        val after = snap(control = Control(maintenance = true, minVersionCode = 16, paused = setOf("games"), announcement = "Chào"))
        val got = LiveFeed.diff(before, after, today, now).map { it.kind to it.subject }
        assertEquals(listOf(ChangeKind.MaintenanceOn to "", ChangeKind.UpdateRequired to "16", ChangeKind.FeaturePaused to "games",
            ChangeKind.FeatureResumed to "jar", ChangeKind.AnnouncementOn to "Chào"), got)
    }

    @Test
    fun nothingChangedIsNothingToShow() {
        val s = snap(listOf(p("a", listOf(today))), listOf(ReportDoc("r", "spam", "profile", "open", 1)), Control(maintenance = true))
        assertTrue(LiveFeed.diff(s, s, today, now).isEmpty())
    }

    @Test
    fun openingTheAppTellsTheLastDayAndTheLog() {
        val s = snap(listOf(p("new", created = now - 3_600_000), p("old", created = now - 3 * 86_400_000L)),
            listOf(ReportDoc("r", "spam", "profile", "open", now - 60_000)))
        val h = LiveFeed.history(s, listOf(LogEntry("l1", now - 120_000, "admin", "đã bật bảo trì")), now)
        assertEquals(listOf("report:r", "log:l1", "new:new"), LiveFeed.merge(emptyList(), h).map { it.key })
    }

    @Test
    fun mergeKeepsOneOfEachNewestFirstAndAtMostThirty() {
        val many = (1..40).map { Change(ChangeKind.Opened, "x$it", it.toLong(), "k$it") }
        val merged = LiveFeed.merge(many.take(20), many.drop(15) + many[0])
        assertEquals(LiveFeed.LIMIT, merged.size)
        assertEquals(40L, merged.first().at)
        assertEquals(merged.map { it.key }.distinct().size, merged.size)
        assertFalse(Change(ChangeKind.Opened, "a", 0, "k").important)
    }
}
