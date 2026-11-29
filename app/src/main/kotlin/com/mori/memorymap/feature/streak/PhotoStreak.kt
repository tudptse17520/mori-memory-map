package com.mori.memorymap.feature.streak

import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Figma: "Ngày chốt lúc 00:00, giờ Việt Nam". Fixed, so travelling or changing the phone's zone never moves a day. */
val StreakZone: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

/** Milestones of the design (470:5195…470:5291), in order. A streak has no end: after these, every full year is one. */
val StreakMilestones = listOf(3, 7, 30, 100, 365)

private const val STREAK_YEAR_DAYS = 365

/** The day [millis] falls on under the streak's own clock. */
fun streakDay(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(StreakZone).toLocalDate()

/** A capture counts only when it is saved on the day it was taken (Figma: "trong cùng ngày"). */
fun qualifies(capturedAtMillis: Long, savedAtMillis: Long): Boolean = streakDay(capturedAtMillis) == streakDay(savedAtMillis)

/** Where today stands. The names follow the Figma frames (447:3849, 448:4035, 448:4086, 448:4129). */
enum class StreakPhase { Empty, Completed, AtRisk, Missed, Ended }

/** Consecutive counted days. */
@Immutable
data class StreakRun(val start: LocalDate, val end: LocalDate) {
    val days: Int get() = ChronoUnit.DAYS.between(start, end).toInt() + 1
    operator fun contains(day: LocalDate): Boolean = !day.isBefore(start) && !day.isAfter(end)
}

@Immutable
data class Milestone(val days: Int, val reachedOn: LocalDate)

@Immutable
data class PhotoStreakSummary(
    val phase: StreakPhase,
    /** The running count: 0 once the run has ended. */
    val current: Int,
    val best: Int,
    /** Length of the run that ended, while [phase] is [StreakPhase.Missed] or [StreakPhase.Ended]. */
    val previous: Int,
    /** The next goal the progress bar counts towards. */
    val goal: Int,
    val runs: List<StreakRun>,
) {
    val completedToday: Boolean get() = phase == StreakPhase.Completed
}

/** Runs of consecutive days, newest first. */
fun streakRuns(days: Collection<LocalDate>): List<StreakRun> {
    val ordered = days.toSortedSet().toList()
    if (ordered.isEmpty()) return emptyList()
    val runs = mutableListOf<StreakRun>()
    var start = ordered.first()
    var end = start
    for (day in ordered.drop(1)) {
        if (day == end.plusDays(1)) end = day
        else {
            runs += StreakRun(start, end)
            start = day
            end = day
        }
    }
    runs += StreakRun(start, end)
    return runs.reversed()
}

/**
 * The goal shown for a count: 7 until it is reached (the design shows "1 / 7" from the first day), then the next
 * milestone. A count sitting exactly on a milestone keeps it ("7 / 7", "30 / 30").
 */
fun streakGoal(count: Int): Int = StreakMilestones.drop(1).firstOrNull { count <= it } ?: if (isMilestone(count)) count else nextMilestone(count)

/** The nearest milestone still ahead of [count]; there always is one. */
fun nextMilestone(count: Int): Int = StreakMilestones.firstOrNull { it > count } ?: ((count / STREAK_YEAR_DAYS + 1) * STREAK_YEAR_DAYS)

/** Whether [count] is exactly a milestone. */
fun isMilestone(count: Int): Boolean = count in StreakMilestones || (count > 0 && count % STREAK_YEAR_DAYS == 0)

/** Milestones reached in [run], in order, however long it has grown. */
fun milestonesOf(run: StreakRun): List<Milestone> =
    generateSequence(StreakMilestones.first(), ::nextMilestone).takeWhile { it <= run.days }
        .map { Milestone(it, run.start.plusDays(it - 1L)) }.toList()

/** The milestones still ahead of a best run of [best] days: the design's own, or the next full year past them. */
fun upcomingMilestones(best: Int): List<Int> = StreakMilestones.filter { it > best }.ifEmpty { listOf(nextMilestone(best)) }

/** Pure: what a list of counted [days] means on [today]. A future day (a wrong clock) is ignored. */
fun photoStreakSummary(days: Collection<LocalDate>, today: LocalDate): PhotoStreakSummary {
    val runs = streakRuns(days.filter { !it.isAfter(today) })
    val latest = runs.firstOrNull()
    val best = runs.maxOfOrNull { it.days } ?: 0
    val phase = when {
        latest == null -> StreakPhase.Empty
        latest.end == today -> StreakPhase.Completed
        latest.end == today.minusDays(1) -> StreakPhase.AtRisk
        latest.end == today.minusDays(2) -> StreakPhase.Missed
        else -> StreakPhase.Ended
    }
    val current = if (phase == StreakPhase.Completed || phase == StreakPhase.AtRisk) latest!!.days else 0
    val previous = if (phase == StreakPhase.Missed || phase == StreakPhase.Ended) latest!!.days else 0
    return PhotoStreakSummary(phase, current, best, previous, streakGoal(current), runs)
}

/** How one calendar day reads (466:4132): "✓ Hoàn thành", "– Bỏ lỡ", "· chưa tới"; a border marks a milestone. */
enum class StreakDayKind { Completed, Missed, Upcoming, Blank }

@Immutable
data class StreakCalendarDay(val date: LocalDate, val kind: StreakDayKind, val milestone: Boolean, val today: Boolean)

/**
 * The month's days. Only the days after a run's end and before the following run, or before today, are "missed", and
 * nothing before the first counted day ever is: a user who had not started has not missed anything.
 */
fun streakCalendar(month: YearMonth, days: Collection<LocalDate>, today: LocalDate): List<StreakCalendarDay> {
    val counted = days.toSet()
    val first = counted.minOrNull()
    val milestoneDays = streakRuns(counted).flatMap(::milestonesOf).mapTo(HashSet()) { it.reachedOn }
    return (1..month.lengthOfMonth()).map { number ->
        val date = month.atDay(number)
        val kind = when {
            date in counted -> StreakDayKind.Completed
            date.isAfter(today) || date == today -> StreakDayKind.Upcoming
            first != null && date.isAfter(first) -> StreakDayKind.Missed
            else -> StreakDayKind.Blank
        }
        StreakCalendarDay(date, kind, date in milestoneDays, date == today)
    }
}

/**
 * The last [count] days ending today, oldest first: true where the day was counted. Drawn as the row of flames that
 * light up one after another.
 */
fun recentFlames(days: Collection<LocalDate>, today: LocalDate, count: Int = 7): List<Boolean> {
    val counted = days.toSet()
    return (count - 1 downTo 0).map { today.minusDays(it.toLong()) in counted }
}

internal data class StreakFlameDay(val date: LocalDate, val lit: Boolean)

/** Short runs begin in the first slot. Longer runs show their latest seven days. */
internal fun streakFlameDays(run: StreakRun?, today: LocalDate): List<StreakFlameDay> {
    val start = run?.let { maxOf(it.start, it.end.minusDays(6)) } ?: today
    return (0L..6L).map { offset ->
        val date = start.plusDays(offset)
        StreakFlameDay(date, run != null && date in run)
    }
}
/** One page below the streak home, kept as a stable text value so the open pages survive process death. */
sealed interface StreakPage {
    data object Rules : StreakPage
    data object NotCounted : StreakPage
    data object Reminders : StreakPage
    data object Recovery : StreakPage
    data object Calendar : StreakPage
    data object History : StreakPage
    data object Memories : StreakPage
    data object Milestones : StreakPage
    data object ReminderSettings : StreakPage
    data object ReminderTime : StreakPage
    data object NotificationDenied : StreakPage
    data object NotificationsQuiet : StreakPage
    data class Day(val date: LocalDate) : StreakPage
    data class Reached(val days: Int) : StreakPage

    /** The route's argument for this page. */
    fun encode(): String = when (this) {
        Rules -> "rules"
        NotCounted -> "not-counted"
        Reminders -> "reminders"
        Recovery -> "recovery"
        Calendar -> "calendar"
        History -> "history"
        Memories -> "memories"
        Milestones -> "milestones"
        ReminderSettings -> "reminder-settings"
        ReminderTime -> "reminder-time"
        NotificationDenied -> "notification-denied"
        NotificationsQuiet -> "notifications-quiet"
        is Day -> "day:$date"
        is Reached -> "reached:$days"
    }

    companion object {
        /** Null for anything this build does not know (a saved stack from another version). */
        fun decode(text: String?): StreakPage? = when {
            text == null -> null
            text == "rules" -> Rules
            text == "not-counted" -> NotCounted
            text == "reminders" -> Reminders
            text == "recovery" -> Recovery
            text == "calendar" -> Calendar
            text == "history" -> History
            text == "memories" -> Memories
            text == "milestones" -> Milestones
            text == "reminder-settings" -> ReminderSettings
            text == "reminder-time" -> ReminderTime
            text == "notification-denied" -> NotificationDenied
            text == "notifications-quiet" -> NotificationsQuiet
            text.startsWith("day:") -> runCatching { Day(LocalDate.parse(text.removePrefix("day:"))) }.getOrNull()
            text.startsWith("reached:") -> text.removePrefix("reached:").toIntOrNull()?.takeIf(::isMilestone)?.let(::Reached)
            else -> null
        }
    }
}

/** The id a recovered day carries in a streak log (owner 2026-11-16: a missed day can be restored). */
const val RECOVERED_MARK = "#recovered"

/**
 * Streak recovery (owner 2026-11-16): each milestone reached (3, 7, 30, 100, 365, then each year) earns one; each
 * restored day uses one. Yesterday can be restored, today only (24 hours), when it was missed while the day before
 * still belonged to a streak. [missedDay] is that day, or null.
 */
@Immutable
data class StreakRecovery(val earned: Int, val used: Int, val missedDay: LocalDate?) {
    val available: Int get() = (earned - used).coerceAtLeast(0)
    val canRecover: Boolean get() = missedDay != null && available > 0
}

/** Recovery for [counted] days (restored ones included), [recovered] of them restored, on [today]. Pure. */
fun streakRecovery(counted: Set<LocalDate>, recovered: Set<LocalDate>, today: LocalDate): StreakRecovery {
    val earned = streakRuns(counted).sumOf { milestonesOf(it).size }
    val yesterday = today.minusDays(1)
    val missed = yesterday.takeIf { it !in counted && today.minusDays(2) in counted }
    return StreakRecovery(earned, recovered.size, missed)
}
