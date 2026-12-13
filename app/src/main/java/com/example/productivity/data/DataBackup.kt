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
 * back. Nothing leaves the phone unless they put the file somewhere themselves.
 *
 * An import replaces the database file, so the app must restart after one (see [restartApp]).
 * Before replacing anything it keeps the current data as [beforeImport], which "Undo last
 * import" puts back.
 */
class DataBackup(
    private val context: Context,
    private val db: AppDatabase,
    /** The database's file name; tests use their own. */
    private val name: String = AppDatabase.NAME,
) {

    private val databaseFile: File get() = context.getDatabasePath(name)

    /** What the app held before the last import, until the next one. */
    val beforeImport: File get() = File(context.filesDir, if (name == AppDatabase.NAME) "before-import.db" else "$name-before-import")

    /** Writes the database to [uri]. */
    suspend fun export(uri: Uri) = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Can't write there")
        out.use { stream -> snapshot { it.inputStream().use { input -> input.copyTo(stream) } } }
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
            replaceWith(incoming)
        } finally {
            incoming.delete()
        }
    }

    /** Puts back what the app held before the last import. The caller restarts the app. */
    suspend fun undoImport() = withContext(Dispatchers.IO) {
        val saved = beforeImport
        if (!saved.exists()) return@withContext
        check(saved)
        replaceWith(saved)
        saved.delete()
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
        private const val NOT_A_BACKUP = "That file isn't a backup from this app."

        /** Starts the app afresh, so everything reopens the replaced database. */
        fun restartApp(context: Context) {
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
            context.startActivity(android.content.Intent.makeRestartActivityTask(intent.component))
            Runtime.getRuntime().exit(0)
        }
    }
}
