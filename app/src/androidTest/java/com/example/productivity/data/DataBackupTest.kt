package com.example.productivity.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.productivity.data.habits.HabitRepository
import com.example.productivity.timer.PomodoroSettings
import java.time.DayOfWeek
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Export, import and undo on a database of the test's own, not the app's. */
@RunWith(AndroidJUnit4::class)
class DataBackupTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "backup-test.db"
    private val exported = File(context.cacheDir, "exported.db")
    private lateinit var db: AppDatabase
    private val settings = AppSettings(prefs = null)

    private fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(*ALL_MIGRATIONS).build()

    private fun titles(db: AppDatabase) = runBlocking { HabitRepository(db).habits.first().map { it.habit.title } }

    @Before
    fun setUp() {
        context.deleteDatabase(name)
        db = open()
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(name)
        exported.delete()
        DataBackup(context, db, settings, name).beforeImport.delete()
    }

    @Test
    fun anExportImportsBackAndTheImportCanBeUndone() = runBlocking<Unit> {
        HabitRepository(db).createHabit("Read")
        DataBackup(context, db, settings, name).export(Uri.fromFile(exported))
        assertTrue(exported.length() > 0)

        // Changed after exporting: the import brings back the exported state.
        HabitRepository(db).createHabit("Stretch")
        val backup = DataBackup(context, db, settings, name)
        backup.import(Uri.fromFile(exported))
        db = open()
        assertEquals(listOf("Read"), titles(db))
        assertTrue(backup.beforeImport.exists())

        DataBackup(context, db, settings, name).undoImport()
        db = open()
        assertEquals(listOf("Read", "Stretch"), titles(db))
        assertFalse(backup.beforeImport.exists())
    }

    @Test
    fun settingsTravelWithTheBackupAndUndoPutsThemBack() = runBlocking<Unit> {
        settings.setPomodoro(PomodoroSettings(focusMinutes = 48, autoStart = true))
        settings.setWeekStart(DayOfWeek.SUNDAY)
        DataBackup(context, db, settings, name).export(Uri.fromFile(exported))

        settings.setPomodoro(PomodoroSettings(focusMinutes = 30))
        settings.setWeekStart(null)
        val backup = DataBackup(context, db, settings, name)
        backup.import(Uri.fromFile(exported))
        assertEquals(PomodoroSettings(focusMinutes = 48, autoStart = true), settings.pomodoro.value)
        assertEquals(DayOfWeek.SUNDAY, settings.weekStart.value)

        // The settings' table stays in the backup file, not in the app's database.
        db = open()
        db.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE name = 'backup_settings'").use {
            assertFalse(it.moveToFirst())
        }

        DataBackup(context, db, settings, name).undoImport()
        assertEquals(PomodoroSettings(focusMinutes = 30), settings.pomodoro.value)
        assertNull(settings.weekStart.value)
    }

    @Test
    fun aBackupWithoutSettingsLeavesThemAlone() = runBlocking<Unit> {
        HabitRepository(db).createHabit("Read")
        DataBackup(context, db, settings, name).export(Uri.fromFile(exported))
        // As made before backups carried settings.
        android.database.sqlite.SQLiteDatabase.openDatabase(exported.path, null, 0).use { it.execSQL("DROP TABLE backup_settings") }

        settings.setPomodoro(PomodoroSettings(focusMinutes = 50))
        DataBackup(context, db, settings, name).import(Uri.fromFile(exported))
        db = open()
        assertEquals(listOf("Read"), titles(db))
        assertEquals(PomodoroSettings(focusMinutes = 50), settings.pomodoro.value)
    }

    @Test
    fun aFileThatIsntABackupIsRefusedAndNothingChanges() = runBlocking<Unit> {
        HabitRepository(db).createHabit("Read")
        exported.writeText("not a database")
        val backup = DataBackup(context, db, settings, name)
        try {
            backup.import(Uri.fromFile(exported))
            fail("Imported a text file")
        } catch (e: DataBackup.BackupException) {
            assertEquals("That file isn't a backup from this app.", e.message)
        }
        assertEquals(listOf("Read"), titles(db))
        assertFalse(backup.beforeImport.exists())
    }

    @Test
    fun aBackupFromANewerVersionIsRefused() = runBlocking<Unit> {
        DataBackup(context, db, settings, name).export(Uri.fromFile(exported))
        android.database.sqlite.SQLiteDatabase.openDatabase(exported.path, null, 0).use { it.version = AppDatabase.VERSION + 1 }
        try {
            DataBackup(context, db, settings, name).import(Uri.fromFile(exported))
            fail("Imported a newer backup")
        } catch (e: DataBackup.BackupException) {
            assertTrue(e.message!!.contains("newer version"))
        }
    }
}
