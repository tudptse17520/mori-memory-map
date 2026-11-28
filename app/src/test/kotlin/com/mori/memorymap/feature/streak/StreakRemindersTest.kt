package com.mori.memorymap.feature.streak

import com.mori.memorymap.R
import com.mori.memorymap.feature.control.nextDailyReminderAt
import com.mori.memorymap.feature.control.isDailyReminderTime
import java.time.ZoneId
import com.mori.memorymap.designsystem.FlameMode
import com.mori.memorymap.designsystem.flameStretch
import com.mori.memorymap.designsystem.flameSway
import com.mori.memorymap.designsystem.igniteScale
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** UI20.F: reminders (472:75, 472:105) and the flame. */
class StreakRemindersTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val today = LocalDate.of(2026, 10, 9)
    private fun at(day: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 10, day, h, m).atZone(StreakZone).toInstant().toEpochMilli()

    @Test
    fun theReminderIsAtEightInTheLocalZone() {
        assertEquals(at(9, 20), nextDailyReminderAt(at(9, 12), StreakZone))
        assertEquals(at(10, 20), nextDailyReminderAt(at(9, 20), StreakZone))
        val zone = ZoneId.of("America/Los_Angeles")
        val now = LocalDateTime.of(2026, 10, 31, 20, 0).atZone(zone).toInstant().toEpochMilli()
        val afterClockChange = LocalDateTime.of(2026, 11, 1, 20, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(afterClockChange, nextDailyReminderAt(now, zone))
        assertTrue(isDailyReminderTime(at(9, 20), StreakZone))
        assertFalse(isDailyReminderTime(at(9, 19, 59), StreakZone))
    }

    @Test
    fun itRemindsOnlyWhenTodayIsOpenItIsOnAndTheDeviceAllows() {
        val on = ReminderPrefs(photoOn = true)
        val open = StreakData.Ready(mapOf(today.minusDays(1) to setOf("a")))
        val done = StreakData.Ready(mapOf(today to setOf("a")))
        assertTrue(shouldRemind(on, open, today, true))
        assertFalse("already done", shouldRemind(on, done, today, true))
        assertFalse("off", shouldRemind(ReminderPrefs(false), open, today, true))
        assertFalse("device refuses", shouldRemind(on, open, today, false))
        assertFalse("data unknown", shouldRemind(on, StreakData.Unavailable, today, true))
    }

    @Test
    fun defaultIsOnAndExplicitOldChoicesAreKept() {
        assertEquals(ReminderPrefs(false), ReminderCodec.decode("garbage"))
        assertEquals(ReminderPrefs(), ReminderCodec.decode(null))
        assertEquals(ReminderPrefs(true), ReminderCodec.decode("true\nMorning\n"))
        assertEquals(ReminderPrefs(false), ReminderCodec.decode("false\nEvening\n"))
        val chosen = ReminderPrefs(false)
        assertEquals(chosen, ReminderCodec.decode(ReminderCodec.encode(chosen)))
    }

    @Test
    fun choicesPersist() {
        val file = File(folder.root, "r/reminders")
        ReminderStore(file).update { it.copy(photoOn = false) }
        assertEquals(ReminderPrefs(false), ReminderStore(file).read())
    }

    @Test
    fun aRunningStreakIsToldThereIsTime() {
        assertEquals(R.string.reminder_push_running, reminderTitle(StreakPhase.AtRisk))
        assertEquals(R.string.reminder_push_start, reminderTitle(StreakPhase.Ended))
    }

    @Test
    fun aSavedCaptureCountsOnlyTheSameDay() {
        val store = StreakDayStore(File(folder.root, "photo.log")).also { it.load() }
        store.recordCapture("late", at(9, 23, 59), at(10, 0, 1))
        assertEquals(emptyMap<LocalDate, Set<String>>(), (store.data as StreakData.Ready).days)
        store.recordCapture("ok", at(9, 8), at(9, 9))
        assertEquals(setOf("ok"), (store.data as StreakData.Ready).days[today])
    }

    @Test
    fun theWordsFollowTheFrames() {
        fun copy(phase: StreakPhase, count: Int) = streakHomeCopy(PhotoStreakSummary(phase, count, count, 0, streakGoal(count), emptyList()))
        assertEquals(R.string.streak_head_1, copy(StreakPhase.Completed, 1).headline)
        assertEquals(R.string.streak_head_active, copy(StreakPhase.Completed, 4).headline)
        assertEquals(7, copy(StreakPhase.Completed, 5).noteArg)
        assertEquals(R.string.streak_action_details, copy(StreakPhase.Completed, 7).primary)
        assertEquals(StreakHomeAction.Capture, copy(StreakPhase.AtRisk, 5).action)
        assertEquals(StreakHomeAction.Recovery, copy(StreakPhase.Missed, 0).action)
        assertEquals(R.string.streak_note_next, copy(StreakPhase.Completed, 400).note)
        assertEquals(730, copy(StreakPhase.Completed, 400).noteArg)
        assertEquals(R.string.streak_note_reached, copy(StreakPhase.Completed, 730).note)
    }

    @Test
    fun theFlameBurnsByState() {
        assertEquals(FlameMode.Out, flameMode(StreakPhase.Empty, 0))
        assertEquals(FlameMode.Low, flameMode(StreakPhase.AtRisk, 5))
        assertEquals(FlameMode.Lit, flameMode(StreakPhase.Completed, 5))
        assertEquals(FlameMode.Blazing, flameMode(StreakPhase.Completed, 7))
        assertEquals(FlameMode.Out, flameMode(StreakPhase.Ended, 0))
    }

    /** Owner 2026-11-11: each milestone brings its own flame colour, and the second year on shimmer from a new hue. */
    @Test
    fun everyMilestoneHasItsOwnFlame() {
        val tiers = listOf(0, 3, 7, 30, 100, 365, 730).map { com.mori.memorymap.designsystem.FlameTier.of(it) }
        assertEquals("seven different tiers", 7, tiers.toSet().size)
        assertEquals(com.mori.memorymap.designsystem.FlameTier.Violet, com.mori.memorymap.designsystem.FlameTier.of(99))
        val year2 = com.mori.memorymap.designsystem.flamePalette(730)
        val year3 = com.mori.memorymap.designsystem.flamePalette(1095)
        assertTrue("a new hue each year", year2.hueOffset != year3.hueOffset)
        assertTrue("it shimmers", year2.at(0f).body != year2.at(2f).body)
        assertEquals("a plain flame never changes", com.mori.memorymap.designsystem.flamePalette(7), com.mori.memorymap.designsystem.flamePalette(7).at(5f))
    }

    @Test
    fun theCelebrationComesOnceOnAMilestoneDay() {
        val today = LocalDate.of(2026, 10, 9)
        val seven = StreakData.Ready((0L..6L).associate { today.minusDays(it) to setOf("m") })
        assertTrue(shouldCelebrate(seven, today))
        assertFalse("already celebrated", shouldCelebrate(seven.copy(lit = mapOf(FlameSurface.Celebration to today)), today))
        assertFalse("not a milestone", shouldCelebrate(StreakData.Ready((0L..5L).associate { today.minusDays(it) to setOf("m") }), today))
        assertFalse("today not done yet", shouldCelebrate(StreakData.Ready((1L..7L).associate { today.minusDays(it) to setOf("m") }), today))
    }

    @Test
    fun confettiFliesOutFallsAndFades() {
        val start = confettiAt(5, 0f, 1000f, 2000f, 500f, 600f)!!
        assertEquals(500f, start.x, 0.01f)
        val later = confettiAt(5, 2f, 1000f, 2000f, 500f, 600f)!!
        assertTrue("gravity pulls it down", later.y > confettiAt(5, 1f, 1000f, 2000f, 500f, 600f)!!.y)
        assertTrue(confettiAt(5, 3.1f, 1000f, 2000f, 500f, 600f)!!.alpha < 0.2f)
        assertNull(confettiAt(5, 4f, 1000f, 2000f, 500f, 600f))
    }

    @Test
    fun theLightingOvershootsThenSettles() {
        assertEquals(0f, igniteScale(0f), 0f)
        assertEquals("nothing while the spark rises", 0f, igniteScale(0.1f), 0f)
        assertEquals("past full size at the top", 1.22f, igniteScale(0.6f), 0.001f)
        assertEquals(1f, igniteScale(1f), 0.001f)
        assertEquals("never beyond the end", 1f, igniteScale(2f), 0.001f)
    }

    @Test
    fun theFlickerStaysInItsRange() {
        var t = 0f
        repeat(2_000) {
            assertTrue(flameSway(t, 1.3f) in -1.01f..1.01f)
            assertTrue(flameStretch(t, 1.3f) in 0.89f..1.11f)
            t += 0.033f
        }
    }
}
