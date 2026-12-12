package com.example.productivity.data.habits

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class StreakTest {

    private val today = LocalDate.of(2026, 12, 12)
    private fun daysAgo(vararg n: Long) = n.map { today.minusDays(it) }.toSet()

    @Test
    fun `no checks is no streak`() = assertEquals(0, streak(emptySet(), today))

    @Test
    fun `counts consecutive days ending today`() = assertEquals(3, streak(daysAgo(0, 1, 2), today))

    @Test
    fun `an unticked today keeps yesterday's streak alive`() = assertEquals(2, streak(daysAgo(1, 2), today))

    @Test
    fun `a missed day breaks the streak`() = assertEquals(1, streak(daysAgo(0, 2, 3), today))

    @Test
    fun `missing both today and yesterday is no streak`() = assertEquals(0, streak(daysAgo(2, 3), today))

    @Test
    fun `future checks don't count`() = assertEquals(1, streak(daysAgo(0, -1), today))
}
