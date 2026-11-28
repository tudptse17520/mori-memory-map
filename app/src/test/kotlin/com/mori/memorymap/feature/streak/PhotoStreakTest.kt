package com.mori.memorymap.feature.streak

import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** UI20.F: the rules written in Figma 447:3849…470:5411. */
class PhotoStreakTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val today = LocalDate.of(2026, 10, 9)
    private fun back(n: Int) = today.minusDays(n.toLong())
    private fun millis(y: Int, mo: Int, d: Int, h: Int, mi: Int) = LocalDateTime.of(y, mo, d, h, mi).atZone(StreakZone).toInstant().toEpochMilli()

    @Test
    fun streakFlamesStartAtTheLeftAndKeepTheActualDatesAcrossMonths() {
        val run = StreakRun(LocalDate.of(2026, 9, 30), LocalDate.of(2026, 10, 1))
        val short = streakFlameDays(run, today)
        assertEquals((0L..6L).map { run.start.plusDays(it) }, short.map { it.date })
        assertEquals(listOf(true, true, false, false, false, false, false), short.map { it.lit })
        val long = streakFlameDays(StreakRun(run.start.minusDays(30), run.end), today)
        assertEquals(run.end.minusDays(6), long.first().date)
        assertTrue(long.all { it.lit })
    }

    @Test
    fun aDayIsCountedOnceAndAtMidnightVietnamTime() {
        assertEquals(LocalDate.of(2026, 10, 9), streakDay(millis(2026, 10, 9, 23, 59)))
        assertEquals(LocalDate.of(2026, 10, 10), streakDay(millis(2026, 10, 10, 0, 0)))
        assertTrue(qualifies(millis(2026, 10, 9, 8, 0), millis(2026, 10, 9, 23, 59)))
        assertFalse("taken yesterday, saved today", qualifies(millis(2026, 10, 9, 23, 59), millis(2026, 10, 10, 0, 1)))
        assertEquals(1, photoStreakSummary(listOf(today, today), today).current)
    }

    @Test
    fun phasesFollowTheDesign() {
        assertEquals(StreakPhase.Empty, photoStreakSummary(emptyList(), today).phase)
        val done = photoStreakSummary(listOf(today, back(1), back(2)), today)
        assertEquals(StreakPhase.Completed, done.phase)
        assertEquals(3, done.current)
        val atRisk = photoStreakSummary(listOf(back(1), back(2)), today)
        assertEquals(StreakPhase.AtRisk, atRisk.phase)
        assertEquals("today is still open: the count stands", 2, atRisk.current)
        val missed = photoStreakSummary((2..6).map(::back), today)
        assertEquals(StreakPhase.Missed, missed.phase)
        assertEquals(0, missed.current)
        assertEquals(5, missed.previous)
        val ended = photoStreakSummary((3..7).map(::back), today)
        assertEquals(StreakPhase.Ended, ended.phase)
        assertEquals(5, ended.previous)
        assertEquals(5, ended.best)
    }

    @Test
    fun aDayFromAWrongClockIsIgnored() {
        assertEquals(StreakPhase.AtRisk, photoStreakSummary(listOf(back(1), today.plusDays(3)), today).phase)
    }

    @Test
    fun goalsMatchTheProgressFrames() {
        assertEquals(7, streakGoal(1))
        assertEquals(7, streakGoal(5))
        assertEquals("7 / 7", 7, streakGoal(7))
        assertEquals(30, streakGoal(8))
        assertEquals("30 / 30", 30, streakGoal(30))
        assertEquals(100, streakGoal(31))
        assertEquals("past a year the goal moves on", 730, streakGoal(400))
        assertEquals(1095, streakGoal(731))
        assertEquals(7, nextMilestone(5))
        assertEquals(730, nextMilestone(365))
    }

    @Test
    fun milestonesAreDatedInsideTheirRun() {
        val run = StreakRun(LocalDate.of(2026, 9, 24), LocalDate.of(2026, 10, 4))
        assertEquals(11, run.days)
        assertEquals(listOf(Milestone(3, LocalDate.of(2026, 9, 26)), Milestone(7, LocalDate.of(2026, 9, 30))), milestonesOf(run))
    }

    @Test
    fun theCalendarNeverCallsADayBeforeTheFirstOneMissed() {
        val month = YearMonth.of(2026, 10)
        val days = listOf(LocalDate.of(2026, 10, 3), LocalDate.of(2026, 10, 4), LocalDate.of(2026, 10, 7))
        val cells = streakCalendar(month, days, today).associateBy { it.date.dayOfMonth }
        assertEquals(StreakDayKind.Blank, cells[2]!!.kind)
        assertEquals(StreakDayKind.Completed, cells[3]!!.kind)
        assertEquals(StreakDayKind.Missed, cells[5]!!.kind)
        assertEquals(StreakDayKind.Missed, cells[8]!!.kind)
        assertEquals("today is not missed yet", StreakDayKind.Upcoming, cells[9]!!.kind)
        assertTrue(cells[9]!!.today)
        assertEquals(StreakDayKind.Upcoming, cells[20]!!.kind)
    }

    /** Owner 2026-11-11: a streak keeps growing for as long as every day counts; 7 is only the first goal. */
    @Test
    fun aStreakHasNoEnd() {
        for (length in listOf(8, 31, 366, 1000, 5000)) {
            val summary = photoStreakSummary((0 until length).map(::back), today)
            assertEquals(length, summary.current)
            assertEquals(length, summary.best)
            assertTrue("the bar never runs past its goal at $length", summary.goal >= summary.current)
        }
    }

    @Test
    fun everyFullYearIsAMilestone() {
        assertTrue(isMilestone(730))
        assertFalse(isMilestone(400))
        val run = StreakRun(today.minusDays(1099), today)
        assertEquals(listOf(3, 7, 30, 100, 365, 730, 1095), milestonesOf(run).map { it.days })
        assertEquals(listOf(100, 365), upcomingMilestones(30))
        assertEquals(listOf(730), upcomingMilestones(365))
        assertEquals(StreakPage.Reached(730), StreakPage.decode("reached:730"))
    }

    @Test
    fun theFlameRowEndsToday() {
        assertEquals(listOf(false, false, false, false, true, false, true), recentFlames(listOf(today, back(2)), today))
    }

    @Test
    fun pagesSurviveTheRouteArgument() {
        val pages = listOf(StreakPage.Rules, StreakPage.NotCounted, StreakPage.Reminders, StreakPage.Recovery, StreakPage.Calendar,
            StreakPage.History, StreakPage.Memories, StreakPage.Milestones, StreakPage.ReminderSettings, StreakPage.ReminderTime,
            StreakPage.NotificationDenied, StreakPage.NotificationsQuiet, StreakPage.Day(today), StreakPage.Reached(30))
        for (page in pages) assertEquals(page, StreakPage.decode(page.encode()))
        assertNull(StreakPage.decode("day:not-a-date"))
        assertNull("not a milestone", StreakPage.decode("reached:8"))
        assertNull(StreakPage.decode("something-new"))
    }

    private fun store(file: File = File(folder.root, "s/photo.log")) = StreakDayStore(file).also { it.load() }

    @Test
    fun recordsPersistAndRepeatsChangeNothing() {
        val file = File(folder.root, "s/photo.log")
        val first = store(file)
        first.record(today, "a")
        first.record(today, "a")
        first.record(today, "b")
        first.record(back(1), "c")
        val again = store(file).data as StreakData.Ready
        assertEquals(setOf("a", "b"), again.days[today])
        assertEquals(setOf("c"), again.days[back(1)])
    }

    @Test
    fun aDamagedLogIsUnavailableNeverAZeroStreak() {
        val file = File(folder.root, "photo.log").also { it.writeText("2026-10-09 a\nnot a date\n") }
        val damaged = store(file)
        assertEquals(StreakData.Unavailable, damaged.data)
        damaged.record(today, "b") // waits; the file is not overwritten with a shorter list
        assertTrue(file.readText().contains("not a date"))
        file.writeText("2026-10-09 a\n")
        damaged.load()
        assertEquals(setOf("a", "b"), (damaged.data as StreakData.Ready).days[today])
    }

    @Test
    fun theLightingPlaysOncePerSurfacePerDay() {
        val s = store()
        s.record(today, "a")
        val fresh = streakBadge(s.data, today)!!
        assertTrue(fresh.ignite)
        s.markLit(FlameSurface.Badge, today)
        assertFalse(streakBadge(s.data, today)!!.ignite)
        assertEquals("the home screen has its own", null, (s.data as StreakData.Ready).lit[FlameSurface.Home])
        assertNull("no badge from data that cannot be read", streakBadge(StreakData.Unavailable, today))
        assertTrue("a new day lights again", streakBadge(s.data.let { (it as StreakData.Ready).copy(days = it.days + (today.plusDays(1) to setOf("b"))) }, today.plusDays(1))!!.ignite)
    }
}
