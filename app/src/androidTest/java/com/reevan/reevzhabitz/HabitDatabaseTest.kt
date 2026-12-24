package com.reevan.reevzhabitz

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reevan.reevzhabitz.data.AppSettings
import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.data.Completion
import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.data.HabitDatabase
import com.reevan.reevzhabitz.data.HomeSort
import com.reevan.reevzhabitz.data.MINIMAL_PER_MONTH
import com.reevan.reevzhabitz.data.PastSchedule
import com.reevan.reevzhabitz.data.Schedule
import com.reevan.reevzhabitz.data.ThemeMode
import com.reevan.reevzhabitz.data.isDueOn
import com.reevan.reevzhabitz.data.schedule
import com.reevan.reevzhabitz.ui.habitform.HabitEdits
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.TUESDAY
import java.time.LocalDate

/**
 * Checks the v1 schema behaves as the data model in docs/PLAN.md says: dates round-trip, a
 * duplicate tick is harmless, and hard-deleting a habit takes its completions with it.
 *
 * In-memory, so it never touches the app's real database file.
 */
@RunWith(AndroidJUnit4::class)
class HabitDatabaseTest {

    private lateinit var db: HabitDatabase

    private val day = LocalDate.of(2026, 10, 3)

    private fun habit(name: String = "Read") = Habit(
        name = name,
        description = "",
        colorKey = "teal",
        iconKey = "book",
        startDate = day,
        createdAt = 0,
    )

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            HabitDatabase::class.java,
        ).build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun habit_roundTripsDates() = runBlocking {
        val id = db.habitDao().insert(habit())
        val stored = db.habitDao().getById(id)!!
        assertEquals(day, stored.startDate)
        assertNull(stored.deletedOn)

        db.habitDao().updateRow(stored.copy(deletedOn = day.plusDays(5)))
        assertEquals(day.plusDays(5), db.habitDao().getById(id)!!.deletedOn)
    }

    @Test
    fun observeActive_excludesSoftDeleted() = runBlocking {
        val kept = db.habitDao().insert(habit("Kept"))
        val gone = db.habitDao().insert(habit("Gone"))
        db.habitDao().updateRow(db.habitDao().getById(gone)!!.copy(deletedOn = day))

        assertEquals(listOf(kept), db.habitDao().observeActive().first().map { it.id })
    }

    @Test
    fun markDone_twice_isHarmless_andMarkNotDoneUndoes() = runBlocking {
        val id = db.habitDao().insert(habit())
        db.completionDao().markDone(Completion(id, day))
        db.completionDao().markDone(Completion(id, day))
        assertEquals(1, completionCount())

        db.completionDao().markNotDone(id, day)
        assertEquals(0, completionCount())
    }

    @Test
    fun hardDeletingAHabit_cascadesToItsCompletions() = runBlocking {
        val id = db.habitDao().insert(habit())
        val other = db.habitDao().insert(habit("Other"))
        db.completionDao().markDone(Completion(id, day))
        db.completionDao().markDone(Completion(other, day))

        db.openHelper.writableDatabase.execSQL("DELETE FROM habits WHERE id = $id")

        assertEquals(1, completionCount())
    }

    @Test
    fun observeDueOn_listsOnlyHabitsDueOnThatWeekday() = runBlocking {
        // The 3rd of October 2026 is a Saturday.
        val everyDay = db.habitDao().insert(habit("Every Day"))
        val weekends = db.habitDao().insert(habit("Weekends").copy(days = setOf(SATURDAY, SUNDAY)))
        val mondays = db.habitDao().insert(habit("Mondays").copy(days = setOf(MONDAY)))

        suspend fun dueOn(date: LocalDate) =
            db.habitDao().observeDueOn(date).first().map { it.habit.id }.toSet()
        assertEquals(setOf(everyDay, weekends), dueOn(day))
        assertEquals(setOf(everyDay, weekends), dueOn(day.plusDays(1)))   // Sunday
        assertEquals(setOf(everyDay, mondays), dueOn(day.plusDays(2)))    // Monday
        assertEquals(setOf(everyDay), dueOn(day.plusDays(3)))             // Tuesday
    }

    @Test
    fun changingItsDays_keepsTheDaysBefore_andCountsFromToday_orTomorrowOnceTicked() = runBlocking {
        val dao = db.habitDao()
        val today = day.plusDays(9) // Monday 12 October
        val pushups = dao.insertOnTop(habit("Pushups"))
        val read = dao.insertOnTop(habit("Read"))
        db.completionDao().markDone(Completion(read, today))
        suspend fun dueOn(date: LocalDate) = dao.observeDueOn(date).first().map { it.habit.name }.toSet()
        val tuesdaysAndFridays = Schedule.Weekly(setOf(TUESDAY, FRIDAY))

        // Pushups, not ticked today: Tuesdays and Fridays from today on, so it leaves Home now.
        dao.changeSchedule(pushups, tuesdaysAndFridays, today)
        assertEquals(setOf("Read"), dueOn(today))
        val changed = dao.getById(pushups)!!
        assertEquals(tuesdaysAndFridays, changed.schedule)
        assertEquals(listOf(PastSchedule(today.minusDays(1), Schedule.EveryDay)), changed.pastSchedules)
        assertEquals(2, changed.dirty)
        assertTrue(changed.isDueOn(day.plusDays(1))) // Sunday the 4th: every day, back then

        // Read, ticked today: from tomorrow, so today stays on Home, done, and still counts.
        dao.changeSchedule(read, tuesdaysAndFridays, today)
        assertEquals(listOf("Read" to true), dao.observeDueOn(today).first().map { it.habit.name to it.done })
        assertEquals(listOf(PastSchedule(today, Schedule.EveryDay)), dao.getById(read)!!.pastSchedules)
        assertEquals(setOf("Pushups", "Read"), dueOn(today.plusDays(1))) // Tuesday
        assertEquals(emptySet<String>(), dueOn(today.plusDays(2)))       // Wednesday

        // The same days again: nothing changes, nothing to send.
        val before = dao.getById(read)!!
        dao.changeSchedule(read, tuesdaysAndFridays, today)
        assertEquals(before, dao.getById(read)!!)

        // Days of the month instead, the same day: the Tuesdays-and-Fridays stretch never was.
        dao.changeSchedule(pushups, Schedule.Monthly(setOf(1, 13, 31)), today)
        val monthly = dao.getById(pushups)!!
        assertEquals(setOf(1, 13, 31), monthly.monthDays)
        assertEquals(DayOfWeek.entries.toSet(), monthly.days)
        assertEquals(listOf(PastSchedule(today.minusDays(1), Schedule.EveryDay)), monthly.pastSchedules)
        assertEquals(setOf("Pushups", "Read"), dueOn(today.plusDays(1))) // the 13th, a Tuesday
        assertEquals(setOf("Read"), dueOn(today.plusDays(4)))            // Friday the 16th
        assertEquals(setOf("Pushups"), dueOn(day.plusDays(28)))          // Saturday the 31st
        // Stored as a mask and as readable text (the same text goes to the cloud).
        db.openHelper.readableDatabase.query("SELECT monthDays, pastSchedules FROM habits WHERE id = $pushups")
            .use {
                it.moveToFirst()
                assertEquals(1 or (1 shl 12) or (1 shl 30), it.getInt(0))
                assertEquals("2026-10-11:w1234567", it.getString(1))
            }

        // Saved together with other edits, in one go.
        dao.updateWithSchedule(monthly.copy(name = "Push Ups"), Schedule.EveryDay, today)
        assertEquals("Push Ups", dao.getById(pushups)!!.name)
        assertEquals(Schedule.EveryDay, dao.getById(pushups)!!.schedule)
        assertEquals(emptyList<PastSchedule>(), dao.getById(pushups)!!.pastSchedules)

        // A habit not started yet has no past to keep: the new days are simply its days.
        val later = dao.insertOnTop(habit("Later").copy(startDate = today.plusDays(3)))
        dao.changeSchedule(later, Schedule.Weekly(setOf(SUNDAY)), today)
        assertEquals(emptyList<PastSchedule>(), dao.getById(later)!!.pastSchedules)
    }

    @Test
    fun habit_roundTripsItsDays() = runBlocking {
        val picked = setOf(TUESDAY, FRIDAY, SUNDAY)
        val id = db.habitDao().insert(habit().copy(days = picked))
        assertEquals(picked, db.habitDao().getById(id)!!.days)
        // Stored as the mask that the column default and the migration use (see Weekdays).
        val mask = db.openHelper.readableDatabase.query("SELECT days FROM habits WHERE id = $id")
            .use { it.moveToFirst(); it.getInt(0) }
        assertEquals(2 or 16 or 64, mask)
        // A habit made without choosing is due every day.
        val plain = db.habitDao().insert(habit())
        assertEquals(DayOfWeek.entries.toSet(), db.habitDao().getById(plain)!!.days)
    }

    @Test
    fun observeDueOn_showsStartedActiveHabitsWithTodaysTick() = runBlocking {
        val started = db.habitDao().insert(habit("Started").copy(startDate = day.minusDays(3)))
        val startsToday = db.habitDao().insert(habit("Today").copy(startDate = day))
        db.habitDao().insert(habit("Tomorrow").copy(startDate = day.plusDays(1)))
        val deleted = db.habitDao().insert(habit("Deleted").copy(startDate = day.minusDays(3)))
        db.habitDao().updateRow(db.habitDao().getById(deleted)!!.copy(deletedOn = day))
        db.completionDao().markDone(Completion(started, day))
        // A tick on another day must not count for this one.
        db.completionDao().markDone(Completion(startsToday, day.minusDays(1)))

        val due = db.habitDao().observeDueOn(day).first().associate { it.habit.id to it.done }
        assertEquals(mapOf(started to true, startsToday to false), due)

        // The next day nothing is ticked yet: the daily "reset".
        val tomorrow = db.habitDao().observeDueOn(day.plusDays(1)).first()
        assertEquals(3, tomorrow.size)
        assertEquals(listOf(false, false, false), tomorrow.map { it.done })
    }

    @Test
    fun settings_themeChangeKeepsTheListsSort() = runBlocking {
        val dao = db.appSettingsDao()
        assertNull(dao.get())
        dao.insertIfMissing(AppSettings(homeSort = HomeSort.NEWEST_FIRST))
        dao.setThemeMode(ThemeMode.TOKYO_NIGHT)

        val settings = dao.get()!!
        assertEquals(HomeSort.NEWEST_FIRST, settings.homeSort)
        assertEquals(ThemeMode.TOKYO_NIGHT, settings.themeMode)
    }

    @Test
    fun insertOnTop_goesAboveEveryActiveHabit() = runBlocking {
        val dao = db.habitDao()
        val first = dao.insertOnTop(habit("First"))
        assertEquals(0, dao.getById(first)!!.homePosition)
        dao.setHomeOrder(listOf(first))
        dao.insert(habit("Low").copy(homePosition = 5))
        val gone = dao.insert(habit("Gone").copy(homePosition = -9))
        dao.remove(listOf(gone), keepStats = true, today = day)        // removed: doesn't count
        val newest = dao.insertOnTop(habit("Newest"))
        assertEquals(-1, dao.getById(newest)!!.homePosition)
    }

    @Test
    fun setHomeOrder_changesOnlyThePlaces() = runBlocking {
        val dao = db.habitDao()
        val a = dao.insert(habit("A"))
        val b = dao.insert(habit("B").copy(days = setOf(MONDAY)))
        val c = dao.insert(habit("C"))
        db.completionDao().markDone(Completion(b, day))
        val before = listOf(a, b, c).map { dao.getById(it)!! }

        dao.setHomeOrder(listOf(c, a, b))

        val after = listOf(a, b, c).map { dao.getById(it)!! }
        assertEquals(listOf(1, 2, 0), after.map { it.homePosition })
        // C kept its place, so only A and B have a change for the cloud.
        assertEquals(listOf(1, 1, 0), after.map { it.dirty })
        assertEquals(
            before.map { it.copy(homePosition = 0, dirty = 0) },
            after.map { it.copy(homePosition = 0, dirty = 0) },
        )
        assertEquals(listOf(day), db.completionDao().observeDatesFor(b).first())
    }

    @Test
    fun remove_keepingStats_hidesTheHabitButKeepsItsHistory() = runBlocking {
        val kept = db.habitDao().insert(habit("Kept"))
        val other = db.habitDao().insert(habit("Other"))
        db.completionDao().markDone(Completion(kept, day))

        db.habitDao().remove(listOf(kept), keepStats = true, today = day.plusDays(2))

        assertEquals(day.plusDays(2), db.habitDao().getById(kept)!!.deletedOn)
        assertEquals(listOf(other), db.habitDao().observeActive().first().map { it.id })
        assertEquals(listOf(other), db.habitDao().observeDueOn(day).first().map { it.habit.id })
        assertEquals(1, completionCount())
        assertEquals(1, db.habitDao().observeDeletedCount().first())
    }

    @Test
    fun remove_keepingStats_deletesHabitsThatHaveNotStarted() = runBlocking {
        val started = db.habitDao().insert(habit("Started").copy(startDate = day))
        val notYet = db.habitDao().insert(habit("Not Yet").copy(startDate = day.plusDays(1)))

        db.habitDao().remove(listOf(started, notYet), keepStats = true, today = day)

        assertEquals(day, db.habitDao().getById(started)!!.deletedOn)
        assertNull(db.habitDao().getById(notYet))                   // nothing to keep
        assertEquals(1, db.habitDao().observeDeletedCount().first())
    }

    @Test
    fun remove_withoutStats_deletesTheHabitAndItsHistory() = runBlocking {
        val gone = db.habitDao().insert(habit("Gone"))
        val other = db.habitDao().insert(habit("Other"))
        db.completionDao().markDone(Completion(gone, day))
        db.completionDao().markDone(Completion(gone, day.plusDays(1)))
        db.completionDao().markDone(Completion(other, day))

        db.habitDao().remove(listOf(gone), keepStats = false, today = day)

        assertNull(db.habitDao().getById(gone))
        assertEquals(1, completionCount())
        assertEquals(0, db.habitDao().observeDeletedCount().first())
    }

    @Test
    fun removingSeveralAtOnce_keepsTheFirstDeletionDateIfAlreadyRemoved() = runBlocking {
        val a = db.habitDao().insert(habit("A"))
        val b = db.habitDao().insert(habit("B"))
        db.habitDao().remove(listOf(a), keepStats = true, today = day)
        db.habitDao().remove(listOf(a, b), keepStats = true, today = day.plusDays(1))

        assertEquals(day, db.habitDao().getById(a)!!.deletedOn)
        assertEquals(day.plusDays(1), db.habitDao().getById(b)!!.deletedOn)
    }

    @Test
    fun purgeDeleted_clearsOnlyRemovedHabitsAndTheirHistory() = runBlocking {
        val active = db.habitDao().insert(habit("Active"))
        val removed1 = db.habitDao().insert(habit("Removed 1"))
        val removed2 = db.habitDao().insert(habit("Removed 2"))
        listOf(active, removed1, removed2).forEach {
            db.completionDao().markDone(Completion(it, day))
        }
        db.habitDao().remove(listOf(removed1, removed2), keepStats = true, today = day)

        assertEquals(2, db.habitDao().purgeDeleted())

        assertEquals(listOf(active), db.habitDao().observeActive().first().map { it.id })
        assertNull(db.habitDao().getById(removed1))
        assertNull(db.habitDao().getById(removed2))
        assertEquals(1, completionCount())
        assertEquals(0, db.habitDao().observeDeletedCount().first())
        assertEquals(0, db.habitDao().purgeDeleted())
    }

    @Test
    fun statisticsQueries_historyAndDeletedList() = runBlocking {
        val kept = db.habitDao().insert(habit("Kept"))
        val active = db.habitDao().insert(habit("Active"))
        listOf(day, day.plusDays(2)).forEach { db.completionDao().markDone(Completion(kept, it)) }
        db.completionDao().markDone(Completion(active, day))
        db.habitDao().remove(listOf(kept), keepStats = true, today = day.plusDays(3))

        assertEquals(
            setOf(day, day.plusDays(2)),
            db.completionDao().observeDatesFor(kept).first().toSet(),
        )
        assertEquals(listOf(kept), db.habitDao().observeDeleted().first().map { it.id })
        assertEquals(day.plusDays(3), db.habitDao().observeById(kept).first()!!.deletedOn)
        assertNull(db.habitDao().observeById(9999).first())
    }

    @Test
    fun editingAHabit_keepsItsHistoryAndScheduleIntact() = runBlocking {
        val cardio = db.categoryDao().insert(Category(name = "Cardio", colorKey = "coral", iconKey = "run"))
        val mind = db.categoryDao().insert(Category(name = "Mind", colorKey = "sky", iconKey = "book"))
        val original = habit("Before").copy(
            startDate = day.minusDays(30),
            createdAt = 1_234L,
            categoryId = cardio,
        )
        val id = db.habitDao().insert(original)
        val other = db.habitDao().insert(habit("Other"))
        val ticked = (0L..30L step 2).map { day.minusDays(it) }
        ticked.forEach { db.completionDao().markDone(Completion(id, it)) }
        db.completionDao().markDone(Completion(other, day))

        db.completionDao().markMinimal(id, day.plusDays(1))

        // Exactly what the Edit Habit editor saves: every editable field changed.
        val stored = db.habitDao().getById(id)!!
        val edited = HabitEdits(
            name = "after the edit",
            description = "New description.",
            minimalDescription = "A little.",
            iconKey = "coffee",
            categoryId = mind,
            schedule = stored.schedule,
        ).applyTo(stored)
        db.habitDao().update(edited)

        val after = db.habitDao().getById(id)!!
        assertEquals("After The Edit", after.name)
        // Its own colour stays; it is shown in its new category's (Category.shownColorKey).
        assertEquals("teal", after.colorKey)
        // What the statistics are computed from — none of it may move.
        assertEquals(stored.id, after.id)
        assertEquals(stored.startDate, after.startDate)
        assertEquals(stored.createdAt, after.createdAt)
        assertEquals(stored.deletedOn, after.deletedOn)
        assertEquals("A little.", after.minimalDescription)
        assertEquals(mind, after.categoryId)
        assertEquals(
            (ticked + day.plusDays(1)).toSet(),
            db.completionDao().observeDatesFor(id).first().toSet(),
        )
        assertEquals(
            listOf(day.plusDays(1)),
            db.completionDao().observeFor(id).first().filter { it.minimal }.map { it.date },
        )
        assertEquals(ticked.size + 2, completionCount())
    }

    private fun completionCount(): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM completions").use {
            it.moveToFirst()
            it.getInt(0)
        }

    // ---- Minimal completion ----------------------------------------------------------------

    @Test
    fun habit_roundTripsItsMinimalVersion() = runBlocking {
        val id = db.habitDao().insert(habit().copy(minimalDescription = "Two pages."))
        assertEquals("Two pages.", db.habitDao().getById(id)!!.minimalDescription)
        assertEquals("", db.habitDao().getById(db.habitDao().insert(habit()))!!.minimalDescription)
    }

    @Test
    fun markMinimal_fourEachMonth_perHabit_andTheFirstBringsFreshOnes() = runBlocking {
        val read = db.habitDao().insert(habit("Read"))
        val walk = db.habitDao().insert(habit("Walk"))
        val october = (1..5).map { LocalDate.of(2026, 10, it) }

        october.take(MINIMAL_PER_MONTH).forEach {
            assertTrue("$it", db.completionDao().markMinimal(read, it))
        }
        // The fifth in October is refused, and leaves the day unticked.
        assertFalse(db.completionDao().markMinimal(read, october[4]))
        assertEquals(MINIMAL_PER_MONTH, completionCount())
        // Each habit has its own four.
        assertTrue(db.completionDao().markMinimal(walk, october[4]))
        // A full tick is never limited.
        db.completionDao().markDone(Completion(read, october[4]))
        // November starts afresh; 31 October still counts as October.
        assertFalse(db.completionDao().markMinimal(read, LocalDate.of(2026, 10, 31)))
        assertTrue(db.completionDao().markMinimal(read, LocalDate.of(2026, 11, 1)))

        // Unticking a minimal day gives it back to its month.
        db.completionDao().markNotDone(read, october[0])
        assertTrue(db.completionDao().markMinimal(read, LocalDate.of(2026, 10, 20)))
    }

    @Test
    fun markMinimal_onADayAlreadyTicked_changesNothing() = runBlocking {
        val id = db.habitDao().insert(habit())
        db.completionDao().markDone(Completion(id, day))
        assertFalse(db.completionDao().markMinimal(id, day))
        assertEquals(
            listOf(Completion(id, day, minimal = false, dirty = 1)),
            db.completionDao().observeFor(id).first(),
        )

        // And a full tick on a day done minimally leaves it minimal.
        assertTrue(db.completionDao().markMinimal(id, day.plusDays(1)))
        db.completionDao().markDone(Completion(id, day.plusDays(1)))
        assertTrue(db.completionDao().observeFor(id).first().single { it.date == day.plusDays(1) }.minimal)
    }

    @Test
    fun observeDueOn_saysWhichAreMinimal_andCountsTheMonthsMinimalOnes() = runBlocking {
        val read = db.habitDao().insert(habit("Read"))
        val walk = db.habitDao().insert(habit("Walk"))
        val today = LocalDate.of(2026, 10, 20)
        db.completionDao().markMinimal(read, today)
        db.completionDao().markMinimal(read, LocalDate.of(2026, 10, 1))
        db.completionDao().markMinimal(read, LocalDate.of(2026, 9, 30))   // September's
        db.completionDao().markDone(Completion(walk, today))

        val due = db.habitDao().observeDueOn(today).first().associateBy { it.habit.id }
        assertTrue(due.getValue(read).done)
        assertTrue(due.getValue(read).minimal)
        assertEquals(2, due.getValue(read).minimalUsed)
        assertTrue(due.getValue(walk).done)
        assertFalse(due.getValue(walk).minimal)
        assertEquals(0, due.getValue(walk).minimalUsed)
    }

    // ---- Categories --------------------------------------------------------------------------

    private fun category(name: String) = Category(name = name, colorKey = "coral", iconKey = "run")

    private suspend fun categoryOf(id: Long): Long? = db.habitDao().getById(id)!!.categoryId

    @Test
    fun category_createdWithItsHabits_andAHabitInAnotherMovesIn() = runBlocking {
        val walk = db.habitDao().insert(habit("Walk"))
        val run = db.habitDao().insert(habit("Run"))
        val read = db.habitDao().insert(habit("Read"))

        val fitness = db.categoryDao().create(category("Fitness"), listOf(walk, run))
        assertEquals(fitness, categoryOf(walk))
        assertEquals(fitness, categoryOf(run))
        assertNull(categoryOf(read))
        assertEquals(setOf(walk, run), db.categoryDao().activeHabitIds(fitness).toSet())

        // A habit is in one category: taking it into another takes it out of the first.
        val cardio = db.categoryDao().create(category("Cardio"), listOf(run))
        assertEquals(cardio, categoryOf(run))
        assertEquals(listOf(walk), db.categoryDao().activeHabitIds(fitness))

        // And a category may be empty.
        val empty = db.categoryDao().create(category("Empty"), emptyList())
        assertEquals(emptyList<Long>(), db.categoryDao().activeHabitIds(empty))
        assertEquals(
            listOf("Cardio", "Empty", "Fitness"),
            db.categoryDao().observeAll().first().map { it.name },
        )
    }

    @Test
    fun category_save_renamesAndMovesItsHabits_removedOnesStay() = runBlocking {
        val walk = db.habitDao().insert(habit("Walk"))
        val run = db.habitDao().insert(habit("Run"))
        val gone = db.habitDao().insert(habit("Gone"))
        val other = db.habitDao().insert(habit("Other"))
        val cardio = db.categoryDao().create(category("Cardio"), listOf(walk, run, gone))
        val reading = db.categoryDao().create(category("Reading"), listOf(other))
        db.habitDao().remove(listOf(gone), keepStats = true, today = day)
        val uuid = db.categoryDao().getById(cardio)!!.uuid

        db.categoryDao().save(
            Category(id = cardio, name = "Running", colorKey = "sky", iconKey = "walk"),
            listOf(run, other),
            moves = mapOf(walk to reading),
        )

        val saved = db.categoryDao().getById(cardio)!!
        assertEquals(listOf("Running", "sky", "walk"), listOf(saved.name, saved.colorKey, saved.iconKey))
        // Still the same category everywhere: only its name, colour and icon are written.
        assertEquals(uuid, saved.uuid)
        assertEquals(reading, categoryOf(walk)) // unticked: moved where it was told
        assertEquals(cardio, categoryOf(run))   // still in
        assertEquals(cardio, categoryOf(other)) // moved in from Reading
        assertEquals(cardio, categoryOf(gone))  // removed: keeps it for Statistics
        assertEquals(listOf(walk), db.categoryDao().activeHabitIds(reading))
        // The habits' own colours aren't touched: they show their category's.
        assertEquals(listOf("teal"), listOf(walk, run, other).map { db.habitDao().getById(it)!!.colorKey }.distinct())

        // A habit left out with nowhere to go stays: a habit is never left with no category.
        db.categoryDao().save(db.categoryDao().getById(cardio)!!, listOf(other))
        assertEquals(cardio, categoryOf(run))
    }

    @Test
    fun category_delete_onlyOnceEmpty_removedHabitsKeepItsColourAndTheirHistory() = runBlocking {
        val walk = db.habitDao().insert(habit("Walk"))
        val gone = db.habitDao().insert(habit("Gone"))
        db.completionDao().markDone(Completion(walk, day))
        db.completionDao().markMinimal(gone, day)
        val cardio = db.categoryDao().create(category("Cardio"), listOf(walk, gone))
        val mind = db.categoryDao().create(category("Mind").copy(colorKey = "sky"), emptyList())
        db.habitDao().remove(listOf(gone), keepStats = true, today = day.plusDays(1))
        val before = completionCount()

        // Walk is still in it, and every habit is in a category: it stays.
        assertFalse(db.categoryDao().delete(cardio))
        assertNotNull(db.categoryDao().getById(cardio))
        assertEquals(cardio, categoryOf(walk))
        assertEquals(cardio, categoryOf(gone))

        // Moved out, it can go. Only the removed habit is left; it keeps Cardio's colour.
        db.categoryDao().moveIn(listOf(walk), mind)
        assertTrue(db.categoryDao().delete(cardio))

        assertNull(db.categoryDao().getById(cardio))
        assertEquals(mind, categoryOf(walk))
        assertNull(categoryOf(gone))
        assertEquals("coral", db.habitDao().getById(gone)!!.colorKey)
        assertEquals("teal", db.habitDao().getById(walk)!!.colorKey)
        assertEquals("Walk", db.habitDao().getById(walk)!!.name)
        assertEquals(day.plusDays(1), db.habitDao().getById(gone)!!.deletedOn)
        assertEquals(before, completionCount())
    }

    @Test
    fun category_statsQueries_coverEveryHabitInIt_removedOnesToo() = runBlocking {
        val walk = db.habitDao().insert(habit("Walk"))
        val gone = db.habitDao().insert(habit("Gone"))
        val outside = db.habitDao().insert(habit("Outside"))
        val cardio = db.categoryDao().create(category("Cardio"), listOf(walk, gone))
        db.completionDao().markDone(Completion(walk, day))
        db.completionDao().markMinimal(gone, day.plusDays(1))
        db.completionDao().markDone(Completion(outside, day))
        db.habitDao().remove(listOf(gone), keepStats = true, today = day.plusDays(2))

        assertEquals(
            setOf(walk, gone),
            db.habitDao().observeInCategory(cardio).first().map { it.id }.toSet(),
        )
        assertEquals(
            // Ticked here, so each is waiting to go up to the cloud (dirty).
            setOf(Completion(walk, day, dirty = 1), Completion(gone, day.plusDays(1), minimal = true, dirty = 1)),
            db.completionDao().observeForCategory(cardio).first().toSet(),
        )
        assertEquals("Cardio", db.categoryDao().observeById(cardio).first()!!.name)
        assertNull(db.categoryDao().observeById(9999).first())
    }

    // ---- Cloud sync bookkeeping --------------------------------------------------------------

    private suspend fun dirtyOf(id: Long) = db.habitDao().getById(id)!!.dirty

    private fun erased(): Set<Pair<String, String>> =
        db.openHelper.readableDatabase.query("SELECT kind, uuid FROM erased_rows").use {
            buildSet { while (it.moveToNext()) add(it.getString(0) to it.getString(1)) }
        }

    private fun unticks(): Set<Pair<Long, LocalDate>> =
        db.openHelper.readableDatabase.query("SELECT habitId, date FROM erased_completions").use {
            buildSet { while (it.moveToNext()) add(it.getLong(0) to LocalDate.ofEpochDay(it.getLong(1))) }
        }

    @Test
    fun everyWriteFromAScreen_countsAChangeForTheCloud_onlyWhereSomethingChanged() = runBlocking {
        val dao = db.habitDao()
        val a = dao.insertOnTop(habit("A"))
        val b = dao.insertOnTop(habit("B"))
        assertEquals(1, dirtyOf(a))
        assertTrue(dao.getById(a)!!.uuid.isNotBlank())
        assertTrue(dao.getById(a)!!.uuid != dao.getById(b)!!.uuid)

        dao.update(dao.getById(a)!!.copy(name = "A Again"))
        assertEquals(2, dirtyOf(a))

        // Habit Order renumbers both; saving the same order again changes nothing.
        dao.setHomeOrder(listOf(b, a))
        assertEquals(listOf(3, 2), listOf(dirtyOf(a), dirtyOf(b)))
        dao.setHomeOrder(listOf(b, a))
        assertEquals(listOf(3, 2), listOf(dirtyOf(a), dirtyOf(b)))

        // Edit Habit's new days; the same days again change nothing.
        dao.changeSchedule(b, Schedule.Weekly(setOf(MONDAY)), today = day)
        assertEquals(3, dirtyOf(b))
        dao.changeSchedule(b, Schedule.Weekly(setOf(MONDAY)), today = day)
        assertEquals(3, dirtyOf(b))

        val cardio = db.categoryDao().create(category("Cardio"), listOf(a))
        assertEquals(1, db.categoryDao().getById(cardio)!!.dirty)
        assertEquals(4, dirtyOf(a))
        // Saving it with the same habits touches only the category.
        db.categoryDao().save(db.categoryDao().getById(cardio)!!.copy(name = "Running"), listOf(a))
        assertEquals(2, db.categoryDao().getById(cardio)!!.dirty)
        assertEquals(4, dirtyOf(a))
        // Unticked there and moved to Mind: a change for A.
        val mind = db.categoryDao().create(category("Mind"), emptyList())
        db.categoryDao().save(db.categoryDao().getById(cardio)!!, emptyList(), moves = mapOf(a to mind))
        assertEquals(mind, categoryOf(a))
        assertEquals(5, dirtyOf(a))

        db.completionDao().markDone(Completion(a, day))
        assertEquals(1, db.syncDao().completion(a, day)!!.dirty)

        dao.remove(listOf(a), keepStats = true, today = day)
        assertEquals(6, dirtyOf(a))
        // Waiting to go up: A, B, Running, Mind and A's tick.
        assertEquals(5, db.syncDao().observeUnsynced().first())

        // Mind deleted, holding only removed A: A leaves it, keeping its colour — a change too.
        assertTrue(db.categoryDao().delete(mind))
        assertNull(categoryOf(a))
        assertEquals(7, dirtyOf(a))
    }

    @Test
    fun deletionsForGood_areRememberedUntilTheCloudHears() = runBlocking {
        val dao = db.habitDao()
        val gone = dao.insertOnTop(habit("Gone"))
        val notStarted = dao.insertOnTop(habit("Later").copy(startDate = day.plusDays(3)))
        val purged = dao.insertOnTop(habit("Purged"))
        val cardio = db.categoryDao().create(category("Cardio"), emptyList())
        val goneId = dao.getById(gone)!!.uuid
        val laterId = dao.getById(notStarted)!!.uuid
        val purgedId = dao.getById(purged)!!.uuid
        val cardioId = db.categoryDao().getById(cardio)!!.uuid

        dao.remove(listOf(gone), keepStats = false, today = day)
        dao.remove(listOf(notStarted, purged), keepStats = true, today = day)
        dao.purgeDeleted()
        db.categoryDao().delete(cardio)

        assertEquals(
            setOf("habit" to goneId, "habit" to laterId, "habit" to purgedId, "category" to cardioId),
            erased(),
        )
        assertEquals(setOf(goneId, purgedId, laterId), db.syncDao().erased("habit").toSet())
        db.syncDao().forgetErased(listOf(goneId, cardioId))
        assertEquals(setOf("habit" to laterId, "habit" to purgedId), erased())
    }

    @Test
    fun unticking_isRememberedForTheCloud_untilTickedAgain_orTheHabitGoes() = runBlocking {
        val id = db.habitDao().insertOnTop(habit())
        db.completionDao().markNotDone(id, day) // never ticked: nothing to tell
        assertEquals(emptySet<Pair<Long, LocalDate>>(), unticks())

        db.completionDao().markDone(Completion(id, day))
        db.completionDao().markMinimal(id, day.plusDays(1))
        db.completionDao().markNotDone(id, day)
        db.completionDao().markNotDone(id, day.plusDays(1))
        assertEquals(setOf(id to day, id to day.plusDays(1)), unticks())
        assertEquals(
            listOf(day, day.plusDays(1)),
            db.syncDao().unsyncedUnticks().map { it.date }.sorted(),
        )

        db.completionDao().markDone(Completion(id, day))
        assertEquals(setOf(id to day.plusDays(1)), unticks())

        db.habitDao().remove(listOf(id), keepStats = false, today = day)
        assertEquals(emptySet<Pair<Long, LocalDate>>(), unticks())
    }

    @Test
    fun markSynced_onlyIfNothingChangedSince() = runBlocking {
        val id = db.habitDao().insertOnTop(habit())
        val sent = db.syncDao().unsyncedHabits().single()
        db.habitDao().update(db.habitDao().getById(id)!!.copy(name = "Changed Meanwhile"))

        db.syncDao().markHabitSynced(id, sent.habit.dirty)
        assertEquals(2, dirtyOf(id))
        db.syncDao().markHabitSynced(id, 2)
        assertEquals(0, dirtyOf(id))
        assertEquals(0, db.syncDao().observeUnsynced().first())
    }
}
