package com.reevan.reevzhabitz.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration

/**
 * Schema history:
 * - v1: `habits`, `completions`, `app_settings`
 * - v2: `habits.days` (the weekdays a habit is due on, a mask; default 127 = every day, so every
 *   v1 habit stays due daily). Auto-migrated.
 * - v3: `habits.homePosition` (Habit Order). Auto-migrated; [SeedHomePositions] then numbers the
 *   habits in the order Home showed them, so nothing moves.
 * - v4: `habits.minimalDescription` (default "") and `completions.minimal` (default 0, so every
 *   earlier tick stays a full one) for minimal completion. Auto-migrated.
 * - v5: `categories` and `habits.categoryId` (null = no category, so every habit starts in none).
 *   Auto-migrated: a new table and a plain added column, so `habits` is never rebuilt (see
 *   [Category] for why there is no foreign key).
 * - v6: cloud sync — `uuid` on habits and categories, `dirty` on them and on completions, and
 *   `erased_rows` / `erased_completions` for deletions not yet sent. Hand-written:
 *   [MIGRATION_5_6] (each existing row needs its own uuid); still only added columns and tables.
 * - v7: `habits.monthDays` (default 0: by weekdays, as before) and `habits.pastSchedules`
 *   (default "": never changed), so a habit's days can be changed in Edit Habit — or be days of
 *   the month — without its past statistics shifting. Auto-migrated: two added columns.
 *
 * v1 has been on the phone, holding real habit history, since 2026-10-03: it is frozen. Never
 * edit it in place — every schema change is a version bump plus a migration here. Adding a
 * table, or a nullable column, is purely additive, so Room generates the migration from the
 * exported schemas in `app/schemas/` via `autoMigrations = [AutoMigration(from = n, to = n + 1)]`.
 * Never use fallbackToDestructiveMigration — logged habit history is not recoverable.
 */
@Database(
    entities = [
        Habit::class,
        Completion::class,
        AppSettings::class,
        Category::class,
        ErasedRow::class,
        ErasedCompletion::class,
    ],
    version = 7,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3, spec = SeedHomePositions::class),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 6, to = 7),
    ],
)
@TypeConverters(Converters::class)
abstract class HabitDatabase : RoomDatabase() {

    abstract fun habitDao(): HabitDao

    abstract fun completionDao(): CompletionDao

    abstract fun appSettingsDao(): AppSettingsDao

    abstract fun categoryDao(): CategoryDao

    abstract fun syncDao(): SyncDao

    companion object {
        private const val NAME = "reevz-habitz.db"

        @Volatile
        private var instance: HabitDatabase? = null

        fun getInstance(context: Context): HabitDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    HabitDatabase::class.java,
                    NAME,
                ).addMigrations(*MIGRATIONS).build().also { instance = it }
            }

        /** The hand-written migrations (the rest are auto-migrations, above). */
        val MIGRATIONS: Array<Migration> get() = arrayOf(MIGRATION_5_6)
    }
}
