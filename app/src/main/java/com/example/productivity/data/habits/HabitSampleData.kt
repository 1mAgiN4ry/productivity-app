package com.example.productivity.data.habits

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Example habits with some history, relative to today, so the list, a habit's calendar and its
 * stats have something to show. Loaded once into debug builds (see ProductivityApp).
 */
object HabitSampleData {

    /** Plain daily habits. */
    suspend fun load(repo: HabitRepository, today: LocalDate = LocalDate.now()) {
        // Done every day this past week but not yet today: the streak is still alive.
        val stretch = repo.createHabit("Stretch for 10 minutes")
        repo.tickDaysAgo(stretch, today, 1L..6L)

        // Patchy over two months, with an older run longer than the current one.
        val read = repo.createHabit("Read 20 pages")
        repo.tickDaysAgo(read, today, listOf(0L, 1L, 2L, 5L, 9L, 12L, 13L, 14L, 15L, 16L, 17L, 18L, 25L, 33L, 40L, 41L, 52L))

        // Brand new: nothing yet.
        repo.createHabit("Drink a glass of water")
    }

    /** Checkpoints and schedules: added separately so older debug installs get them too. */
    suspend fun loadSchedules(repo: HabitRepository, today: LocalDate = LocalDate.now()) {
        // Three checkpoints, any two count. Today: brushed this morning only.
        val teeth = repo.createHabit("Teeth")
        val morning = repo.checkpoints(teeth).single().id
        repo.renameCheckpoint(morning, "Morning brush")
        val evening = repo.addCheckpoint(teeth, "Evening brush")
        val floss = repo.addCheckpoint(teeth, "Floss")
        repo.setMinimum(teeth, 2)
        for (n in 1L..12L) {
            val day = today.minusDays(n)
            repo.setTick(morning, day, true)
            if (n != 4L) repo.setTick(evening, day, true)
            if (n % 3 == 0L) repo.setTick(floss, day, true)
        }
        repo.setTick(morning, today, true)

        // Weekly, done on varying days.
        val vacuum = repo.createHabit("Vacuum", Schedule.Weekly)
        repo.tickDaysAgo(vacuum, today, listOf(3L, 9L, 17L, 22L, 30L))

        // Three times a week.
        val gym = repo.createHabit("Gym", Schedule.PerWeek(3))
        repo.tickDaysAgo(gym, today, listOf(1L, 3L, 6L, 8L, 10L, 13L, 16L))

        // Weekdays only.
        val inbox = repo.createHabit("Clear work inbox", Schedule.OnDays(DayOfWeek.entries.take(5).toSet()))
        repo.tickDaysAgo(inbox, today, (1L..14L).filter { today.minusDays(it).dayOfWeek.value <= 5 })
    }

    /** Ticks a plain habit's only checkpoint on each of [daysAgo]. */
    private suspend fun HabitRepository.tickDaysAgo(habitId: Long, today: LocalDate, daysAgo: Iterable<Long>) {
        val checkpoint = checkpoints(habitId).single().id
        for (n in daysAgo) setTick(checkpoint, today.minusDays(n), true)
    }
}
