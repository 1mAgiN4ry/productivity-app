package com.example.productivity.data.habits

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * Something to keep doing. How often ([HabitSetup]) and what counts ([HabitCheckpoint]) live in
 * their own tables, dated, so a change doesn't rewrite past streaks.
 */
@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Instant,
    /** Where it sits in the list, set by dragging; ties (e.g. from before reordering existed) fall back to age. */
    @ColumnInfo(defaultValue = "0") val position: Int = 0,
    /** Set while archived: off the list, no reminders. The days archived count as skipped. */
    val archivedOn: LocalDate? = null,
)

/**
 * One thing to tick for a habit, e.g. "Floss" for Teeth. A plain habit has a single checkpoint
 * with no [title] (it shows the habit's name). Active from [addedOn] until [removedOn] (exclusive),
 * so days before a change are still judged by the checkpoints they had.
 */
@Entity(
    tableName = "habit_checkpoints",
    foreignKeys = [
        ForeignKey(entity = HabitEntity::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("habitId")],
)
data class HabitCheckpoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val title: String?,
    val position: Int,
    val addedOn: LocalDate,
    val removedOn: LocalDate? = null,
    /** A daily reminder at this time, on days the habit is due and this isn't yet ticked. */
    val remindAt: LocalTime? = null,
) {
    fun activeOn(date: LocalDate): Boolean = !date.isBefore(addedOn) && (removedOn == null || date.isBefore(removedOn))
}

/**
 * A habit's schedule and minimum from [startsOn] until its next setup. The earliest setup also
 * covers any days before it, so backfilling works.
 */
@Entity(
    tableName = "habit_setups",
    primaryKeys = ["habitId", "startsOn"],
    foreignKeys = [
        ForeignKey(entity = HabitEntity::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class HabitSetup(
    val habitId: Long,
    val startsOn: LocalDate,
    /**
     * Bit `n` set for [DayOfWeek] value `n + 1` (Monday is bit 0). For [Schedule.OnDays], the days
     * it's due; for [Schedule.PerWeek], the days it shows on the list (0 for any day).
     */
    val days: Int,
    /** For [Schedule.PerWeek]: how many days a week. 0 otherwise. */
    val timesPerWeek: Int,
    /** How many checkpoints a day needs to count as done. */
    val minimum: Int,
) {
    val schedule: Schedule
        get() {
            val chosen = DayOfWeek.entries.filterTo(mutableSetOf()) { days and (1 shl (it.value - 1)) != 0 }
            return if (timesPerWeek > 0) Schedule.PerWeek(timesPerWeek, chosen) else Schedule.OnDays(chosen)
        }

    companion object {
        fun of(habitId: Long, startsOn: LocalDate, schedule: Schedule, minimum: Int) = HabitSetup(
            habitId = habitId,
            startsOn = startsOn,
            days = when (schedule) {
                is Schedule.OnDays -> schedule.days
                is Schedule.PerWeek -> schedule.days
            }.fold(0) { bits, day -> bits or (1 shl (day.value - 1)) },
            timesPerWeek = (schedule as? Schedule.PerWeek)?.times ?: 0,
            minimum = minimum,
        )
    }
}

/** A day on which a checkpoint was done. No row means not done. */
@Entity(
    tableName = "habit_checks",
    primaryKeys = ["checkpointId", "date"],
    foreignKeys = [
        ForeignKey(
            entity = HabitCheckpoint::class,
            parentColumns = ["id"],
            childColumns = ["checkpointId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class HabitCheck(
    val checkpointId: Long,
    val date: LocalDate,
)

/**
 * A day set aside for a habit: it neither counts as done nor breaks the streak. For a weekly-style
 * habit, a skip on any day sets aside its whole week.
 */
@Entity(
    tableName = "habit_skips",
    primaryKeys = ["habitId", "date"],
    foreignKeys = [
        ForeignKey(entity = HabitEntity::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class HabitSkip(
    val habitId: Long,
    val date: LocalDate,
)
