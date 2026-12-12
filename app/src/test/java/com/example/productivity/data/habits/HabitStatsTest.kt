package com.example.productivity.data.habits

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class HabitStatsTest {

    private val today = LocalDate.of(2026, 12, 12)
    private fun daysAgo(vararg n: Long) = n.map { today.minusDays(it) }.toSet()

    @Test
    fun `nothing ticked is all zeros`() =
        assertEquals(HabitStats(0, 0, 0, 0), habitStats(emptySet(), today))

    @Test
    fun `best streak is the longest run, even when it's over`() =
        assertEquals(4, habitStats(daysAgo(0, 1, 10, 11, 12, 13, 20), today).bestStreak)

    @Test
    fun `last 30 days counts today and the 29 days before it`() =
        assertEquals(2, habitStats(daysAgo(0, 29, 30), today).last30Days)

    @Test
    fun `future ticks count for nothing`() =
        assertEquals(HabitStats(1, 1, 1, 1), habitStats(daysAgo(0, -1, -2), today))

    @Test
    fun `total counts every past day`() =
        assertEquals(3, habitStats(daysAgo(0, 100, 400), today).totalDays)
}
