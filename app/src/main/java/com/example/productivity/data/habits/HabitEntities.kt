package com.example.productivity.data.habits

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate

/** Something to do every day. */
@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Instant,
    /** Where it sits in the list, set by dragging; ties (e.g. from before reordering existed) fall back to age. */
    @ColumnInfo(defaultValue = "0") val position: Int = 0,
)

/** A day on which a habit was done. No row means not done. */
@Entity(
    tableName = "habit_checks",
    primaryKeys = ["habitId", "date"],
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class HabitCheck(
    val habitId: Long,
    val date: LocalDate,
)
