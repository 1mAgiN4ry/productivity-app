package com.example.productivity.data.habits

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow

/** Raw table access. Like tasks, whole tables are read and the rules applied in Kotlin ([HabitHistory]). */
@Dao
interface HabitDao {

    // Live reads.

    @Query("SELECT * FROM habits")
    fun observeHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habit_checkpoints")
    fun observeCheckpoints(): Flow<List<HabitCheckpoint>>

    @Query("SELECT * FROM habit_setups")
    fun observeSetups(): Flow<List<HabitSetup>>

    @Query("SELECT * FROM habit_checks")
    fun observeChecks(): Flow<List<HabitCheck>>

    @Query("SELECT * FROM habit_skips")
    fun observeSkips(): Flow<List<HabitSkip>>

    // One-shot reads.

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getHabit(id: Long): HabitEntity?

    @Query("SELECT MAX(position) FROM habits")
    suspend fun maxPosition(): Int?

    @Query("SELECT * FROM habit_checkpoints WHERE habitId = :habitId")
    suspend fun getCheckpoints(habitId: Long): List<HabitCheckpoint>

    @Query("SELECT * FROM habit_checkpoints WHERE id = :id")
    suspend fun getCheckpoint(id: Long): HabitCheckpoint?

    @Query("SELECT * FROM habit_setups WHERE habitId = :habitId ORDER BY startsOn")
    suspend fun getSetups(habitId: Long): List<HabitSetup>

    @Query(
        "SELECT habit_checks.* FROM habit_checks " +
            "JOIN habit_checkpoints ON habit_checkpoints.id = habit_checks.checkpointId " +
            "WHERE habit_checkpoints.habitId = :habitId"
    )
    suspend fun getChecks(habitId: Long): List<HabitCheck>

    @Query(
        "SELECT COUNT(*) FROM habit_checks " +
            "JOIN habit_checkpoints ON habit_checkpoints.id = habit_checks.checkpointId " +
            "WHERE habit_checkpoints.habitId = :habitId AND habit_checks.date < :date"
    )
    suspend fun countChecksBefore(habitId: Long, date: LocalDate): Int

    // Writes.

    @Insert
    suspend fun insertHabit(habit: HabitEntity): Long

    @Query("UPDATE habits SET title = :title WHERE id = :id")
    suspend fun renameHabit(id: Long, title: String)

    @Query("UPDATE habits SET archivedOn = :date WHERE id = :id")
    suspend fun setArchived(id: Long, date: LocalDate?)

    @Query("UPDATE habits SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun deleteHabit(id: Long)

    @Insert
    suspend fun insertCheckpoint(checkpoint: HabitCheckpoint): Long

    @Insert
    suspend fun insertCheckpoints(checkpoints: List<HabitCheckpoint>)

    @Update
    suspend fun updateCheckpoint(checkpoint: HabitCheckpoint)

    @Query("UPDATE habit_checkpoints SET position = :position WHERE id = :id")
    suspend fun setCheckpointPosition(id: Long, position: Int)

    @Query("DELETE FROM habit_checkpoints WHERE id = :id")
    suspend fun deleteCheckpoint(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSetup(setup: HabitSetup)

    @Insert
    suspend fun insertSetups(setups: List<HabitSetup>)

    @Query("DELETE FROM habit_setups WHERE habitId = :habitId")
    suspend fun deleteSetups(habitId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertChecks(checks: List<HabitCheck>)

    @Delete
    suspend fun deleteCheck(check: HabitCheck)

    @Query("SELECT * FROM habit_skips WHERE habitId = :habitId")
    suspend fun getSkips(habitId: Long): List<HabitSkip>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSkips(skips: List<HabitSkip>)

    /** [from] to [to], both included. */
    @Query("DELETE FROM habit_skips WHERE habitId = :habitId AND date BETWEEN :from AND :to")
    suspend fun deleteSkips(habitId: Long, from: LocalDate, to: LocalDate)

    @Query("UPDATE habit_checkpoints SET remindAt = :time WHERE id = :id")
    suspend fun setReminder(id: Long, time: LocalTime?)
}
