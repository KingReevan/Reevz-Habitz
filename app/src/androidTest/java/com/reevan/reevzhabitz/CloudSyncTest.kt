package com.reevan.reevzhabitz

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.data.Completion
import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.data.HabitDatabase
import com.reevan.reevzhabitz.data.PastSchedule
import com.reevan.reevzhabitz.data.Schedule
import com.reevan.reevzhabitz.data.isDueOn
import com.reevan.reevzhabitz.data.newUuid
import com.reevan.reevzhabitz.data.schedule
import com.reevan.reevzhabitz.sync.CloudApi
import com.reevan.reevzhabitz.sync.CloudCategory
import com.reevan.reevzhabitz.sync.CloudCompletion
import com.reevan.reevzhabitz.sync.CloudError
import com.reevan.reevzhabitz.sync.CloudHabit
import com.reevan.reevzhabitz.sync.CloudRow
import com.reevan.reevzhabitz.sync.CloudSession
import com.reevan.reevzhabitz.sync.CloudState
import com.reevan.reevzhabitz.sync.CloudStore
import com.reevan.reevzhabitz.sync.CloudSync
import com.reevan.reevzhabitz.sync.CloudTable
import com.reevan.reevzhabitz.sync.CloudToken
import com.reevan.reevzhabitz.sync.Pulled
import com.reevan.reevzhabitz.sync.SessionExpired
import com.reevan.reevzhabitz.sync.SyncStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset

/**
 * The sync engine against an in-memory database and a pretend cloud — the same rules as Neon's
 * (upsert by id, only the columns sent; the cloud stamps each change; pull what changed since)
 * without the network. The real thing is checked by hand on the emulator (CLAUDE.md).
 */
@RunWith(AndroidJUnit4::class)
class CloudSyncTest {

    /** Another device's view of the cloud, and switches for trouble. */
    private class FakeCloud : CloudApi {
        private class Stored(val row: CloudRow, val updatedAt: String)

        private val tables = mutableMapOf<CloudTable<*>, LinkedHashMap<String, Stored>>()
        private var clock = Instant.parse("2026-12-14T08:00:00Z")
        var offline = false
        var sessionEnded = false
        var expireNextJwt = false
        var tokensIssued = 0
        val signedOut = mutableListOf<String>()

        /** Runs just before a pull of a table reads it: another device saving in between. */
        var beforePull: (CloudTable<*>) -> Unit = {}

        @Suppress("UNCHECKED_CAST")
        fun <T : CloudRow> rows(table: CloudTable<T>): Map<String, T> =
            tables[table].orEmpty().mapValues { it.value.row as T }

        fun habit(id: String) = rows(CloudTable.Habits)[id]

        fun category(id: String) = rows(CloudTable.Categories)[id]

        fun tick(habitId: String, day: LocalDate) = rows(CloudTable.Completions)["$habitId/$day"]

        /** A change saved in the cloud, as another device would. */
        fun <T : CloudRow> change(table: CloudTable<T>, row: T) {
            clock = clock.plusMillis(1)
            val rows = tables.getOrPut(table) { LinkedHashMap() }
            rows.remove(table.key(row))
            rows[table.key(row)] = Stored(row, clock.atOffset(ZoneOffset.UTC).toString())
        }

        private fun check() {
            if (offline) throw IOException()
            if (expireNextJwt) {
                expireNextJwt = false
                throw SessionExpired()
            }
        }

        override suspend fun signIn(email: String, password: String): CloudSession {
            if (offline) throw IOException()
            if (password != "right-password") throw CloudError("Wrong email or password.")
            return CloudSession("session=1", "user-1", email)
        }

        override suspend fun signUp(email: String, password: String) = signIn(email, password)

        override suspend fun signOut(cookie: String) {
            signedOut += cookie
        }

        override suspend fun token(cookie: String): CloudToken? {
            if (offline) throw IOException()
            if (sessionEnded) return null
            tokensIssued++
            return CloudToken("jwt-$tokensIssued", Instant.now().plusSeconds(900))
        }

