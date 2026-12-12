package com.example.productivity.data.habits

import java.time.LocalDate

/**
 * A few habits with some history, relative to today, so the list's streaks and a habit page's
 * calendar and stats have something to show. Loaded once into debug builds (see ProductivityApp).
 */
object HabitSampleData {

    suspend fun load(repo: HabitRepository, today: LocalDate = LocalDate.now()) {
        // Done every day this past week but not yet today: the streak is still alive.
        val stretch = repo.createHabit("Stretch for 10 minutes")
        for (n in 1L..6L) repo.setDone(stretch, today.minusDays(n), true)

        // Patchy over two months, with an older run longer than the current one.
        val read = repo.createHabit("Read 20 pages")
        val readDaysAgo = listOf(0L, 1L, 2L, 5L, 9L, 12L, 13L, 14L, 15L, 16L, 17L, 18L, 25L, 33L, 40L, 41L, 52L)
        for (n in readDaysAgo) repo.setDone(read, today.minusDays(n), true)

        // Brand new: nothing yet.
        repo.createHabit("Drink a glass of water")
    }
}
