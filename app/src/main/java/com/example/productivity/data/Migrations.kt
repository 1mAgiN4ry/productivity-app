package com.example.productivity.data

import androidx.room.migration.Migration

/**
 * Hand-written migrations, oldest first. Users' data must survive every app update, so the
 * database is never wiped to get to a new schema.
 *
 * To change the schema:
 * 1. Change the entities and bump `version` in [AppDatabase].
 * 2. Build: Room writes the new schema to `app/schemas/.../<version>.json`. Commit it, and
 *    never edit an older one; [MigrationTest] migrates from them.
 * 3. Add the step from the previous version:
 *    - Simple changes (new table, new nullable or defaulted column) can be an auto-migration:
 *      `autoMigrations = [AutoMigration(from = 1, to = 2)]` on [AppDatabase]. Renames and
 *      deletions also need an `AutoMigrationSpec`.
 *    - Anything else goes here, e.g.
 *      `val MIGRATION_1_2 = Migration(1, 2) { db -> db.execSQL("ALTER TABLE ...") }`,
 *      added to [ALL_MIGRATIONS].
 * 4. Run MigrationTest (`./gradlew connectedDebugAndroidTest`). Add a case there if the step
 *    transforms existing rows.
 */
/**
 * Habits gain checkpoints (several ticks a day, e.g. brush, brush, floss) and dated setups
 * (schedule and minimum). Each existing habit gets one untitled checkpoint, with the same id as
 * the habit so its ticks can move straight across, and a daily setup needing one tick: exactly
 * how it behaved before.
 */
val MIGRATION_3_4 = Migration(3, 4) { db ->
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS `habit_checkpoints` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`habitId` INTEGER NOT NULL, `title` TEXT, `position` INTEGER NOT NULL, `addedOn` INTEGER NOT NULL, " +
            "`removedOn` INTEGER, FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_checkpoints_habitId` ON `habit_checkpoints` (`habitId`)")
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS `habit_setups` (`habitId` INTEGER NOT NULL, `startsOn` INTEGER NOT NULL, " +
            "`days` INTEGER NOT NULL, `timesPerWeek` INTEGER NOT NULL, `minimum` INTEGER NOT NULL, " +
            "PRIMARY KEY(`habitId`, `startsOn`), " +
            "FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
    )
    // Epoch day 0 is HabitRepository.BEGINNING; 127 is every day of the week.
    db.execSQL(
        "INSERT INTO habit_checkpoints (id, habitId, title, position, addedOn, removedOn) " +
            "SELECT id, id, NULL, 0, 0, NULL FROM habits"
    )
    db.execSQL(
        "INSERT INTO habit_setups (habitId, startsOn, days, timesPerWeek, minimum) " +
            "SELECT id, 0, 127, 0, 1 FROM habits"
    )
    // Ticks now belong to a checkpoint rather than a habit.
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS `habit_checks_new` (`checkpointId` INTEGER NOT NULL, `date` INTEGER NOT NULL, " +
            "PRIMARY KEY(`checkpointId`, `date`), " +
            "FOREIGN KEY(`checkpointId`) REFERENCES `habit_checkpoints`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
    )
    db.execSQL("INSERT INTO habit_checks_new (checkpointId, date) SELECT habitId, date FROM habit_checks")
    db.execSQL("DROP TABLE habit_checks")
    db.execSQL("ALTER TABLE habit_checks_new RENAME TO habit_checks")
}

val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_3_4)