        override suspend fun <T : CloudRow> push(jwt: String, table: CloudTable<T>, rows: List<T>) {
            check()
            rows.forEach { row ->
                // As Neon: `deleted` isn't sent for these, so a deletion there stays.
                val wasDeleted = table.deletionIsFinal && this.rows(table)[table.key(row)]?.deleted == true
                @Suppress("UNCHECKED_CAST")
                change(table, if (wasDeleted) deleted(row) as T else row)
            }
        }

        override suspend fun erase(jwt: String, table: CloudTable<*>, ids: List<String>) {
            check()
            @Suppress("UNCHECKED_CAST")
            val t = table as CloudTable<CloudRow>
            ids.mapNotNull { rows(t)[it] }.forEach { change(t, deleted(it)) }
        }

        override suspend fun <T : CloudRow> pull(jwt: String, table: CloudTable<T>, since: String?, limit: Int): List<Pulled<T>> {
            check()
            beforePull(table)
            val after = since?.let(OffsetDateTime::parse)
            @Suppress("UNCHECKED_CAST")
            return tables[table].orEmpty().values
                .filter { after == null || OffsetDateTime.parse(it.updatedAt).isAfter(after) }
                .sortedBy { OffsetDateTime.parse(it.updatedAt) }
                .take(limit)
                .map { Pulled(it.row as T, it.updatedAt) }
        }

        override suspend fun <T : CloudRow> find(jwt: String, table: CloudTable<T>, ids: List<String>): List<T> {
            check()
            return ids.mapNotNull { rows(table)[it] }
        }

        private fun deleted(row: CloudRow): CloudRow = when (row) {
            is CloudCategory -> row.copy(deleted = true)
            is CloudHabit -> row.copy(deleted = true)
            is CloudCompletion -> row.copy(deleted = true)
        }
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.of(2026, 12, 14)
    private lateinit var db: HabitDatabase
    private val habits get() = db.habitDao()
    private val ticks get() = db.completionDao()
    private val categories get() = db.categoryDao()
    private val cloud = FakeCloud()
    private val prefs = context.getSharedPreferences("cloud-sync-test", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var sync: CloudSync

    @Before
    fun open() {
        prefs.edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, HabitDatabase::class.java).build()
        sync = engine(syncOnChange = false)
    }

    @After
    fun close() {
        scope.cancel()
        db.close()
        prefs.edit().clear().commit()
    }

    private fun engine(syncOnChange: Boolean) = CloudSync(
        api = cloud,
        store = CloudStore(prefs),
        dao = db.syncDao(),
        scope = scope,
        waitMillis = 0,
        syncOnChange = syncOnChange,
    )

    /** Signs in and waits for the first sync, which signing in starts by itself, to finish. */
    private suspend fun signIn() {
        sync.signIn("me@example.com", "right-password", newAccount = false)
        withTimeout(5_000) {
            sync.state.first { it is CloudState.SignedIn && it.status is SyncStatus.Synced }
        }
    }

    /** A habit made on this phone, as Add Habit does. */
    private suspend fun addHabit(name: String, start: LocalDate = today.minusDays(10)): Long =
        habits.insertOnTop(
            Habit(
                name = name,
                description = "$name daily.",
                colorKey = "teal",
                iconKey = "book",
                startDate = start,
                createdAt = 1_000,
                minimalDescription = "A bit.",
            ),
        )

    private suspend fun uuidOf(id: Long) = habits.getById(id)!!.uuid

    private suspend fun named(name: String): Habit? = habits.observeActive().first().find { it.name == name }

    /** A habit made on another device. */
    private fun cloudHabit(name: String, categoryId: String? = null) = CloudHabit(
        id = newUuid(),
        name = name,
        description = "$name daily.",
        minimalDescription = "A bit.",
        colorKey = "sky",
        iconKey = "run",
        startDate = today.minusDays(5),
        createdAt = 2_000,
        deletedOn = null,
        days = 127,
        homePosition = 0,
        categoryId = categoryId,
    )

    private suspend fun nothingWaiting() = assertEquals(0, db.syncDao().observeUnsynced().first())

