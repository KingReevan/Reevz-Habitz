package com.reevan.reevzhabitz.data

import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v2 → v3 adds `habits.homePosition` (Habit Order). Room adds the column; this then numbers every
 * habit in the order Home showed it just before — the sort the user last picked with Home's old
 * sort button, A to Z if they never touched it — so Home looks exactly the same after the update
 * until a new order is saved.
 *
 * The orders are spelled out here rather than borrowed from the app, because they must stay what
 * the sort button did then, whatever the app's own ordering becomes later.
 */
class SeedHomePositions : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        val sort = connection.prepare("SELECT homeSort FROM app_settings WHERE id = 1").use {
            if (it.step()) it.getText(0) else null
        }
        val habits = connection.prepare("SELECT id, name, createdAt FROM habits").use {
            buildList { while (it.step()) add(Row(it.getLong(0), it.getText(1), it.getLong(2))) }
        }
        val order = when (sort) {
            "NEWEST_FIRST" -> compareByDescending<Row> { it.createdAt }
            "OLDEST_FIRST" -> compareBy { it.createdAt }
            else -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        }.thenBy { it.id }
        connection.prepare("UPDATE habits SET homePosition = ? WHERE id = ?").use { update ->
            habits.sortedWith(order).forEachIndexed { position, habit ->
                update.bindLong(1, position.toLong())
                update.bindLong(2, habit.id)
                update.step()
                update.reset()
            }
        }
    }

    private class Row(val id: Long, val name: String, val createdAt: Long)
}

/**
 * v5 → v6, for cloud sync: every habit and category gets a uuid (its id on every device and in
 * the cloud) and every habit, category and tick a count of changes not yet sent (`dirty`, 0), and
 * two small tables hold deletions waiting to be sent (see [ErasedRow]).
 *
 * Hand-written because each existing row needs a uuid of its own before the unique index on it can
 * be built, which an auto-migration can't do. Only ADD COLUMN, UPDATE and new tables: `habits`,
 * which `completions` cascades from, is never rebuilt, so no tick is ever at risk. Pinned by
 * MigrationTest against a real v5 file.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `habits` ADD COLUMN `uuid` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `habits` ADD COLUMN `dirty` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `categories` ADD COLUMN `uuid` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `categories` ADD COLUMN `dirty` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `completions` ADD COLUMN `dirty` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE `habits` SET `uuid` = $RANDOM_UUID")
        db.execSQL("UPDATE `categories` SET `uuid` = $RANDOM_UUID")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_habits_uuid` ON `habits` (`uuid`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_uuid` ON `categories` (`uuid`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `erased_rows` (`uuid` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                "PRIMARY KEY(`uuid`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `erased_completions` (`habitId` INTEGER NOT NULL, " +
                "`date` INTEGER NOT NULL, PRIMARY KEY(`habitId`, `date`), FOREIGN KEY(`habitId`) " +
                "REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
    }
}

/** A version-4 UUID from SQLite's randomness, made afresh for each row (as in Reevz Actz). */
private const val RANDOM_UUID = "lower(hex(randomblob(4)) || '-' || hex(randomblob(2)) || '-4' || " +
    "substr(hex(randomblob(2)), 2) || '-' || substr('89ab', 1 + (abs(random()) % 4), 1) || " +
    "substr(hex(randomblob(2)), 2) || '-' || hex(randomblob(6)))"
