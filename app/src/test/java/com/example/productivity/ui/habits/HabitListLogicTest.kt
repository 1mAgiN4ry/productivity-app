package com.example.productivity.ui.habits

import com.example.productivity.data.habits.Schedule
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class HabitListLogicTest {

    @Test
    fun draggingVisibleHabitsLeavesHiddenOnesInTheirSlots() {
        // 2 and 4 are hidden; 1, 3, 5 are shown and 5 is dragged to the top.
        assertEquals(listOf(5L, 2L, 1L, 4L, 3L), mergeOrder(listOf(1L, 2L, 3L, 4L, 5L), listOf(5L, 1L, 3L)))
    }

    @Test
    fun withNothingHiddenTheShownOrderIsTheOrder() {
        assertEquals(listOf(3L, 1L, 2L), mergeOrder(listOf(1L, 2L, 3L), listOf(3L, 1L, 2L)))
    }

    @Test
    fun anUnchangedDragChangesNothing() {
        assertEquals(listOf(1L, 2L, 3L), mergeOrder(listOf(1L, 2L, 3L), listOf(1L, 3L)))
    }

    @Test
    fun schedulesReadNaturally() {
        val uk = Locale.UK
        assertEquals("Daily", describe(Schedule.Daily, uk))
        assertEquals("Weekdays", describe(Schedule.OnDays(setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY)), uk))
        assertEquals("Weekends", describe(Schedule.OnDays(setOf(SATURDAY, SUNDAY)), uk))
        assertEquals("Mon, Wed, Fri", describe(Schedule.OnDays(setOf(FRIDAY, MONDAY, WEDNESDAY)), uk))
        assertEquals("Weekly", describe(Schedule.Weekly, uk))
        assertEquals("3× a week", describe(Schedule.PerWeek(3), uk))
        assertEquals("Weekly · Sat", describe(Schedule.PerWeek(1, setOf(SATURDAY)), uk))
        assertEquals("3× a week · Mon, Wed, Fri", describe(Schedule.PerWeek(3, setOf(FRIDAY, MONDAY, WEDNESDAY)), uk))
    }

    @Test
    fun chosenDaysFollowTheLocalesWeek() {
        // Sunday comes first in the US, last in the UK.
        assertEquals("Sun, Mon", describe(Schedule.OnDays(setOf(MONDAY, SUNDAY)), Locale.US))
        assertEquals("Mon, Sun", describe(Schedule.OnDays(setOf(MONDAY, SUNDAY)), Locale.UK))
    }

    @Test
    fun chosenDaysFollowTheWeekStartFromSettings() {
        assertEquals("Sun, Mon", describe(Schedule.OnDays(setOf(MONDAY, SUNDAY)), Locale.UK, firstDay = SUNDAY))
    }
}