    @Test
    fun signedOut_nothingLeavesThePhone() = runBlocking {
        val id = addHabit("Read")
        ticks.markDone(Completion(id, today))
        sync.sync()
        assertEquals(emptyMap<String, CloudHabit>(), cloud.rows(CloudTable.Habits))
        assertEquals(CloudState.SignedOut(), sync.state.value)
    }

    @Test
    fun aWrongPassword_staysSignedOut() = runBlocking {
        try {
            sync.signIn("me@example.com", "wrong", newAccount = false)
            fail("signed in with a wrong password")
        } catch (e: CloudError) {
            assertEquals("Wrong email or password.", e.message)
        }
        assertFalse(sync.signedIn)
    }

    @Test
    fun signingIn_sendsEverythingOnThePhone_andBringsDownTheAccounts() = runBlocking {
        val read = addHabit("Read")
        val cardio = categories.create(Category(name = "Cardio", colorKey = "coral", iconKey = "run"), listOf(read))
        ticks.markDone(Completion(read, today))
        ticks.markMinimal(read, today.minusDays(1))
        // Made on another device: a category, a habit in it, and its ticks.
        val water = CloudCategory(newUuid(), "Water", "sky", "drop")
        val swim = cloudHabit("Swim", categoryId = water.id).copy(days = 0b0010101, homePosition = 3)
        cloud.change(CloudTable.Categories, water)
        cloud.change(CloudTable.Habits, swim)
        cloud.change(CloudTable.Completions, CloudCompletion(swim.id, today, minimal = false))
        cloud.change(CloudTable.Completions, CloudCompletion(swim.id, today.minusDays(1), minimal = true))

        signIn()

        // Up: the habit with its category's id, its ticks, the category.
        val readId = uuidOf(read)
        val cardioId = categories.getById(cardio)!!.uuid
        assertEquals("Read", cloud.habit(readId)?.name)
        assertEquals(cardioId, cloud.habit(readId)?.categoryId)
        assertEquals("Cardio", cloud.category(cardioId)?.name)
        assertEquals(false, cloud.tick(readId, today)?.minimal)
        assertEquals(true, cloud.tick(readId, today.minusDays(1))?.minimal)
        // Down: the same, here.
        val swimHere = named("Swim")!!
        assertEquals(swim.id, swimHere.uuid)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), swimHere.days)
        assertEquals(3, swimHere.homePosition)
        assertEquals("Water", categories.getById(swimHere.categoryId!!)!!.name)
        assertEquals(
            setOf(Completion(swimHere.id, today), Completion(swimHere.id, today.minusDays(1), minimal = true)),
            ticks.observeFor(swimHere.id).first().toSet(),
        )
        nothingWaiting()
        val state = sync.state.value as CloudState.SignedIn
        assertEquals("me@example.com", state.email)
        assertTrue(state.status is SyncStatus.Synced)
    }

    @Test
    fun changesHere_goUp_unticksAndDeletionsToo() = runBlocking {
        val read = addHabit("Read")
        val walk = addHabit("Walk")
        val gone = addHabit("Gone")
        val cardio = categories.create(Category(name = "Cardio", colorKey = "coral", iconKey = "run"), listOf(walk))
        ticks.markDone(Completion(read, today))
        ticks.markDone(Completion(read, today.minusDays(1)))
        signIn()
        val (readId, walkId, goneId) = listOf(uuidOf(read), uuidOf(walk), uuidOf(gone))
        val cardioId = categories.getById(cardio)!!.uuid

        habits.update(habits.getById(read)!!.copy(name = "Read More"))
        ticks.markNotDone(read, today.minusDays(1))
        ticks.markMinimal(walk, today)
        habits.remove(listOf(gone), keepStats = false, today = today)
        // Only an empty category can be deleted: Walk moves to Mind first.
        val mind = categories.create(Category(name = "Mind", colorKey = "sky", iconKey = "book"), listOf(walk))
        assertTrue(categories.delete(cardio))
        sync.sync()

        assertEquals("Read More", cloud.habit(readId)?.name)
        assertEquals(true, cloud.tick(readId, today.minusDays(1))?.deleted)
        assertEquals(false, cloud.tick(readId, today)?.deleted)
        assertEquals(true, cloud.tick(walkId, today)?.minimal)
        assertEquals(true, cloud.habit(goneId)?.deleted)
        assertEquals(true, cloud.category(cardioId)?.deleted)
        assertEquals(categories.getById(mind)!!.uuid, cloud.habit(walkId)?.categoryId)
        // Once the cloud has heard, nothing is left waiting.
        nothingWaiting()

        // Removed with its stats kept: still a habit, with the day it was removed.
        habits.remove(listOf(walk), keepStats = true, today = today)
        sync.sync()
        assertEquals(today, cloud.habit(walkId)?.deletedOn)
        assertEquals(false, cloud.habit(walkId)?.deleted)
    }

    @Test
    fun changesThere_comeDown_deletionsToo() = runBlocking {
        val read = addHabit("Read")
        val walk = addHabit("Walk")
        ticks.markDone(Completion(read, today.minusDays(1)))
        ticks.markDone(Completion(walk, today.minusDays(1)))
        signIn()
        val (readId, walkId) = listOf(uuidOf(read), uuidOf(walk))

        // The other device: renames Read, puts it in a new category and ticks it minimally;
        // unticks yesterday; removes Walk for good.
        val water = CloudCategory(newUuid(), "Water", "sky", "drop")
        cloud.change(CloudTable.Categories, water)
        cloud.change(CloudTable.Habits, cloud.habit(readId)!!.copy(name = "Read Lots", categoryId = water.id))
        cloud.change(CloudTable.Completions, CloudCompletion(readId, today, minimal = true))
        cloud.change(CloudTable.Completions, CloudCompletion(readId, today.minusDays(1), minimal = false, deleted = true))
        cloud.change(CloudTable.Habits, cloud.habit(walkId)!!.copy(deleted = true))
        sync.sync()

        val here = habits.getById(read)!!
        assertEquals("Read Lots", here.name)
        assertEquals("Water", categories.getById(here.categoryId!!)!!.name)
        assertEquals(listOf(Completion(read, today, minimal = true)), ticks.observeFor(read).first())
        assertNull(habits.getById(walk))
        assertEquals(emptyList<Completion>(), ticks.observeFor(walk).first())
        // Nothing to send back: they came from the cloud.
        nothingWaiting()

        // The category deleted there: the habit stays, in none.
        cloud.change(CloudTable.Categories, water.copy(deleted = true))
        cloud.change(CloudTable.Habits, cloud.habit(readId)!!.copy(categoryId = null))
        sync.sync()
        assertEquals(emptyList<Category>(), categories.observeAll().first())
        assertNull(habits.getById(read)!!.categoryId)
        // Removed there with its stats kept: it leaves Home here, history and all kept.
        cloud.change(CloudTable.Habits, cloud.habit(readId)!!.copy(deletedOn = today))
        sync.sync()
        assertEquals(today, habits.getById(read)!!.deletedOn)
        assertEquals(1, ticks.observeFor(read).first().size)
        nothingWaiting()
    }

    @Test
    fun aChangeOfDays_goesBothWays_withTheDaysBeforeIt() = runBlocking {
        val pushups = addHabit("Pushups")
        signIn()
        val id = uuidOf(pushups)

        // Here: Mondays and Thursdays from today on.
        habits.changeSchedule(pushups, Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)), today)
        sync.sync()
        val up = cloud.habit(id)!!
        assertEquals(1 or 8, up.days)
        assertEquals(0, up.monthDays)
        assertEquals("2026-12-13:w1234567", up.pastSchedules)
        nothingWaiting()

        // There: the 1st and 15th of the month from tomorrow on. It comes down whole, past and all.
        cloud.change(
            CloudTable.Habits,
            up.copy(days = 127, monthDays = 1 or (1 shl 14), pastSchedules = "2026-12-13:w1234567;2026-12-14:w14"),
        )
        sync.sync()
        val here = habits.getById(pushups)!!
        assertEquals(Schedule.Monthly(setOf(1, 15)), here.schedule)
        assertEquals(
            listOf(
                PastSchedule(today.minusDays(1), Schedule.EveryDay),
                PastSchedule(today, Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY))),
            ),
            here.pastSchedules,
        )
        assertTrue(here.isDueOn(today))              // a Monday, by the days it had today
        assertFalse(here.isDueOn(today.plusDays(3))) // Thursday the 17th: not the 1st or 15th
        nothingWaiting()
    }

    @Test
    fun theLastChangeWins_butADeletedHabitStaysDeleted() = runBlocking {
        val read = addHabit("Read")
        val walk = addHabit("Walk")
        signIn()
        val (readId, walkId) = listOf(uuidOf(read), uuidOf(walk))

        // The other device renames it; then, before this phone has synced, it is renamed here too.
        cloud.change(CloudTable.Habits, cloud.habit(readId)!!.copy(name = "There"))
        habits.update(habits.getById(read)!!.copy(name = "Here"))
        sync.sync()
        assertEquals("Here", cloud.habit(readId)?.name)
        assertEquals("Here", habits.getById(read)!!.name)
        // Then the other device changes it again: that's the latest now.
        cloud.change(CloudTable.Habits, cloud.habit(readId)!!.copy(name = "There Again"))
        sync.sync()
        assertEquals("There Again", habits.getById(read)!!.name)

        // Deleted there while edited here: the edit doesn't bring it back, here or there.
        cloud.change(CloudTable.Habits, cloud.habit(walkId)!!.copy(deleted = true))
        habits.update(habits.getById(walk)!!.copy(name = "Walk Far"))
        sync.sync()
        assertEquals(true, cloud.habit(walkId)?.deleted)
        assertNull(habits.getById(walk))

        // Deleted here while edited there: likewise.
        habits.remove(listOf(read), keepStats = false, today = today)
        cloud.change(CloudTable.Habits, cloud.habit(readId)!!.copy(name = "Edited There"))
        sync.sync()
        assertEquals(true, cloud.habit(readId)?.deleted)
        assertNull(named("Edited There"))
        nothingWaiting()
    }

    @Test
    fun untickedThenTickedAgain_beforeASync_staysTicked() = runBlocking {
        val read = addHabit("Read")
        ticks.markDone(Completion(read, today))
        signIn()
        val readId = uuidOf(read)

        ticks.markNotDone(read, today)
        ticks.markMinimal(read, today)
        sync.sync()
        assertEquals(CloudCompletion(readId, today, minimal = true), cloud.tick(readId, today))
        assertEquals(listOf(Completion(read, today, minimal = true)), ticks.observeFor(read).first())

        // Ticked and unticked again before it ever went up: the cloud ends up without it.
        ticks.markDone(Completion(read, today.minusDays(2)))
        ticks.markNotDone(read, today.minusDays(2))
        sync.sync()
        assertTrue(cloud.tick(readId, today.minusDays(2))?.deleted ?: true)
        nothingWaiting()
    }

    @Test
    fun aRowReferringToOneNotSeenYet_bringsThatOneDown() = runBlocking {
        signIn()
        // Another device makes a category and a habit in it, and ticks it, while this phone is
        // between pulling one table and the next.
        val water = CloudCategory(newUuid(), "Water", "sky", "drop")
        val swim = cloudHabit("Swim", categoryId = water.id)
        cloud.beforePull = { table ->
            if (table == CloudTable.Completions) {
                cloud.beforePull = {}
                cloud.change(CloudTable.Categories, water)
                cloud.change(CloudTable.Habits, swim)
                cloud.change(CloudTable.Completions, CloudCompletion(swim.id, today, minimal = false))
            }
        }
        sync.sync()

        val here = named("Swim")!!
        assertEquals("Water", categories.getById(here.categoryId!!)!!.name)
        assertEquals(listOf(Completion(here.id, today)), ticks.observeFor(here.id).first())
        nothingWaiting()
    }

    @Test
    fun offline_changesWait_andGoUpLater() = runBlocking {
        signIn()
        cloud.offline = true
        val read = addHabit("Read")
        sync.sync()

        assertEquals(SyncStatus.Offline, (sync.state.value as CloudState.SignedIn).status)
        assertEquals(listOf("Read"), db.syncDao().unsyncedHabits().map { it.habit.name })

        cloud.offline = false
        sync.sync()
        assertEquals("Read", cloud.habit(uuidOf(read))?.name)
        assertTrue((sync.state.value as CloudState.SignedIn).status is SyncStatus.Synced)
        nothingWaiting()
    }

    @Test
    fun aChangeHere_goesUpByItself() = runBlocking {
        sync = engine(syncOnChange = true)
        signIn()
        val read = addHabit("Read")
        ticks.markDone(Completion(read, today))
        val readId = uuidOf(read)
        withTimeout(5_000) {
            while (cloud.tick(readId, today) == null) yield()
        }
        assertEquals("Read", cloud.habit(readId)?.name)
    }

    @Test
    fun aTokenIsReused_renewedWhenTurnedDown_andAnEndedSessionSignsOut() = runBlocking {
        signIn()
        addHabit("Read")
        sync.sync()
        assertEquals(1, cloud.tokensIssued)

        cloud.expireNextJwt = true
        addHabit("Walk")
        sync.sync()
        assertEquals(2, cloud.tokensIssued)
        assertEquals(setOf("Read", "Walk"), cloud.rows(CloudTable.Habits).values.map { it.name }.toSet())

        // Signed out elsewhere (or the session ran out): the phone signs out and keeps its habits.
        cloud.expireNextJwt = true
        cloud.sessionEnded = true
        addHabit("Cook")
        sync.sync()
        val state = sync.state.value
        assertTrue(state is CloudState.SignedOut && state.note != null)
        assertFalse(sync.signedIn)
        assertEquals(setOf("Read", "Walk", "Cook"), habits.observeActive().first().map { it.name }.toSet())
    }

    @Test
    fun signingOut_keepsWhatsOnThePhone_andStopsSyncing() = runBlocking {
        addHabit("Read")
        signIn()

        sync.signOut()
        assertEquals(CloudState.SignedOut(), sync.state.value)
        withTimeout(5_000) { while (cloud.signedOut.isEmpty()) yield() }
        assertEquals(listOf("session=1"), cloud.signedOut)

        addHabit("Walk")
        sync.sync()
        assertEquals(setOf("Read", "Walk"), habits.observeActive().first().map { it.name }.toSet())
        assertEquals(listOf("Read"), cloud.rows(CloudTable.Habits).values.map { it.name })
    }

    /** What the Data API is sent and reads back: real org.json, so it runs here, not on the JVM. */
    @Test
    fun rowsReadBackAsTheyWereWritten() {
        val habit = cloudHabit("Read").copy(
            deletedOn = today,
            categoryId = null,
            days = 96,
            monthDays = 1 shl 30,
            pastSchedules = "2026-12-01:w14",
        )
        val json = CloudTable.Habits.toJson(habit)
        // A deletion is never sent for habits, but "back on Home" (null) must be.
        assertFalse(json.has("deleted"))
        assertTrue(json.has("deleted_on") && json.has("category_id") && json.isNull("category_id"))
        json.put("deleted", false).put("updated_at", "2026-12-14T08:00:00+00:00")
        assertEquals(habit, CloudTable.Habits.fromJson(JSONObject(json.toString())))

        val water = CloudCategory(newUuid(), "Water", "sky", "drop")
        val back = CloudTable.Categories.toJson(water).put("deleted", true)
        assertEquals(water.copy(deleted = true), CloudTable.Categories.fromJson(back))

        val tick = CloudCompletion(newUuid(), today, minimal = true, deleted = true)
        assertEquals(tick, CloudTable.Completions.fromJson(CloudTable.Completions.toJson(tick)))
        assertEquals("${tick.habitId}/$today", CloudTable.Completions.key(tick))
    }
}
