package com.example.productivity.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.productivity.data.habits.HabitRepository
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        DataBackup(context, db, name).beforeImport.delete()
    }

    @Test
    fun anExportImportsBackAndTheImportCanBeUndone() = runBlocking<Unit> {
        HabitRepository(db).createHabit("Read")
        DataBackup(context, db, name).export(Uri.fromFile(exported))
        assertTrue(exported.length() > 0)

        // Changed after exporting: the import brings back the exported state.
        HabitRepository(db).createHabit("Stretch")
        val backup = DataBackup(context, db, name)
        backup.import(Uri.fromFile(exported))
        db = open()
        assertEquals(listOf("Read"), titles(db))
        assertTrue(backup.beforeImport.exists())

        DataBackup(context, db, name).undoImport()
        db = open()
        assertEquals(listOf("Read", "Stretch"), titles(db))
        assertFalse(backup.beforeImport.exists())
    }

    @Test
    fun aFileThatIsntABackupIsRefusedAndNothingChanges() = runBlocking<Unit> {
        HabitRepository(db).createHabit("Read")
        exported.writeText("not a database")
        val backup = DataBackup(context, db, name)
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
        DataBackup(context, db, name).export(Uri.fromFile(exported))
        android.database.sqlite.SQLiteDatabase.openDatabase(exported.path, null, 0).use { it.version = AppDatabase.VERSION + 1 }
        try {
            DataBackup(context, db, name).import(Uri.fromFile(exported))
            fail("Imported a newer backup")
        } catch (e: DataBackup.BackupException) {
            assertTrue(e.message!!.contains("newer version"))
        }
    }
}
