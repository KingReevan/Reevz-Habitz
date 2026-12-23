package com.reevan.reevzhabitz

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.data.HabitDatabase
import com.reevan.reevzhabitz.data.HomeSort
import com.reevan.reevzhabitz.data.PastSchedule
import com.reevan.reevzhabitz.data.Schedule
import com.reevan.reevzhabitz.data.ThemeMode
import com.reevan.reevzhabitz.data.Weekdays
import com.reevan.reevzhabitz.data.schedule
import com.reevan.reevzhabitz.ui.common.HomePositionOrder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

/**
 * Upgrades old databases — v1, on the phone from 2026-10-03, v2 and v3, from 2026-11-10, v4, from
 * 2026-12-07, v5, from 2026-12-12 — to the current schema through the app's real migrations, and
 * checks no habit, tick, category or setting is lost on the way, that Home keeps showing habits in
 * the same order, that every old tick stays a full one, that every habit starts in no category,
 * and that every habit and category gets a sync id of its own, with nothing yet waiting to go up.
 *
 * The old tables are built from the SQL in `app/schemas/.../<n>.json`, copied here: old versions
 * are frozen, so it never changes. Room checks the upgraded schema against the current one when it
 * opens the file, so a migration that left something out fails here too.
 *
 * Uses its own file name, never the app's real database.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val day = LocalDate.of(2026, 10, 3)
    private val start = day.toEpochDay()

    @Before
    @After
    fun deleteFile() {
        context.deleteDatabase(NAME)
    }

    private fun create(version: Int, schema: List<String>, fill: SQLiteDatabase.() -> Unit) {
        context.openOrCreateDatabase(NAME, Context.MODE_PRIVATE, null).use { old ->
            schema.forEach(old::execSQL)
            old.fill()
            old.version = version
        }
    }

    /** Every tick in the migrated file that is marked minimal. */
    private fun minimalTicks(db: HabitDatabase): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM completions WHERE minimal = 1")
            .use {
                it.moveToFirst()
                it.getInt(0)
            }

    /** Every habit in the migrated file that is in a category. */
    private fun categorisedHabits(db: HabitDatabase): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM habits WHERE categoryId IS NOT NULL")
            .use {
                it.moveToFirst()
                it.getInt(0)
            }

    private fun <T> open(check: suspend (HabitDatabase) -> T): T {
        val db = Room.databaseBuilder(context, HabitDatabase::class.java, NAME)
            .addMigrations(*HabitDatabase.MIGRATIONS)
            .build()
        try {
            return runBlocking { check(db) }
        } finally {
            db.close()
        }
    }

    /** The names on Home's order, from the migrated habits' places. */
    private suspend fun homeOrder(db: HabitDatabase) =
        db.habitDao().observeActive().first().sortedWith(HomePositionOrder).map { it.name }

    @Test
    fun v1ToCurrent_keepsEveryHabitTickAndSetting_dueDaily_inTheSameOrder() {
        create(1, V1_SCHEMA) {
            execSQL(
                "INSERT INTO habits (id, name, description, colorKey, iconKey, startDate, " +
                    "createdAt, deletedOn) VALUES " +
                    "(1, 'Read', 'Ten pages.', 'teal', 'book', $start, 1000, NULL), " +
                    "(2, 'Old', 'Gone.', 'coral', 'run', $start, 2000, ${start + 5}), " +
                    "(3, 'Walk', 'Outside.', 'sky', 'walk', $start, 3000, NULL)",
            )
            execSQL(
                "INSERT INTO completions (habitId, date) VALUES " +
                    "(1, $start), (1, ${start + 1}), (2, $start)",
            )
            execSQL(
                "INSERT INTO app_settings (id, themeMode, homeSort) " +
                    "VALUES (1, 'TOKYO_NIGHT', 'NEWEST_FIRST')",
            )
        }

        open { db ->
            val read = db.habitDao().getById(1)!!
            assertEquals("Read", read.name)
            assertEquals("Ten pages.", read.description)
            assertEquals("teal", read.colorKey)
            assertEquals("book", read.iconKey)
            assertEquals(day, read.startDate)
            assertEquals(1000L, read.createdAt)
            assertEquals(Weekdays.EveryDay, read.days)
            val old = db.habitDao().getById(2)!!
            assertEquals(day.plusDays(5), old.deletedOn)
            assertEquals(Weekdays.EveryDay, old.days)

            assertEquals(
                listOf(day, day.plusDays(1)),
                db.completionDao().observeDatesFor(1).first().sorted(),
            )
            assertEquals(listOf(day), db.completionDao().observeDatesFor(2).first())
            assertEquals(0, minimalTicks(db))
            assertEquals("", read.minimalDescription)

            // Still on Home every day of the week, with its ticks.
            (0L..6L).forEach { offset ->
                val due = db.habitDao().observeDueOn(day.plusDays(offset)).first()
                assertEquals(setOf(1L, 3L), due.map { it.habit.id }.toSet())
            }
            assertTrue(db.habitDao().observeDueOn(day).first().first { it.habit.id == 1L }.done)
            // Newest first, as the old sort button was set.
            assertEquals(listOf("Walk", "Read"), homeOrder(db))

            val settings = db.appSettingsDao().observe().first()!!
            assertEquals(ThemeMode.TOKYO_NIGHT, settings.themeMode)
            assertEquals(HomeSort.NEWEST_FIRST, settings.homeSort)
            assertEquals(CURRENT_VERSION, db.openHelper.readableDatabase.version)
        }
    }

    @Test
    fun v2ToCurrent_keepsDaysAndTicks_andNumbersHabitsInTheOrderHomeShowed() {
        val mondays = Weekdays.toMask(setOf(DayOfWeek.MONDAY))
        create(2, V2_SCHEMA) {
            execSQL(
                "INSERT INTO habits (id, name, description, colorKey, iconKey, startDate, " +
                    "createdAt, deletedOn, days) VALUES " +
                    "(1, 'Chess', 'Two games.', 'teal', 'chess', $start, 3000, NULL, 127), " +
                    "(2, 'Walk', 'Outside.', 'sky', 'walk', $start, 1000, NULL, $mondays), " +
                    "(3, 'Read', 'Ten pages.', 'coral', 'book', $start, 2000, NULL, 127)",
            )
            execSQL("INSERT INTO completions (habitId, date) VALUES (1, $start), (3, $start)")
            // The phone's setting: oldest first.
            execSQL(
                "INSERT INTO app_settings (id, themeMode, homeSort) " +
                    "VALUES (1, 'TOKYO_NIGHT', 'OLDEST_FIRST')",
            )
        }

        open { db ->
            assertEquals(listOf("Walk", "Read", "Chess"), homeOrder(db))
            // Walk (oldest) 0, Read 1, Chess (newest) 2 — listed here by id.
            assertEquals(listOf(2, 0, 1), listOf(1L, 2L, 3L).map { db.habitDao().getById(it)!!.homePosition })
            assertEquals(setOf(DayOfWeek.MONDAY), db.habitDao().getById(2)!!.days)
            assertEquals(listOf(day), db.completionDao().observeDatesFor(1).first())
            assertEquals(listOf(day), db.completionDao().observeDatesFor(3).first())
            assertEquals(HomeSort.OLDEST_FIRST, db.appSettingsDao().get()!!.homeSort)
            assertEquals(0, minimalTicks(db))
            assertEquals(CURRENT_VERSION, db.openHelper.readableDatabase.version)
        }
    }

    @Test
    fun v3ToCurrent_keepsEverything_everyTickStaysFull_andNoHabitHasAMinimalVersionYet() {
        val fridays = Weekdays.toMask(setOf(DayOfWeek.FRIDAY))
        create(3, V3_SCHEMA) {
            execSQL(
                "INSERT INTO habits (id, name, description, colorKey, iconKey, startDate, " +
                    "createdAt, deletedOn, days, homePosition) VALUES " +
                    "(1, 'Read', 'Ten pages.', 'teal', 'book', $start, 1000, NULL, 127, 1), " +
                    "(2, 'Juggle', 'Twelve minutes.', 'sky', 'ball', $start, 2000, NULL, $fridays, 0), " +
                    "(3, 'Old', 'Gone.', 'coral', 'run', $start, 3000, ${start + 3}, 127, 2)",
            )
            execSQL(
                "INSERT INTO completions (habitId, date) VALUES " +
                    "(1, $start), (1, ${start + 1}), (2, $start), (3, $start)",
            )
            execSQL(
                "INSERT INTO app_settings (id, themeMode, homeSort) " +
                    "VALUES (1, 'TOKYO_NIGHT', 'OLDEST_FIRST')",
            )
        }

        open { db ->
            assertEquals(listOf("Juggle", "Read"), homeOrder(db))
            val juggle = db.habitDao().getById(2)!!
            assertEquals("Twelve minutes.", juggle.description)
            assertEquals(setOf(DayOfWeek.FRIDAY), juggle.days)
            assertEquals(0, juggle.homePosition)
            assertEquals(day.plusDays(3), db.habitDao().getById(3)!!.deletedOn)
            listOf(1L, 2L, 3L).forEach { assertEquals("", db.habitDao().getById(it)!!.minimalDescription) }
            assertEquals(0, categorisedHabits(db))

            assertEquals(
                listOf(day, day.plusDays(1)),
                db.completionDao().observeDatesFor(1).first().sorted(),
            )
            assertEquals(listOf(day), db.completionDao().observeDatesFor(3).first())
            assertEquals(0, minimalTicks(db))
            // Home sees them as full ticks, with a whole month of minimal ones to come.
            val read = db.habitDao().observeDueOn(day).first().single { it.habit.id == 1L }
            assertTrue(read.done)
            assertEquals(false, read.minimal)
            assertEquals(0, read.minimalUsed)

            val settings = db.appSettingsDao().get()!!
            assertEquals(ThemeMode.TOKYO_NIGHT, settings.themeMode)
            assertEquals(HomeSort.OLDEST_FIRST, settings.homeSort)
            assertEquals(CURRENT_VERSION, db.openHelper.readableDatabase.version)
        }
    }

    @Test
    fun v2ToCurrent_sortNeverPicked_numbersHabitsAToZ_ignoringCase() {
        create(2, V2_SCHEMA) {
            execSQL(
                "INSERT INTO habits (id, name, description, colorKey, iconKey, startDate, " +
                    "createdAt, deletedOn, days) VALUES " +
                    "(1, 'walk', 'Outside.', 'sky', 'walk', $start, 1000, NULL, 127), " +
                    "(2, 'Chess', 'Two games.', 'teal', 'chess', $start, 3000, NULL, 127), " +
                    "(3, 'Read', 'Ten pages.', 'coral', 'book', $start, 2000, NULL, 127)",
            )
            // No settings row: the sort button was never touched.
        }

        open { db -> assertEquals(listOf("Chess", "Read", "walk"), homeOrder(db)) }
    }

    @Test
    fun v4ToCurrent_keepsEverything_minimalTicksToo_andNoHabitIsInACategoryYet() {
        val fridays = Weekdays.toMask(setOf(DayOfWeek.FRIDAY))
        create(4, V4_SCHEMA) {
            execSQL(
                "INSERT INTO habits (id, name, description, colorKey, iconKey, startDate, " +
                    "createdAt, deletedOn, days, homePosition, minimalDescription) VALUES " +
                    "(1, 'Read', 'Ten pages.', 'teal', 'book', $start, 1000, NULL, 127, 1, 'Two pages.'), " +
                    "(2, 'Juggle', 'Twelve minutes.', 'sky', 'ball', $start, 2000, NULL, $fridays, 0, ''), " +
                    "(3, 'Old', 'Gone.', 'coral', 'run', $start, 3000, ${start + 3}, 127, 2, 'A bit.')",
            )
            execSQL(
                "INSERT INTO completions (habitId, date, minimal) VALUES " +
                    "(1, $start, 0), (1, ${start + 1}, 1), (2, $start, 0), (3, $start, 1)",
            )
            execSQL(
                "INSERT INTO app_settings (id, themeMode, homeSort) " +
                    "VALUES (1, 'TOKYO_NIGHT', 'OLDEST_FIRST')",
            )
        }

        open { db ->
            assertEquals(listOf("Juggle", "Read"), homeOrder(db))
            val read = db.habitDao().getById(1)!!
            assertEquals("Two pages.", read.minimalDescription)
            assertEquals(setOf(DayOfWeek.FRIDAY), db.habitDao().getById(2)!!.days)
            assertEquals(day.plusDays(3), db.habitDao().getById(3)!!.deletedOn)
            listOf(1L, 2L, 3L).forEach { assertNull(db.habitDao().getById(it)!!.categoryId) }

            assertEquals(
                listOf(day, day.plusDays(1)),
                db.completionDao().observeDatesFor(1).first().sorted(),
            )
            assertEquals(2, minimalTicks(db))
            assertEquals(
                listOf(day.plusDays(1)),
                db.completionDao().observeFor(1).first().filter { it.minimal }.map { it.date },
            )
            // The new table is there, empty, and works.
            assertEquals(emptyList<Any>(), db.categoryDao().observeAll().first())
            val cardio = db.categoryDao().create(
                Category(name = "Cardio", colorKey = "coral", iconKey = "run"),
                listOf(2L),
            )
            assertEquals(cardio, db.habitDao().getById(2)!!.categoryId)

            val settings = db.appSettingsDao().get()!!
            assertEquals(ThemeMode.TOKYO_NIGHT, settings.themeMode)
            assertEquals(HomeSort.OLDEST_FIRST, settings.homeSort)
            assertEquals(CURRENT_VERSION, db.openHelper.readableDatabase.version)
        }
    }

    @Test
    fun v5ToCurrent_keepsEverything_andGivesEachHabitAndCategoryASyncIdOfItsOwn() {
        create(5, V5_SCHEMA) {
            execSQL(
                "INSERT INTO categories (id, name, colorKey, iconKey) VALUES " +
                    "(1, 'Cardio', 'coral', 'run'), (2, 'General Knowledge', 'sky', 'book')",
            )
            execSQL(
                "INSERT INTO habits (id, name, description, colorKey, iconKey, startDate, " +
                    "createdAt, deletedOn, days, homePosition, minimalDescription, categoryId) VALUES " +
                    "(1, 'Read', 'Ten pages.', 'teal', 'book', $start, 1000, NULL, 127, 1, 'Two pages.', 2), " +
                    "(2, 'Walk', 'Twelve minutes.', 'sky', 'walk', $start, 2000, NULL, 127, 0, 'Five.', 1), " +
                    "(3, 'Old', 'Gone.', 'coral', 'run', $start, 3000, ${start + 3}, 127, 2, 'A bit.', NULL)",
            )
            execSQL(
                "INSERT INTO completions (habitId, date, minimal) VALUES " +
                    "(1, $start, 0), (1, ${start + 1}, 1), (2, $start, 0), (3, $start, 1)",
            )
            execSQL(
                "INSERT INTO app_settings (id, themeMode, homeSort) " +
                    "VALUES (1, 'TOKYO_NIGHT', 'OLDEST_FIRST')",
            )
        }

        open { db ->
            assertEquals(listOf("Walk", "Read"), homeOrder(db))
            val habits = listOf(1L, 2L, 3L).map { db.habitDao().getById(it)!! }
            assertEquals(listOf(2L, 1L, null), habits.map { it.categoryId })
            assertEquals(day.plusDays(3), habits[2].deletedOn)
            assertEquals(listOf("Two pages.", "Five.", "A bit."), habits.map { it.minimalDescription })
            val categories = db.categoryDao().observeAll().first()
            assertEquals(listOf("Cardio", "General Knowledge"), categories.map { it.name })

            // A real, random (version 4) uuid each, none the same; nothing waiting to go up yet —
            // signing in sends everything.
            val ids = habits.map { it.uuid } + categories.map { it.uuid }
            ids.forEach { assertEquals(4, UUID.fromString(it).version()) }
            assertEquals(ids.size, ids.toSet().size)
            assertEquals(0, db.syncDao().observeUnsynced().first())
            db.syncDao().markAllUnsynced()
            assertEquals(3 + 2 + 4, db.syncDao().observeUnsynced().first())

            assertEquals(
                listOf(day, day.plusDays(1)),
                db.completionDao().observeDatesFor(1).first().sorted(),
            )
            assertEquals(2, minimalTicks(db))
            val settings = db.appSettingsDao().get()!!
            assertEquals(ThemeMode.TOKYO_NIGHT, settings.themeMode)
            assertEquals(HomeSort.OLDEST_FIRST, settings.homeSort)
            assertEquals(CURRENT_VERSION, db.openHelper.readableDatabase.version)

            // Deleting still works, and is remembered for the cloud.
            db.habitDao().remove(listOf(3L), keepStats = false, today = day.plusDays(5))
            assertEquals(listOf(habits[2].uuid), db.syncDao().erased("habit"))
        }
    }

    @Test
    fun v6ToCurrent_keepsEverything_andEveryHabitKeepsItsWeekdaysWithNoPastSchedule() {
        // 3 Oct 2026 is a Saturday: the 5th a Monday, the 8th a Thursday.
        create(6, V6_SCHEMA) {
            execSQL(
                "INSERT INTO categories (id, name, colorKey, iconKey, uuid, dirty) VALUES " +
                    "(1, 'Cardio', 'coral', 'run', 'c-1', 0)",
            )
            execSQL(
                "INSERT INTO habits (id, name, description, colorKey, iconKey, startDate, createdAt, " +
                    "deletedOn, days, homePosition, minimalDescription, categoryId, uuid, dirty) VALUES " +
                    "(1, 'Pushups', 'Three sets.', 'red', 'dumbbell', $start, 1000, NULL, 9, 0, 'One set.', 1, 'h-1', 0), " +
                    "(2, 'Read', 'Ten pages.', 'teal', 'book', $start, 2000, NULL, 127, 1, 'Two.', NULL, 'h-2', 1)",
            )
            execSQL(
                "INSERT INTO completions (habitId, date, minimal, dirty) VALUES " +
                    "(1, ${start + 2}, 0, 0), (2, $start, 1, 0), (2, ${start + 1}, 0, 1)",
            )
            execSQL("INSERT INTO erased_rows (uuid, kind) VALUES ('h-gone', 'habit')")
            execSQL("INSERT INTO app_settings (id, themeMode, homeSort) VALUES (1, 'LIGHT', 'ALPHABETICAL')")
        }

        open { db ->
            val pushups = db.habitDao().getById(1)!!
            assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), pushups.days)
            assertEquals(emptySet<Int>(), pushups.monthDays)
            assertEquals(emptyList<PastSchedule>(), pushups.pastSchedules)
            assertEquals(Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)), pushups.schedule)
            assertEquals(Schedule.EveryDay, db.habitDao().getById(2)!!.schedule)
            assertEquals(listOf("h-1", "h-2"), listOf(pushups.uuid, db.habitDao().getById(2)!!.uuid))
            assertEquals(1L, pushups.categoryId)
            // Due on its weekdays, as before: Home on Monday the 5th has both, Tuesday only Read.
            assertEquals(
                listOf("Pushups", "Read"),
                db.habitDao().observeDueOn(day.plusDays(2)).first().map { it.habit.name }.sorted(),
            )
            assertEquals(listOf("Read"), db.habitDao().observeDueOn(day.plusDays(3)).first().map { it.habit.name })
            // What was waiting to go up still is, and nothing more: the habit, the tick, the erased row.
            assertEquals(3, db.syncDao().observeUnsynced().first())
            assertEquals(listOf("h-gone"), db.syncDao().erased("habit"))
            assertEquals(1, minimalTicks(db))
            assertEquals(ThemeMode.LIGHT, db.appSettingsDao().get()!!.themeMode)
            assertEquals(CURRENT_VERSION, db.openHelper.readableDatabase.version)

            // Its days can now change; the days before keep the old ones.
            db.habitDao().changeSchedule(1, Schedule.Weekly(setOf(DayOfWeek.TUESDAY)), today = day.plusDays(4))
            val changed = db.habitDao().getById(1)!!
            assertEquals(
                listOf(PastSchedule(day.plusDays(3), Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)))),
                changed.pastSchedules,
            )
            assertEquals(1, changed.dirty)
        }
    }

    private companion object {
        const val NAME = "migration-test.db"
        const val CURRENT_VERSION = 7

        val ROOM_MASTER = "CREATE TABLE IF NOT EXISTS room_master_table " +
            "(id INTEGER PRIMARY KEY,identity_hash TEXT)"
        val COMPLETIONS = "CREATE TABLE IF NOT EXISTS `completions` (`habitId` INTEGER NOT NULL, " +
            "`date` INTEGER NOT NULL, PRIMARY KEY(`habitId`, `date`), FOREIGN KEY(`habitId`) " +
            "REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        val APP_SETTINGS = "CREATE TABLE IF NOT EXISTS `app_settings` (`id` INTEGER NOT NULL, " +
            "`themeMode` TEXT NOT NULL, `homeSort` TEXT NOT NULL, PRIMARY KEY(`id`))"

        /** v1 exactly as `app/schemas/com.reevan.reevzhabitz.data.HabitDatabase/1.json` has it. */
        val V1_SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `description` TEXT NOT NULL, `colorKey` TEXT NOT NULL, " +
                "`iconKey` TEXT NOT NULL, `startDate` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `deletedOn` INTEGER)",
            COMPLETIONS,
            APP_SETTINGS,
            ROOM_MASTER,
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, 'bba597cb4061736668f6001ddb4ab61a')",
        )

        /** v2 exactly as `app/schemas/com.reevan.reevzhabitz.data.HabitDatabase/2.json` has it. */
        val V2_SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `description` TEXT NOT NULL, `colorKey` TEXT NOT NULL, " +
                "`iconKey` TEXT NOT NULL, `startDate` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `deletedOn` INTEGER, " +
                "`days` INTEGER NOT NULL DEFAULT 127)",
            COMPLETIONS,
            APP_SETTINGS,
            ROOM_MASTER,
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, 'cc665dc272684d1fef2bf9f17ef25822')",
        )

        /** v3 exactly as `app/schemas/com.reevan.reevzhabitz.data.HabitDatabase/3.json` has it. */
        val V3_SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `description` TEXT NOT NULL, `colorKey` TEXT NOT NULL, " +
                "`iconKey` TEXT NOT NULL, `startDate` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `deletedOn` INTEGER, " +
                "`days` INTEGER NOT NULL DEFAULT 127, `homePosition` INTEGER NOT NULL DEFAULT 0)",
            COMPLETIONS,
            APP_SETTINGS,
            ROOM_MASTER,
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '41f1bae06d6e05e2d0204e48cce812e8')",
        )

        /** v4 exactly as `app/schemas/com.reevan.reevzhabitz.data.HabitDatabase/4.json` has it. */
        val V4_SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `description` TEXT NOT NULL, `colorKey` TEXT NOT NULL, " +
                "`iconKey` TEXT NOT NULL, `startDate` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `deletedOn` INTEGER, " +
                "`days` INTEGER NOT NULL DEFAULT 127, `homePosition` INTEGER NOT NULL DEFAULT 0, " +
                "`minimalDescription` TEXT NOT NULL DEFAULT '')",
            "CREATE TABLE IF NOT EXISTS `completions` (`habitId` INTEGER NOT NULL, " +
                "`date` INTEGER NOT NULL, `minimal` INTEGER NOT NULL DEFAULT 0, " +
                "PRIMARY KEY(`habitId`, `date`), FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
            APP_SETTINGS,
            ROOM_MASTER,
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '31b8e1ce3ac381f8dcc441244a29c2d3')",
        )

        /** v6 exactly as `app/schemas/com.reevan.reevzhabitz.data.HabitDatabase/6.json` has it. */
        val V6_SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `description` TEXT NOT NULL, `colorKey` TEXT NOT NULL, `iconKey` " +
                "TEXT NOT NULL, `startDate` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `deletedOn` " +
                "INTEGER, `days` INTEGER NOT NULL DEFAULT 127, `homePosition` INTEGER NOT NULL DEFAULT 0, " +
                "`minimalDescription` TEXT NOT NULL DEFAULT '', `categoryId` INTEGER, `uuid` TEXT NOT " +
                "NULL DEFAULT '', `dirty` INTEGER NOT NULL DEFAULT 0)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_habits_uuid` ON `habits` (`uuid`)",
            "CREATE TABLE IF NOT EXISTS `completions` (`habitId` INTEGER NOT NULL, `date` INTEGER NOT " +
                "NULL, `minimal` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 0, PRIMARY " +
                "KEY(`habitId`, `date`), FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO " +
                "ACTION ON DELETE CASCADE )",
            APP_SETTINGS,
            "CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT " +
                "NULL, `name` TEXT NOT NULL, `colorKey` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `uuid` " +
                "TEXT NOT NULL DEFAULT '', `dirty` INTEGER NOT NULL DEFAULT 0)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_uuid` ON `categories` (`uuid`)",
            "CREATE TABLE IF NOT EXISTS `erased_rows` (`uuid` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                "PRIMARY KEY(`uuid`))",
            "CREATE TABLE IF NOT EXISTS `erased_completions` (`habitId` INTEGER NOT NULL, `date` " +
                "INTEGER NOT NULL, PRIMARY KEY(`habitId`, `date`), FOREIGN KEY(`habitId`) REFERENCES " +
                "`habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            ROOM_MASTER,
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '7f1d4344eadc2ad16f4274dc896550e3')",
        )

        /** v5 exactly as `app/schemas/com.reevan.reevzhabitz.data.HabitDatabase/5.json` has it. */
        val V5_SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `description` TEXT NOT NULL, `colorKey` TEXT NOT NULL, `iconKey` " +
                "TEXT NOT NULL, `startDate` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `deletedOn` " +
                "INTEGER, `days` INTEGER NOT NULL DEFAULT 127, `homePosition` INTEGER NOT NULL DEFAULT 0, " +
                "`minimalDescription` TEXT NOT NULL DEFAULT '', `categoryId` INTEGER)",
            "CREATE TABLE IF NOT EXISTS `completions` (`habitId` INTEGER NOT NULL, `date` INTEGER NOT " +
                "NULL, `minimal` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`habitId`, `date`), FOREIGN " +
                "KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            APP_SETTINGS,
            "CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT " +
                "NULL, `name` TEXT NOT NULL, `colorKey` TEXT NOT NULL, `iconKey` TEXT NOT NULL)",
            ROOM_MASTER,
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '3a9af2fc4f684c5ecfd749b197de0524')",
        )
    }
}
