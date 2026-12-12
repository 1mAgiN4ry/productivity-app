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
val ALL_MIGRATIONS: Array<Migration> = arrayOf()
