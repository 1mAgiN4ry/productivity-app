package com.example.productivity.data.habits

import androidx.room.withTransaction
import com.example.productivity.data.AppDatabase
import com.example.productivity.data.tasks.todayFlow
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** A habit as the list shows it, today. */
data class HabitStatus(
    val habit: HabitEntity,
    /** The checkpoints it has today, in order; one with no title for a plain habit. */
    val checkpoints: List<HabitCheckpoint>,
    /** Which of [checkpoints] are ticked today. */
    val tickedToday: Set<Long>,
    /** How many of [checkpoints] make the day count. */
    val minimum: Int,
    val doneToday: Boolean,
    /** False when not due today (an unchosen day, or a weekly target already met); the list hides these. */
    val isDue: Boolean,
    val schedule: Schedule,
    /** In [StreakUnit]s of [schedule]. */
    val streak: Int,
    /** Weekly-style schedules only: done days so far this week. */
    val doneThisWeek: Int?,
    /** Today (or for a weekly-style habit, this week) is set aside. */
    val skipped: Boolean = false,
)

/** One habit's page: everything the calendar and stats need. */
data class HabitDetail(
    val habit: HabitEntity,
    val today: LocalDate,
    val history: HabitHistory,
    val stats: HabitStats,
) {
    /** Today's setup, which is what changing the schedule or minimum edits. */
    val setup: HabitSetup get() = history.setupOn(today)
    val checkpoints: List<HabitCheckpoint> get() = history.checkpointsOn(today)
}

/** A removed checkpoint as it was, and, if it was deleted outright, its ticks. */
data class RemovedCheckpoint(
    val checkpoint: HabitCheckpoint,
    val checks: List<HabitCheck>,
    /** Deleted, rather than ended today so past days keep it. */
    val deleted: Boolean,
)

/** Everything removed with a habit, so the deletion can be undone. */
data class DeletedHabit(
    val habit: HabitEntity,
    val checkpoints: List<HabitCheckpoint>,
    val setups: List<HabitSetup>,
    val checks: List<HabitCheck>,
    val skips: List<HabitSkip> = emptyList(),
)

