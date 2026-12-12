package com.example.productivity.data.habits

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** How often a habit is due. */
sealed interface Schedule {
    /** Due on these days of the week. Every day is "daily". */
    data class OnDays(val days: Set<DayOfWeek>) : Schedule {
        init {
            require(days.isNotEmpty()) { "A habit needs at least one day" }
        }
    }

    /** Due on [times] days a week, any days. Once is "weekly". */
    data class PerWeek(val times: Int) : Schedule {
        init {
            require(times in 1..7) { "Between 1 and 7 times a week" }
        }
    }

    val unit: StreakUnit
        get() = when (this) {
            is OnDays -> StreakUnit.Days
            is PerWeek -> StreakUnit.Weeks
        }

    companion object {
        val Daily = OnDays(DayOfWeek.entries.toSet())
        val Weekly = PerWeek(1)
    }
}

/** What a streak counts: due days, or weeks that met their target. */
enum class StreakUnit { Days, Weeks }

/** How far a day got: no ticks, some but under the minimum, or done. */
enum class DayState { None, Partial, Done }

/** The numbers on a habit's page, in the unit of its current schedule. */
data class HabitStats(
    val unit: StreakUnit,
    val currentStreak: Int,
    val bestStreak: Int,
    /** Due days done in the last 30 days, or weeks met in the last 4 (both including now). */
    val recentDone: Int,
    val recentDue: Int,
    /** Days ever done (that reached the minimum). */
    val totalDays: Int,
)

/**
 * One habit's rules applied to its ticks. Each day is judged by the setup and checkpoints it had
 * then: a day is done once it reaches the minimum number of its checkpoints. A daily-style habit
 * is due on its chosen days; a weekly-style one needs enough done days in the week.
 *
 * Streaks count in the current schedule's unit and don't break for what's still in progress
 * (today, or this week). Switching between day- and week-based schedules starts afresh.
 */
