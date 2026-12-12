package com.example.productivity.data.habits

import java.time.LocalDate

/** The numbers on a habit's page. Ticks after [today] are ignored throughout. */
data class HabitStats(
    /** See [streak]. */
    val currentStreak: Int,
    /** The longest run of consecutive days ever. */
    val bestStreak: Int,
    /** Days done out of the 30 ending today (today included). */
    val last30Days: Int,
    val totalDays: Int,
)

/**
 * Days in a row a habit was done, ending today. If today isn't ticked yet the streak still
 * counts up to yesterday: it only breaks once a whole day has passed without it.
 */
fun streak(doneDates: Set<LocalDate>, today: LocalDate): Int {
    var day = if (today in doneDates) today else today.minusDays(1)
    var count = 0
    while (day in doneDates) {
        count++
        day = day.minusDays(1)
    }
    return count
}

fun habitStats(doneDates: Set<LocalDate>, today: LocalDate): HabitStats {
    val past = doneDates.filter { !it.isAfter(today) }.sorted()
    var best = 0
    var run = 0
    var previous: LocalDate? = null
    for (day in past) {
        run = if (previous != null && previous.plusDays(1) == day) run + 1 else 1
        best = maxOf(best, run)
        previous = day
    }
    val windowStart = today.minusDays(29)
    return HabitStats(
        currentStreak = streak(doneDates, today),
        bestStreak = best,
        last30Days = past.count { !it.isBefore(windowStart) },
        totalDays = past.size,
    )
}
