package com.example.productivity.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.productivity.data.habits.HabitRepository
import com.example.productivity.data.habits.Schedule
import com.example.productivity.data.tasks.Reminder
import com.example.productivity.data.tasks.TaskState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime

/**
 * Upgrades databases built from the exported schemas in `app/schemas` to the current one, as an
 * app update would on someone's phone. Fails if a schema change has no migration, or if the
 * entities changed without bumping the database version.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val app = ApplicationProvider.getApplicationContext<Context>()

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @After
    fun tearDown() {
        app.deleteDatabase(TEST_DB)
    }

    @Test
    fun everyExportedVersionUpgradesToTheCurrentSchema() {
        val versions = exportedVersions()
        assertTrue("No exported schemas found", versions.isNotEmpty())
        for (version in versions) {
            helper.createDatabase(TEST_DB, version).close()
            // Opening runs the migrations and checks the result against the current entities.
            openCurrent().close()
            app.deleteDatabase(TEST_DB)
        }
    }

    @Test
    fun tasksFromVersion1SurviveTheUpgrade() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL("INSERT INTO `groups` (id, title, createdAt) VALUES (1, 'Moving', 0)")
            execSQL(
                "INSERT INTO tasks (id, title, state, groupId, dueDate, createdAt, reminder_daysBeforeDue, reminder_time) " +
                    "VALUES (1, 'Pack boxes', 'Open', 1, 20000, 0, 2, 540)"
            )
            execSQL(
                "INSERT INTO tasks (id, title, state, createdAt) VALUES (2, 'Hand back keys', 'Open', 0)"
            )
            execSQL("INSERT INTO task_depends_on_task (taskId, dependsOnTaskId) VALUES (2, 1)")
            close()
        }

        val db = openCurrent()
        runBlocking {
            val dao = db.taskDao()
            val tasks = dao.getTasks().sortedBy { it.id }
            assertEquals(listOf("Pack boxes", "Hand back keys"), tasks.map { it.title })
            assertEquals(1L, tasks[0].groupId)
            assertEquals(LocalDate.ofEpochDay(20000), tasks[0].dueDate)
            assertEquals(Reminder(daysBeforeDue = 2, time = LocalTime.of(9, 0)), tasks[0].reminder)
            assertEquals(TaskState.Open, tasks[1].state)
            assertEquals(listOf(2L to 1L), dao.getTaskDependencies().map { it.taskId to it.dependsOnTaskId })
        }
        db.close()
    }

    @Test
    fun habitsFromVersion2SurviveTheUpgradeInTheirOldOrder() {
        helper.createDatabase(TEST_DB, 2).apply {
            execSQL("INSERT INTO habits (id, title, createdAt) VALUES (1, 'Stretch', 100)")
            execSQL("INSERT INTO habits (id, title, createdAt) VALUES (2, 'Read', 200)")
            execSQL("INSERT INTO habit_checks (habitId, date) VALUES (2, 20000)")
            close()
        }

        val db = openCurrent()
        runBlocking {
            val habits = HabitRepository(db).habits.first()
            assertEquals(listOf("Stretch", "Read"), habits.map { it.habit.title })
            assertEquals(listOf(0, 0), habits.map { it.habit.position })
            assertEquals(listOf(LocalDate.ofEpochDay(20000)), db.habitDao().getChecks(2).map { it.date })
        }
        db.close()
    }

    @Test
    fun habitTicksFromVersion3MoveOntoADailyCheckpoint() {
        helper.createDatabase(TEST_DB, 3).apply {
            execSQL("INSERT INTO habits (id, title, createdAt, position) VALUES (1, 'Stretch', 100, 1)")
            execSQL("INSERT INTO habits (id, title, createdAt, position) VALUES (2, 'Read', 200, 0)")
            execSQL("INSERT INTO habit_checks (habitId, date) VALUES (1, 20000)")
            execSQL("INSERT INTO habit_checks (habitId, date) VALUES (1, 20001)")
            execSQL("INSERT INTO habit_checks (habitId, date) VALUES (2, 20001)")
            close()
        }

        val db = openCurrent()
        runBlocking {
            val dao = db.habitDao()
            val checkpoint = dao.getCheckpoints(1).single()
            assertEquals(null, checkpoint.title)
            assertEquals(HabitRepository.BEGINNING, checkpoint.addedOn)
            assertEquals(listOf(20000L, 20001L), dao.getChecks(1).map { it.date.toEpochDay() }.sorted())
            assertEquals(listOf(20001L), dao.getChecks(2).map { it.date.toEpochDay() })
            val setup = dao.getSetups(1).single()
            assertEquals(Schedule.Daily, setup.schedule)
            assertEquals(1, setup.minimum)
            // Order and new ids carry on as before.
            assertEquals(listOf("Read", "Stretch"), HabitRepository(db).habits.first().map { it.habit.title })
            assertEquals(3L, HabitRepository(db).createHabit("Floss"))
        }
        db.close()
    }

    @Test
    fun version4HabitsKeepTheirSetupAndGainNoRemindersOrSkips() {
        helper.createDatabase(TEST_DB, 4).apply {
            execSQL("INSERT INTO habits (id, title, createdAt, position) VALUES (1, 'Vacuum', 100, 0)")
            execSQL("INSERT INTO habit_checkpoints (id, habitId, title, position, addedOn) VALUES (1, 1, NULL, 0, 0)")
            execSQL("INSERT INTO habit_setups (habitId, startsOn, days, timesPerWeek, minimum) VALUES (1, 0, 0, 1, 1)")
            execSQL("INSERT INTO habit_checks (checkpointId, date) VALUES (1, 20000)")
            close()
        }

        val db = openCurrent()
        runBlocking {
            val dao = db.habitDao()
            assertEquals(null, dao.getCheckpoints(1).single().remindAt)
            assertEquals(Schedule.Weekly, dao.getSetups(1).single().schedule)
            assertEquals(emptyList<Any>(), dao.getSkips(1))
            assertEquals(listOf(20000L), dao.getChecks(1).map { it.date.toEpochDay() })
        }
        db.close()
    }

    @Test
    fun version5HabitsAreNotArchived() {
        helper.createDatabase(TEST_DB, 5).apply {
            execSQL("INSERT INTO habits (id, title, createdAt, position) VALUES (1, 'Read', 100, 0)")
            execSQL("INSERT INTO habit_checkpoints (id, habitId, title, position, addedOn) VALUES (1, 1, NULL, 0, 0)")
            execSQL("INSERT INTO habit_setups (habitId, startsOn, days, timesPerWeek, minimum) VALUES (1, 0, 127, 0, 1)")
            close()
        }
        val db = openCurrent()
        runBlocking {
            assertEquals(null, db.habitDao().getHabit(1)!!.archivedOn)
            assertEquals(listOf("Read"), HabitRepository(db).habits.first().map { it.habit.title })
        }
        db.close()
    }

    private fun openCurrent(): AppDatabase =
        Room.databaseBuilder(app, AppDatabase::class.java, TEST_DB)
            .addMigrations(*ALL_MIGRATIONS)
            .build()
            .also { it.openHelper.writableDatabase }

    /** The versions in app/schemas, packaged into the test APK's assets. */
    private fun exportedVersions(): List<Int> =
        InstrumentationRegistry.getInstrumentation().context.assets
            .list(AppDatabase::class.java.name).orEmpty()
            .mapNotNull { it.removeSuffix(".json").toIntOrNull() }
            .sorted()

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
