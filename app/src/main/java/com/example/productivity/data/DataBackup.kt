package com.example.productivity.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Local backups: the whole database (habits and tasks) copied to a file the user picks, and
 * back. Nothing leaves the phone unless they put the file somewhere themselves. The file also
 * carries the [AppSettings], in a table of its own that is taken out again on import; a backup
 * from before settings were included leaves them as they are.
 *
 * An import replaces the database file, so the app must restart after one (see [restartApp]).
 * Before replacing anything it keeps the current data and settings as [beforeImport], which
 * "Undo last import" puts back.
 */
class DataBackup(
    private val context: Context,
    private val db: AppDatabase,
    private val settings: AppSettings,
    /** The database's file name; tests use their own. */
    private val name: String = AppDatabase.NAME,
) {

    private val databaseFile: File get() = context.getDatabasePath(name)

    /** What the app held before the last import, until the next one. */
    val beforeImport: File get() = File(context.filesDir, if (name == AppDatabase.NAME) "before-import.db" else "$name-before-import")

    /** Writes the database, with the settings, to [uri]. */
    suspend fun export(uri: Uri) = withContext(Dispatchers.IO) {
        val outgoing = File(context.cacheDir, "export.db")
        try {
            snapshot { it.copyTo(outgoing, overwrite = true) }
            putSettings(outgoing)
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Can't write there")
            out.use { stream -> outgoing.inputStream().use { it.copyTo(stream) } }
        } finally {
            deleteWithSidecars(outgoing)
        }
    }

    /**
     * Checks [uri] is a backup this version can open, keeps the current data as [beforeImport],
     * then puts the backup in place. The caller restarts the app straight after.
     */
    suspend fun import(uri: Uri) = withContext(Dispatchers.IO) {
        val incoming = File(context.cacheDir, "import.db")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Can't read that file")
            input.use { stream -> incoming.outputStream().use { stream.copyTo(it) } }
            check(incoming)
            snapshot { it.copyTo(beforeImport, overwrite = true) }
            putSettings(beforeImport)
            val incomingSettings = takeSettings(incoming)
            replaceWith(incoming)
            incomingSettings?.let(settings::restoreBackup)
        } finally {
            deleteWithSidecars(incoming)
        }
    }

    /** Puts back what the app held before the last import. The caller restarts the app. */
    suspend fun undoImport() = withContext(Dispatchers.IO) {
        val saved = beforeImport
        if (!saved.exists()) return@withContext
        check(saved)
        val savedSettings = takeSettings(saved)
        replaceWith(saved)
        savedSettings?.let(settings::restoreBackup)
        deleteWithSidecars(saved)
    }

    /**
     * Runs [read] on a consistent copy of the database file: recent changes are first moved
     * out of the write-ahead log, and writes are held off while it reads.
     */
    private fun <T> snapshot(read: (File) -> T): T {
        val sqlite = db.openHelper.writableDatabase
        repeat(5) {
            sqlite.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            sqlite.beginTransaction()
            try {
                // A write that landed between the checkpoint and the transaction is still in
                // the log, not the file: go round again.
                val wal = File(databaseFile.path + "-wal")
                if (!wal.exists() || wal.length() == 0L) return read(databaseFile)
            } finally {
                sqlite.endTransaction()
            }
        }
        throw IOException("The app kept writing; try again")
    }

    /** Adds the current settings to [file], a copy of the database. */
    private fun putSettings(file: File) = openCopy(file).use { copy ->
        copy.beginTransaction()
        try {
            copy.execSQL("CREATE TABLE IF NOT EXISTS $SETTINGS_TABLE (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)")
            copy.execSQL("DELETE FROM $SETTINGS_TABLE")
            for ((key, value) in settings.toBackup()) {
                copy.execSQL("INSERT INTO $SETTINGS_TABLE (key, value) VALUES (?, ?)", arrayOf(key, value))
            }
            copy.setTransactionSuccessful()
        } finally {
            copy.endTransaction()
        }
    }

    /**
     * Reads the settings out of [file] and removes their table, so only the app's own tables go
     * into place. Null for a backup made before settings were included.
     */
    private fun takeSettings(file: File): Map<String, String>? = openCopy(file).use { copy ->
        val exists = copy.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?", arrayOf(SETTINGS_TABLE),
        ).use { it.moveToFirst() }
        if (!exists) return@use null
        val values = copy.rawQuery("SELECT key, value FROM $SETTINGS_TABLE", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) }
        }
        copy.execSQL("DROP TABLE $SETTINGS_TABLE")
        values
    }

    /**
     * Opens a loose copy of the database for writing, out of write-ahead logging so that every
     * change is in the file itself once it closes.
     */
    private fun openCopy(file: File): SQLiteDatabase =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).apply { disableWriteAheadLogging() }

    private fun deleteWithSidecars(file: File) {
        for (suffix in listOf("", "-wal", "-shm", "-journal")) File(file.path + suffix).delete()
    }

    private fun replaceWith(file: File) {
        db.close()
        for (suffix in listOf("", "-wal", "-shm", "-journal")) File(databaseFile.path + suffix).delete()
        file.copyTo(databaseFile, overwrite = true)
    }

    /** Throws [BackupException] unless [file] is a database from this app that this version can open. */
    private fun check(file: File) {
        val version = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { backup ->
                val tables = backup.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0)) }
                }
                if ("room_master_table" !in tables || "tasks" !in tables) throw BackupException(NOT_A_BACKUP)
                val ok = backup.rawQuery("PRAGMA quick_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }
                if (!ok) throw BackupException("That backup is damaged.")
                backup.version
            }
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException(NOT_A_BACKUP)
        }
        if (version > AppDatabase.VERSION) throw BackupException("That backup is from a newer version of the app. Update the app first.")
        if (version < 1) throw BackupException(NOT_A_BACKUP)
    }

    class BackupException(message: String) : IOException(message)

    companion object {
        /** The settings' table inside a backup file; never in the app's own database. */
        private const val SETTINGS_TABLE = "backup_settings"
        private const val NOT_A_BACKUP = "That file isn't a backup from this app."

        /** Starts the app afresh, so everything reopens the replaced database. */
        fun restartApp(context: Context) {
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
            context.startActivity(android.content.Intent.makeRestartActivityTask(intent.component))
            Runtime.getRuntime().exit(0)
        }
    }
}
