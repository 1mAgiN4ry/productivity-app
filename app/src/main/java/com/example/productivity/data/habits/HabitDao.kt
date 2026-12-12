package com.example.productivity.data.habits

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {

    @Query("SELECT * FROM habits")
    fun observeHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habit_checks")
    fun observeChecks(): Flow<List<HabitCheck>>

    @Query("SELECT * FROM habits WHERE id = :id")
    fun observeHabit(id: Long): Flow<HabitEntity?>

    @Query("SELECT * FROM habit_checks WHERE habitId = :habitId")
    fun observeChecks(habitId: Long): Flow<List<HabitCheck>>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getHabit(id: Long): HabitEntity?

    @Query("SELECT MAX(position) FROM habits")
    suspend fun maxPosition(): Int?

    @Query("SELECT * FROM habit_checks WHERE habitId = :habitId")
    suspend fun getChecks(habitId: Long): List<HabitCheck>

    @Insert
    suspend fun insertHabit(habit: HabitEntity): Long

    @Query("UPDATE habits SET title = :title WHERE id = :id")
    suspend fun renameHabit(id: Long, title: String)

    @Query("UPDATE habits SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun deleteHabit(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertChecks(checks: List<HabitCheck>)

    @Delete
    suspend fun deleteCheck(check: HabitCheck)
}