class HabitHistory(
    setups: List<HabitSetup>,
    checkpoints: List<HabitCheckpoint>,
    checks: List<HabitCheck>,
    /** From the locale; weeks run from this day. */
    val firstDayOfWeek: DayOfWeek,
) {
    private val setups = setups.sortedBy { it.startsOn }.also { require(it.isNotEmpty()) { "A habit needs a setup" } }

    /** Every checkpoint ever, in display order. */
    val checkpoints: List<HabitCheckpoint> = checkpoints.sortedWith(compareBy({ it.position }, { it.id }))

    private val ticks: Map<LocalDate, Set<Long>> =
        checks.groupBy({ it.date }, { it.checkpointId }).mapValues { it.value.toSet() }

    /** The first ticked day; nothing earlier needs judging. */
    private val earliest: LocalDate? = ticks.keys.minOrNull()

    /** Whether anything was ticked before [date]; if so, changes made then apply from [date] on. */
    fun hasTicksBefore(date: LocalDate): Boolean = earliest != null && earliest.isBefore(date)

    fun setupOn(date: LocalDate): HabitSetup = setups.lastOrNull { !it.startsOn.isAfter(date) } ?: setups.first()

    fun checkpointsOn(date: LocalDate): List<HabitCheckpoint> = checkpoints.filter { it.activeOn(date) }

    /** Ids of the checkpoints ticked on [date]. */
    fun ticksOn(date: LocalDate): Set<Long> = ticks[date].orEmpty()

    /** The setup's minimum, kept within the checkpoints the day has. */
    fun minimumOn(date: LocalDate): Int = setupOn(date).minimum.coerceIn(1, maxOf(1, checkpointsOn(date).size))

    fun dayState(date: LocalDate): DayState {
        val active = checkpointsOn(date)
        val ticked = ticksOn(date)
        val count = active.count { it.id in ticked }
        return when {
            count == 0 -> DayState.None
            count >= minimumOn(date) -> DayState.Done
            else -> DayState.Partial
        }
    }

    fun isDone(date: LocalDate): Boolean = dayState(date) == DayState.Done

    /** For day-based schedules: whether [date] is one of the chosen days. Any day can count towards a weekly target. */
    fun isScheduled(date: LocalDate): Boolean = when (val schedule = setupOn(date).schedule) {
        is Schedule.OnDays -> date.dayOfWeek in schedule.days
        is Schedule.PerWeek -> true
    }

    fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))

    /** The week's setup: the one in force at its end, or today for the week in progress. */
    private fun weekSetup(weekStart: LocalDate, today: LocalDate): HabitSetup = setupOn(minOf(weekStart.plusDays(6), today))

    /** Done days in the week starting [weekStart], up to [today]. */
    fun doneDaysInWeek(weekStart: LocalDate, today: LocalDate): Int =
        (0L..6L).map(weekStart::plusDays).filter { !it.isAfter(today) }.count(::isDone)

    /** The week's target, or null if that week was under a day-based schedule. */
    fun weekTarget(weekStart: LocalDate, today: LocalDate): Int? =
        (weekSetup(weekStart, today).schedule as? Schedule.PerWeek)?.times

    fun isWeekMet(weekStart: LocalDate, today: LocalDate): Boolean {
        val target = weekTarget(weekStart, today) ?: return false
        return doneDaysInWeek(weekStart, today) >= target
    }

    /** Whether the habit still wants doing today (or was already ticked today, so it stays in view). */
    fun isDueToday(today: LocalDate): Boolean {
        if (ticksOn(today).isNotEmpty()) return true
        return when (setupOn(today).schedule) {
            is Schedule.OnDays -> isScheduled(today)
            is Schedule.PerWeek -> !isWeekMet(weekStart(today), today)
        }
    }

    fun currentStreak(today: LocalDate): Int = when (setupOn(today).schedule.unit) {
        StreakUnit.Days -> {
            var count = 0
            var day = today
            while (earliest != null && !day.isBefore(earliest) && setupOn(day).schedule.unit == StreakUnit.Days) {
                if (isScheduled(day)) {
                    if (isDone(day)) count++ else if (day != today) break
                }
                day = day.minusDays(1)
            }
            count
        }
        StreakUnit.Weeks -> {
            var count = 0
            val thisWeek = weekStart(today)
            var week = thisWeek
            while (earliest != null && !week.plusDays(6).isBefore(earliest) && weekTarget(week, today) != null) {
                if (isWeekMet(week, today)) count++ else if (week != thisWeek) break
                week = week.minusWeeks(1)
            }
            count
        }
    }

    fun bestStreak(today: LocalDate): Int {
        val first = earliest ?: return 0
        var best = 0
        var run = 0
        when (setupOn(today).schedule.unit) {
            StreakUnit.Days -> {
                var day = first
                while (!day.isAfter(today)) {
                    when {
                        setupOn(day).schedule.unit != StreakUnit.Days -> run = 0
                        !isScheduled(day) -> Unit
                        isDone(day) -> best = maxOf(best, ++run)
                        day != today -> run = 0
                    }
                    day = day.plusDays(1)
                }
            }
            StreakUnit.Weeks -> {
                val thisWeek = weekStart(today)
                var week = weekStart(first)
                while (!week.isAfter(thisWeek)) {
                    when {
                        weekTarget(week, today) == null -> run = 0
                        isWeekMet(week, today) -> best = maxOf(best, ++run)
                        week != thisWeek -> run = 0
                    }
                    week = week.plusWeeks(1)
                }
            }
        }
        return best
    }

    fun stats(today: LocalDate): HabitStats {
        val unit = setupOn(today).schedule.unit
        val (recentDone, recentDue) = when (unit) {
            StreakUnit.Days -> {
                val due = (0L..29L).map(today::minusDays)
                    .filter { setupOn(it).schedule.unit == StreakUnit.Days && isScheduled(it) }
                due.count(::isDone) to due.size
            }
            StreakUnit.Weeks -> {
                val weeks = (0L..3L).map { weekStart(today).minusWeeks(it) }
                weeks.count { isWeekMet(it, today) } to weeks.size
            }
        }
        return HabitStats(
            unit = unit,
            currentStreak = currentStreak(today),
            bestStreak = bestStreak(today),
            recentDone = recentDone,
            recentDue = recentDue,
            totalDays = ticks.keys.count { !it.isAfter(today) && isDone(it) },
        )
    }
}