class HabitRepository(
    private val db: AppDatabase,
    /** Fixed in tests. Null means the system clock in the current time zone, read afresh each time. */
    private val fixedClock: Clock? = null,
    /** Date, time and time zone change signals, so [today] can't go stale. See [todayFlow]. */
    dateChanges: Flow<Unit> = emptyFlow(),
    /** Fixed in tests. Read each time otherwise, as the locale or the setting can change. */
    private val firstDayOfWeek: () -> DayOfWeek = { WeekFields.of(Locale.getDefault()).firstDayOfWeek },
    /**
     * Emits when [firstDayOfWeek] changes, so habit flows regroup their weeks. Must emit once at
     * the start.
     */
    weekStartChanges: Flow<Any?> = flowOf(Unit),
) {
    private val dao = db.habitDao()

    private val clock: Clock get() = fixedClock ?: Clock.systemDefaultZone()

    private fun today(): LocalDate = LocalDate.now(clock)

    val today: Flow<LocalDate> = todayFlow({ ZonedDateTime.now(clock) }, dateChanges)

    private fun histories(
        checkpoints: List<HabitCheckpoint>,
        setups: List<HabitSetup>,
        checks: List<HabitCheck>,
        skips: List<HabitSkip>,
    ): Map<Long, HabitHistory> {
        val checkpointsByHabit = checkpoints.groupBy { it.habitId }
        val habitOfCheckpoint = checkpoints.associate { it.id to it.habitId }
        val checksByHabit = checks.groupBy { habitOfCheckpoint[it.checkpointId] }
        val skipsByHabit = skips.groupBy({ it.habitId }, { it.date })
        val weekStart = firstDayOfWeek()
        return setups.groupBy { it.habitId }.mapValues { (habitId, habitSetups) ->
            HabitHistory(
                habitSetups,
                checkpointsByHabit[habitId].orEmpty(),
                checksByHabit[habitId].orEmpty(),
                weekStart,
                skipsByHabit[habitId].orEmpty(),
            )
        }
    }

    /** Ticks and skips together, as one flow (combine takes at most five typed flows). */
    private val marks: Flow<Pair<List<HabitCheck>, List<HabitSkip>>> =
        // The week start rides along here: a change to it must recompute histories, as new marks do.
        combine(dao.observeChecks(), dao.observeSkips(), weekStartChanges) { checks, skips, _ -> checks to skips }

    /** Every habit, in list order, with its history; for reminders. */
    val histories: Flow<List<Pair<HabitEntity, HabitHistory>>> = combine(
        dao.observeHabits(),
        dao.observeCheckpoints(),
        dao.observeSetups(),
        marks,
    ) { habits, checkpoints, setups, (checks, skips) ->
        val histories = histories(checkpoints, setups, checks, skips)
        habits.filter { it.archivedOn == null }.sortedWith(LIST_ORDER)
            .mapNotNull { habit -> histories[habit.id]?.let { habit to it } }
    }

    /** Archived habits, most recently archived first. */
    val archived: Flow<List<HabitEntity>> = dao.observeHabits().map { habits ->
        habits.filter { it.archivedOn != null }.sortedWith(compareByDescending<HabitEntity> { it.archivedOn }.then(LIST_ORDER))
    }

    /** Every habit in list order, due or not, as of today. */
    val habits: Flow<List<HabitStatus>> = combine(
        dao.observeHabits(),
        dao.observeCheckpoints(),
        dao.observeSetups(),
        marks,
        today,
    ) { habits, checkpoints, setups, (checks, skips), today ->
        val histories = histories(checkpoints, setups, checks, skips)
        habits.filter { it.archivedOn == null }.sortedWith(LIST_ORDER).mapNotNull { habit ->
            // Missing only mid-write, between inserting a habit and its setup.
            val history = histories[habit.id] ?: return@mapNotNull null
            val schedule = history.setupOn(today).schedule
            HabitStatus(
                habit = habit,
                checkpoints = history.checkpointsOn(today),
                tickedToday = history.ticksOn(today),
                minimum = history.minimumOn(today),
                doneToday = history.isDone(today),
                isDue = history.isDueToday(today),
                schedule = schedule,
                streak = history.currentStreak(today),
                doneThisWeek = if (schedule is Schedule.PerWeek) history.doneDaysInWeek(history.weekStart(today), today) else null,
                skipped = history.isSkipped(today),
            )
        }
    }

    /** Null once the habit is deleted. */
    fun detail(id: Long): Flow<HabitDetail?> = combine(
        dao.observeHabits(),
        dao.observeCheckpoints(),
        dao.observeSetups(),
        marks,
        today,
    ) { habits, checkpoints, setups, (checks, skips), today ->
        val habit = habits.find { it.id == id } ?: return@combine null
        val history = histories(
            checkpoints.filter { it.habitId == id },
            setups.filter { it.habitId == id },
            checks,
            // While archived, the days so far count as skipped, as they will once it's back.
            skips.filter { it.habitId == id } + archivedDays(habit, today).map { HabitSkip(id, it) },
        )[id] ?: return@combine null
        HabitDetail(habit, today, history, history.stats(today))
    }

    /** New habits go at the end of the list, with one untitled checkpoint and a minimum of one. */
    suspend fun createHabit(title: String, schedule: Schedule = Schedule.Daily): Long = db.withTransaction {
        val position = (dao.maxPosition() ?: -1) + 1
        val id = dao.insertHabit(HabitEntity(title = cleanTitle(title), createdAt = clock.instant(), position = position))
        dao.insertCheckpoint(HabitCheckpoint(habitId = id, title = null, position = 0, addedOn = BEGINNING))
        dao.upsertSetup(HabitSetup.of(id, BEGINNING, schedule, minimum = 1))
        id
    }

    suspend fun renameHabit(id: Long, title: String) = dao.renameHabit(id, cleanTitle(title))

    /** Saves a new list order: [orderedIds] is every habit, top to bottom. */
    suspend fun reorder(orderedIds: List<Long>) = db.withTransaction {
        orderedIds.forEachIndexed { index, id -> dao.setPosition(id, index) }
    }

    /** Every checkpoint the habit has ever had, removed ones included, in order. */
    suspend fun checkpoints(habitId: Long): List<HabitCheckpoint> =
        dao.getCheckpoints(habitId).sortedWith(compareBy({ it.position }, { it.id }))

    /** Ticks or unticks a checkpoint for [date]. */
    suspend fun setTick(checkpointId: Long, date: LocalDate, done: Boolean) {
        val check = HabitCheck(checkpointId, date)
        if (done) dao.insertChecks(listOf(check)) else dao.deleteCheck(check)
    }

    // Changing what a habit is. These apply from today, so past days keep the setup they had, unless
    // nothing was ticked before today: then there's no history to protect and they apply throughout.

    suspend fun setSchedule(habitId: Long, schedule: Schedule) = changeSetup(habitId) { it.copy(schedule = schedule) }

    suspend fun setMinimum(habitId: Long, minimum: Int) = changeSetup(habitId) { it.copy(minimum = minimum.coerceAtLeast(1)) }

    /** Adds a checkpoint at the end. */
    suspend fun addCheckpoint(habitId: Long, title: String): Long = db.withTransaction {
        val from = changesFrom(habitId)
        val position = (dao.getCheckpoints(habitId).maxOfOrNull { it.position } ?: -1) + 1
        dao.insertCheckpoint(HabitCheckpoint(habitId = habitId, title = cleanTitle(title), position = position, addedOn = from))
    }

    /** A blank [title] clears it, so the checkpoint shows the habit's name. Renaming doesn't change history. */
    suspend fun renameCheckpoint(id: Long, title: String) = db.withTransaction {
        val checkpoint = dao.getCheckpoint(id) ?: return@withTransaction
        dao.updateCheckpoint(checkpoint.copy(title = title.trim().ifEmpty { null }))
    }

    /**
     * Past days keep it (and their ticks on it) unless it was added today or there's no history.
     * Can't remove the last one. Returns what [restoreCheckpoint] needs to undo it.
     */
    suspend fun removeCheckpoint(id: Long): RemovedCheckpoint? = db.withTransaction {
        val checkpoint = dao.getCheckpoint(id) ?: return@withTransaction null
        val today = today()
        val others = dao.getCheckpoints(checkpoint.habitId).filter { it.id != id && it.activeOn(today) }
        require(others.isNotEmpty()) { "A habit needs at least one checkpoint" }
        val from = changesFrom(checkpoint.habitId)
        if (from == BEGINNING || !checkpoint.addedOn.isBefore(today)) {
            val checks = dao.getChecks(checkpoint.habitId).filter { it.checkpointId == id }
            dao.deleteCheckpoint(id)
            RemovedCheckpoint(checkpoint, checks, deleted = true)
        } else {
            dao.updateCheckpoint(checkpoint.copy(removedOn = today))
            RemovedCheckpoint(checkpoint, emptyList(), deleted = false)
        }
    }

    suspend fun restoreCheckpoint(removed: RemovedCheckpoint) = db.withTransaction {
        // The habit may have gone meanwhile.
        dao.getHabit(removed.checkpoint.habitId) ?: return@withTransaction
        if (removed.deleted) {
            dao.insertCheckpoints(listOf(removed.checkpoint))
            dao.insertChecks(removed.checks)
        } else {
            dao.updateCheckpoint(removed.checkpoint)
        }
    }

    /** [orderedIds]: today's checkpoints, top to bottom. */
    suspend fun reorderCheckpoints(orderedIds: List<Long>) = db.withTransaction {
        orderedIds.forEachIndexed { index, id -> dao.setCheckpointPosition(id, index) }
    }

    suspend fun deleteHabit(id: Long): DeletedHabit? = db.withTransaction {
        val habit = dao.getHabit(id) ?: return@withTransaction null
        val deleted = DeletedHabit(habit, dao.getCheckpoints(id), dao.getSetups(id), dao.getChecks(id), dao.getSkips(id))
        dao.deleteHabit(id)
        deleted
    }

    suspend fun restoreHabit(deleted: DeletedHabit) = db.withTransaction {
        dao.insertHabit(deleted.habit)
        dao.insertCheckpoints(deleted.checkpoints)
        dao.insertSetups(deleted.setups)
        dao.insertChecks(deleted.checks)
        dao.insertSkips(deleted.skips)
    }

    /**
     * Sets [date] aside for a habit, or stops doing so. For a weekly-style habit that's its whole
     * week: unskipping clears every skip in it.
     */
    suspend fun setSkip(habitId: Long, date: LocalDate, skipped: Boolean) = db.withTransaction {
        if (skipped) {
            dao.insertSkips(listOf(HabitSkip(habitId, date)))
        } else {
            val setup = dao.getSetups(habitId).lastOrNull { !it.startsOn.isAfter(date) } ?: dao.getSetups(habitId).firstOrNull()
            if (setup?.schedule is Schedule.PerWeek) {
                val start = date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek()))
                dao.deleteSkips(habitId, start, start.plusDays(6))
            } else {
                dao.deleteSkips(habitId, date, date)
            }
        }
    }

    /**
     * A checkpoint's name for the Pomodoro: "Teeth · Floss", or just "Read" for a plain habit.
     * Null once the checkpoint is removed or its habit archived or deleted.
     */
    fun checkpointLabel(checkpointId: Long): Flow<String?> =
        combine(dao.observeHabits(), dao.observeCheckpoints(), today) { habits, checkpoints, today ->
            val checkpoint = checkpoints.firstOrNull { it.id == checkpointId } ?: return@combine null
            val habit = habits.firstOrNull { it.id == checkpoint.habitId } ?: return@combine null
            if (habit.archivedOn != null || !checkpoint.activeOn(today)) return@combine null
            val several = checkpoints.count { it.habitId == habit.id && it.activeOn(today) } > 1
            checkpointLabel(habit, checkpoint, several)
        }.distinctUntilChanged()

    /**
     * "Mark done" after a focus session: ticks [checkpointId] for [date] unless, meanwhile, the
     * checkpoint was removed or its habit archived or deleted. Returns whether it ticked.
     */
    suspend fun tickFromFocus(checkpointId: Long, date: LocalDate): Boolean = db.withTransaction {
        val checkpoint = dao.getCheckpoint(checkpointId) ?: return@withTransaction false
        val habit = dao.getHabit(checkpoint.habitId) ?: return@withTransaction false
        if (habit.archivedOn != null || !checkpoint.activeOn(date)) return@withTransaction false
        setTick(checkpointId, date, true)
        true
    }

    /** Takes a habit off the list from today, and stops its reminders. */
    suspend fun archiveHabit(id: Long) = dao.setArchived(id, today())

    /** Puts a habit back on the list. The days it spent archived become skips. */
    suspend fun unarchiveHabit(id: Long) = db.withTransaction {
        val habit = dao.getHabit(id) ?: return@withTransaction
        val days = archivedDays(habit, today()).filter { it.isBefore(today()) }
        dao.insertSkips(days.map { HabitSkip(id, it) })
        dao.setArchived(id, null)
    }

    /** From the day [habit] was archived to [today], or none if it isn't. */
    private fun archivedDays(habit: HabitEntity, today: LocalDate): List<LocalDate> {
        val from = habit.archivedOn ?: return emptyList()
        return generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList()
    }

    /** A daily reminder for a checkpoint, or none. */
    suspend fun setReminder(checkpointId: Long, time: LocalTime?) = dao.setReminder(checkpointId, time)

    /** Today, or the beginning if nothing was ticked before today. */
    private suspend fun changesFrom(habitId: Long): LocalDate {
        val today = today()
        return if (dao.countChecksBefore(habitId, today) > 0) today else BEGINNING
    }

    private suspend fun changeSetup(habitId: Long, change: (SetupDraft) -> SetupDraft) = db.withTransaction {
        val today = today()
        val setups = dao.getSetups(habitId)
        val current = setups.lastOrNull { !it.startsOn.isAfter(today) } ?: setups.firstOrNull() ?: return@withTransaction
        val next = change(SetupDraft(current.schedule, current.minimum))
        val from = changesFrom(habitId)
        if (from == BEGINNING) dao.deleteSetups(habitId)
        dao.upsertSetup(HabitSetup.of(habitId, from, next.schedule, next.minimum))
    }

    private data class SetupDraft(val schedule: Schedule, val minimum: Int)

    private fun cleanTitle(title: String): String =
        title.trim().also { require(it.isNotEmpty()) { "A habit needs a name" } }

    companion object {
        /** Where a habit's first setup and checkpoint start, so backfilled days are covered. */
        val BEGINNING: LocalDate = LocalDate.ofEpochDay(0)

        private val LIST_ORDER = compareBy<HabitEntity>({ it.position }, { it.createdAt }, { it.id })
    }
}

/** See [HabitRepository.checkpointLabel]. */
fun checkpointLabel(habit: HabitEntity, checkpoint: HabitCheckpoint, several: Boolean): String {
    val title = checkpoint.title
    return if (several && title != null && title != habit.title) "${habit.title} · $title" else habit.title
}
