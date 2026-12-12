package com.example.productivity.data.habits

import androidx.room.withTransaction
import com.example.productivity.data.AppDatabase
import com.example.productivity.data.tasks.todayFlow
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow

/** A habit as the list shows it. */
data class HabitStatus(
    val habit: HabitEntity,
    val doneToday: Boolean,
    /** Consecutive days done; see [streak]. */
    val streak: Int,
)

/** Everything removed with a habit, so the deletion can be undone. */
data class DeletedHabit(val habit: HabitEntity, val checks: List<HabitCheck>)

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

class HabitRepository(
    private val db: AppDatabase,
    /** Fixed in tests. Null means the system clock in the current time zone, read afresh each time. */
    private val fixedClock: Clock? = null,
    /** Date, time and time zone change signals, so [today] can't go stale. See [todayFlow]. */
    dateChanges: Flow<Unit> = emptyFlow(),
) {
    private val dao = db.habitDao()

    private val clock: Clock get() = fixedClock ?: Clock.systemDefaultZone()

    val today: Flow<LocalDate> = todayFlow({ ZonedDateTime.now(clock) }, dateChanges)

    /** Every habit, oldest first, with today's tick and its streak. */
    val habits: Flow<List<HabitStatus>> =
        combine(dao.observeHabits(), dao.observeChecks(), today) { habits, checks, today ->
            val datesByHabit = checks.groupBy({ it.habitId }, { it.date }).mapValues { it.value.toSet() }
            habits.sortedWith(compareBy({ it.createdAt }, { it.id })).map { habit ->
                val dates = datesByHabit[habit.id].orEmpty()
                HabitStatus(habit, doneToday = today in dates, streak = streak(dates, today))
            }
        }

    suspend fun createHabit(title: String): Long {
        val trimmed = title.trim()
        require(trimmed.isNotEmpty()) { "A habit needs a name" }
        return dao.insertHabit(HabitEntity(title = trimmed, createdAt = clock.instant()))
    }

    /** Ticks or unticks [habitId] for [date]. */
    suspend fun setDone(habitId: Long, date: LocalDate, done: Boolean) {
        val check = HabitCheck(habitId, date)
        if (done) dao.insertChecks(listOf(check)) else dao.deleteCheck(check)
    }

    suspend fun deleteHabit(id: Long): DeletedHabit? = db.withTransaction {
        val habit = dao.getHabit(id) ?: return@withTransaction null
        val checks = dao.getChecks(id)
        dao.deleteHabit(id)
        DeletedHabit(habit, checks)
    }

    suspend fun restoreHabit(deleted: DeletedHabit) = db.withTransaction {
        dao.insertHabit(deleted.habit)
        dao.insertChecks(deleted.checks)
    }
}
