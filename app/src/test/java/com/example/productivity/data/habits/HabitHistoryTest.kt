package com.example.productivity.data.habits

import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitHistoryTest {

    // A Saturday; weeks run Monday to Sunday, so this week began on Mon 7 Dec.
    private val today = LocalDate.of(2026, 12, 12)
    private val beginning = HabitRepository.BEGINNING

    private fun daysAgo(n: Long) = today.minusDays(n)

    private fun checkpoint(id: Long, addedOn: LocalDate = beginning, removedOn: LocalDate? = null) =
        HabitCheckpoint(id = id, habitId = 1, title = "c$id", position = id.toInt(), addedOn = addedOn, removedOn = removedOn)

    private fun setup(schedule: Schedule, minimum: Int = 1, startsOn: LocalDate = beginning) =
        HabitSetup.of(1, startsOn, schedule, minimum)

    private fun history(
        setups: List<HabitSetup> = listOf(setup(Schedule.Daily)),
        checkpoints: List<HabitCheckpoint> = listOf(checkpoint(1)),
        ticks: Map<Long, List<Long>> = emptyMap(), // checkpoint id -> days ago
        firstDayOfWeek: DayOfWeek = MONDAY,
    ) = HabitHistory(
        setups,
        checkpoints,
        ticks.flatMap { (id, days) -> days.map { HabitCheck(id, daysAgo(it)) } },
        firstDayOfWeek,
    )

    // Plain daily habits behave as before.

    @Test
    fun `a daily streak counts back from today`() =
        assertEquals(3, history(ticks = mapOf(1L to listOf(0, 1, 2))).currentStreak(today))

    @Test
    fun `an unticked today keeps yesterday's streak alive`() =
        assertEquals(2, history(ticks = mapOf(1L to listOf(1, 2))).currentStreak(today))

    @Test
    fun `a missed day breaks the streak and the best one is remembered`() {
        val h = history(ticks = mapOf(1L to listOf(0, 2, 3, 4, 5)))
        assertEquals(1, h.currentStreak(today))
        assertEquals(4, h.bestStreak(today))
    }

    @Test
    fun `future ticks count for nothing`() {
        val h = history(ticks = mapOf(1L to listOf(0, -1, -2)))
        assertEquals(HabitStats(StreakUnit.Days, 1, 1, 1, 30, 1), h.stats(today))
    }

    // Checkpoints and the minimum.

    @Test
    fun `a day is done once it reaches the minimum, and partial before that`() {
        val h = history(
            setups = listOf(setup(Schedule.Daily, minimum = 2)),
            checkpoints = listOf(checkpoint(1), checkpoint(2), checkpoint(3)),
            ticks = mapOf(1L to listOf(0, 1), 2L to listOf(1), 3L to listOf(2)),
        )
        assertEquals(DayState.Partial, h.dayState(today))
        assertEquals(DayState.Done, h.dayState(daysAgo(1)))
        assertEquals(DayState.Partial, h.dayState(daysAgo(2)))
        assertEquals(DayState.None, h.dayState(daysAgo(3)))
        assertEquals(1, h.currentStreak(today)) // Yesterday; today is still in progress.
    }

    @Test
    fun `a minimum above the checkpoints a day had is capped`() {
        val h = history(setups = listOf(setup(Schedule.Daily, minimum = 5)), ticks = mapOf(1L to listOf(0)))
        assertTrue(h.isDone(today))
    }

    @Test
    fun `a checkpoint added later doesn't spoil the days before it`() {
        // Brushing alone was enough until floss was added three days ago with a minimum of two.
        val h = history(
            setups = listOf(setup(Schedule.Daily, minimum = 1), setup(Schedule.Daily, minimum = 2, startsOn = daysAgo(3))),
            checkpoints = listOf(checkpoint(1), checkpoint(2, addedOn = daysAgo(3))),
            ticks = mapOf(1L to listOf(1, 2, 3, 4, 5), 2L to listOf(1, 2, 3)),
        )
        assertEquals(listOf(1L), h.checkpointsOn(daysAgo(4)).map { it.id })
        assertEquals(5, h.currentStreak(today))
    }

    @Test
    fun `a removed checkpoint stops counting from the day it went`() {
        val h = history(
            setups = listOf(setup(Schedule.Daily, minimum = 2)),
            checkpoints = listOf(checkpoint(1), checkpoint(2, removedOn = daysAgo(1))),
            ticks = mapOf(1L to listOf(0, 1, 2), 2L to listOf(2)),
        )
        assertFalse(h.isDone(daysAgo(3)))
        assertTrue(h.isDone(daysAgo(2))) // Both, when it had both.
        assertTrue(h.isDone(daysAgo(1))) // Only one left, so one is enough.
    }

    // Chosen days.

    @Test
    fun `days off the schedule neither count nor break a streak`() {
        // Weekdays only. Today is Saturday; Mon 7 to Fri 11 done, then the week before's Fri 4.
        val h = history(
            setups = listOf(setup(Schedule.OnDays(DayOfWeek.entries.take(5).toSet()))),
            ticks = mapOf(1L to listOf(1, 2, 3, 4, 5, 8)),
        )
        assertEquals(6, h.currentStreak(today))
        assertFalse(h.isDueToday(today))
    }

    @Test
    fun `last 30 days counts only scheduled days`() {
        val h = history(setups = listOf(setup(Schedule.OnDays(setOf(MONDAY)))), ticks = mapOf(1L to listOf(5)))
        val stats = h.stats(today)
        assertEquals(1, stats.recentDone)
        assertEquals(4, stats.recentDue) // Mondays in the 30 days to Sat 12 Dec: 16, 23, 30 Nov and 7 Dec.
    }

    // Weekly targets.

    @Test
    fun `a weekly habit's streak counts weeks, and this week doesn't break it yet`() {
        // Done in each of the last three weeks, not yet this week.
        val h = history(setups = listOf(setup(Schedule.Weekly)), ticks = mapOf(1L to listOf(7, 14, 21)))
        assertEquals(3, h.currentStreak(today))
        assertTrue(h.isDueToday(today))
        assertEquals(StreakUnit.Weeks, h.stats(today).unit)
    }

    @Test
    fun `once this week's target is met the habit isn't due, unless ticked today`() {
        val doneMonday = history(setups = listOf(setup(Schedule.Weekly)), ticks = mapOf(1L to listOf(5)))
        assertFalse(doneMonday.isDueToday(today))
        val doneToday = history(setups = listOf(setup(Schedule.Weekly)), ticks = mapOf(1L to listOf(0)))
        assertTrue(doneToday.isDueToday(today))
    }

    @Test
    fun `n times a week needs n done days in the week`() {
        val h = history(
            setups = listOf(setup(Schedule.PerWeek(3))),
            ticks = mapOf(1L to listOf(1, 3, 5, /* last week: */ 8, 10)),
        )
        assertEquals(3, h.doneDaysInWeek(h.weekStart(today), today))
        assertTrue(h.isWeekMet(h.weekStart(today), today))
        assertEquals(1, h.currentStreak(today)) // Last week had only two.
    }

    @Test
    fun `weeks follow the locale's first day`() {
        val sundayFirst = history(setups = listOf(setup(Schedule.Weekly)), ticks = mapOf(1L to listOf(6)), firstDayOfWeek = DayOfWeek.SUNDAY)
        // Sun 6 Dec starts the week of Sat 12 Dec when weeks start on Sunday, but not on Monday.
        assertFalse(sundayFirst.isDueToday(today))
        val mondayFirst = history(setups = listOf(setup(Schedule.Weekly)), ticks = mapOf(1L to listOf(6)))
        assertTrue(mondayFirst.isDueToday(today))
    }

    @Test
    fun `switching between daily and weekly starts the streak afresh`() {
        // Daily for weeks, weekly since this Monday.
        val h = history(
            setups = listOf(setup(Schedule.Daily), setup(Schedule.Weekly, startsOn = daysAgo(5))),
            ticks = mapOf(1L to (0L..30L).toList()),
        )
        assertEquals(1, h.currentStreak(today))
        assertEquals(1, h.bestStreak(today))
    }

    @Test
    fun `total counts every done day ever`() {
        val h = history(ticks = mapOf(1L to listOf(0, 100, 400)))
        assertEquals(3, h.stats(today).totalDays)
    }
}
