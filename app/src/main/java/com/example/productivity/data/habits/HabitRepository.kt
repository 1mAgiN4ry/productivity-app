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

/** One habit's page: its ticked days (for the calendar) and stats. */
data class HabitDetail(
    val habit: HabitEntity,
    val today: LocalDate,
    val doneDates: Set<LocalDate>,
    val stats: HabitStats,
)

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

    /** Every habit in list order, with today's tick and its streak. */
    val habits: Flow<List<HabitStatus>> =
        combine(dao.observeHabits(), dao.observeChecks(), today) { habits, checks, today ->
            val datesByHabit = checks.groupBy({ it.habitId }, { it.date }).mapValues { it.value.toSet() }
            habits.sortedWith(LIST_ORDER).map { habit ->
                val dates = datesByHabit[habit.id].orEmpty()
                HabitStatus(habit, doneToday = today in dates, streak = streak(dates, today))
            }
        }

    /** Null once the habit is deleted. */
    fun detail(id: Long): Flow<HabitDetail?> =
        combine(dao.observeHabit(id), dao.observeChecks(id), today) { habit, checks, today ->
            habit?.let {
                val dates = checks.mapTo(HashSet()) { it.date }
                HabitDetail(it, today, dates, habitStats(dates, today))
            }
        }

    /** New habits go at the end of the list. */
    suspend fun createHabit(title: String): Long = db.withTransaction {
        val position = (dao.maxPosition() ?: -1) + 1
        dao.insertHabit(HabitEntity(title = cleanTitle(title), createdAt = clock.instant(), position = position))
    }

    suspend fun renameHabit(id: Long, title: String) = dao.renameHabit(id, cleanTitle(title))

    /** Saves a new list order: [orderedIds] is every habit, top to bottom. */
    suspend fun reorder(orderedIds: List<Long>) = db.withTransaction {
        orderedIds.forEachIndexed { index, id -> dao.setPosition(id, index) }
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

    private fun cleanTitle(title: String): String =
        title.trim().also { require(it.isNotEmpty()) { "A habit needs a name" } }

    private companion object {
        val LIST_ORDER = compareBy<HabitEntity>({ it.position }, { it.createdAt }, { it.id })
    }
}
