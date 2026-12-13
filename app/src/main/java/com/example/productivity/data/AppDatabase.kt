package com.example.productivity.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.productivity.data.habits.HabitCheck
import com.example.productivity.data.habits.HabitCheckpoint
import com.example.productivity.data.habits.HabitSkip
import com.example.productivity.data.habits.HabitDao
import com.example.productivity.data.habits.HabitEntity
import com.example.productivity.data.habits.HabitSetup
import com.example.productivity.data.tasks.GroupDependency
import com.example.productivity.data.tasks.GroupEntity
import com.example.productivity.data.tasks.TaskDao
import com.example.productivity.data.tasks.TaskDependency
import com.example.productivity.data.tasks.TaskEntity

@Database(
    entities = [
        TaskEntity::class,
        GroupEntity::class,
        TaskDependency::class,
        GroupDependency::class,
        HabitEntity::class,
        HabitCheckpoint::class,
        HabitSetup::class,
        HabitCheck::class,
        HabitSkip::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // Adds the habit tables.
        AutoMigration(from = 2, to = 3), // Adds habits.position, for reordering.
        AutoMigration(from = 4, to = 5), // Adds habit_skips and checkpoint reminders.
        AutoMigration(from = 5, to = 6), // Adds habits.archivedOn.
    ],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun habitDao(): HabitDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                // No destructive fallback: a missing migration should fail loudly in testing,
                // not silently delete someone's tasks. See Migrations.kt.
                .addMigrations(*ALL_MIGRATIONS)
                .build()

        const val NAME = "productivity.db"

        /** Bump with each schema change (and add its migration). */
        const val VERSION = 6
    }
}
