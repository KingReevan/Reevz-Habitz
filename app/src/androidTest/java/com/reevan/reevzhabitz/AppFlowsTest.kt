package com.reevan.reevzhabitz

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.data.Completion
import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.data.HabitDatabase
import com.reevan.reevzhabitz.data.HomeSort
import com.reevan.reevzhabitz.data.MINIMAL_PER_MONTH
import com.reevan.reevzhabitz.data.ThemeMode
import com.reevan.reevzhabitz.data.Weekdays
import com.reevan.reevzhabitz.timer.ONE_MINUTE
import com.reevan.reevzhabitz.timer.TimerController
import com.reevan.reevzhabitz.timer.TimerNotifications
import com.reevan.reevzhabitz.timer.TimerState
import com.reevan.reevzhabitz.timer.formatTimer
import com.reevan.reevzhabitz.timer.preset
import com.reevan.reevzhabitz.ui.habitform.ADVANCED_OPTIONS
import com.reevan.reevzhabitz.ui.habitform.CATEGORY
import com.reevan.reevzhabitz.util.ordinal
import com.reevan.reevzhabitz.data.schedule
import com.reevan.reevzhabitz.data.Schedule
import com.reevan.reevzhabitz.data.PastSchedule
import com.reevan.reevzhabitz.ui.habitform.DAYS_OF_THE_WEEK
import com.reevan.reevzhabitz.ui.habitform.DAYS_OF_THE_MONTH
import com.reevan.reevzhabitz.ui.categories.CATEGORY_NAME
import com.reevan.reevzhabitz.ui.statistics.CATEGORY_STATS
import com.reevan.reevzhabitz.ui.statistics.HABIT_STATS
import com.reevan.reevzhabitz.ui.categories.NEW_CATEGORY
import com.reevan.reevzhabitz.ui.habitform.MINIMAL_VERSION
import com.reevan.reevzhabitz.ui.home.MINIMAL_COMPLETION
import com.reevan.reevzhabitz.ui.habitorder.MOVE_DOWN
import com.reevan.reevzhabitz.ui.habitorder.MOVE_UP
import com.reevan.reevzhabitz.ui.common.BREADCRUMBS_TAG
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * End-to-end flows through the real app: real Activity, real database, real "today".
 *
 * **Wipes the app's database before every test. Emulator only** — run with
 * `ANDROID_SERIAL=emulator-5554` whenever the phone is plugged in (see CLAUDE.md).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppFlowsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = HabitDatabase.getInstance(context)
    private val today: LocalDate = LocalDate.now()

    private val timer = TimerController.get(context)

    /**
     * Runs before the Activity starts, so every test opens on an empty app with no timer going.
     * Notifications are allowed up front: the permission prompt on the first timer Start would
     * otherwise cover the app.
     */
    @get:Rule(order = 0)
    val emptyDatabase = object : ExternalResource() {
        override fun before() {
            // Signed out: these flows must never reach the cloud (nor pull from it).
            (context as ReevzHabitzApplication).cloud.signOut()
            db.clearAllTables()
            timer.reset()
            timer.saved.value.forEach(timer::delete)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                    context.packageName,
                    Manifest.permission.POST_NOTIFICATIONS,
                )
            }
        }
    }

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    // ---- helpers ---------------------------------------------------------------------------

    private fun habit(
        name: String,
        start: LocalDate = today,
        createdAt: Long = System.currentTimeMillis(),
        color: String = "teal",
        icon: String = "run",
        days: Set<DayOfWeek> = Weekdays.EveryDay,
        position: Int = 0,
        minimal: String = "A little $name.",
    ) = Habit(
        name = name,
        description = "About $name.",
        minimalDescription = minimal,
        colorKey = color,
        iconKey = icon,
        startDate = start,
        createdAt = createdAt,
        days = days,
        homePosition = position,
    )

    private fun insert(vararg habits: Habit): List<Long> = runBlocking {
        habits.map { db.habitDao().insert(it) }
    }

    private fun waitForText(text: String, timeoutMillis: Long = 10_000) =
        rule.waitUntilAtLeastOneExists(hasText(text), timeoutMillis)

    private fun waitFor(timeoutMillis: Long = 10_000, condition: () -> Boolean) =
        rule.waitUntil(timeoutMillis) { condition() }

    /** Where [text]'s node starts, even scrolled off screen (bounds would be clipped to it). */
    private fun top(text: String): Float =
        rule.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y

    /** The breadcrumb trail as shown, e.g. ["Home", "Menu", "Settings"]. */
    private fun crumbs(): List<String> {
        val trail = rule.onNodeWithTag(BREADCRUMBS_TAG, useUnmergedTree = true).fetchSemanticsNode()
        val texts = mutableListOf<String>()
        fun walk(node: SemanticsNode) {
            node.config.getOrNull(SemanticsProperties.Text)?.let { parts ->
                texts += parts.joinToString("") { it.text }
            }
            node.children.forEach(::walk)
        }
        walk(trail)
        return texts
    }

    private fun waitForCrumbs(vararg expected: String) =
        rule.waitUntil(10_000) { runCatching { crumbs() == expected.toList() }.getOrDefault(false) }

    private fun crumb(name: String) =
        rule.onNode(hasText(name) and hasAnyAncestor(hasTestTag(BREADCRUMBS_TAG)))

    private fun openMenu() {
        rule.waitUntilAtLeastOneExists(hasContentDescription("Menu"), 10_000)
        rule.onNodeWithContentDescription("Menu").performClick()
        waitForText("ADD HABIT")
    }

    private fun openFromMenu(button: String) {
        openMenu()
        rule.onNodeWithText(button).performClick()
    }

    /** The stored habit with this exact name, deleted or not. */
    private fun stored(name: String): Habit? {
        val id = db.openHelper.readableDatabase
            .query("SELECT id FROM habits WHERE name = ?", arrayOf(name))
            .use { if (it.moveToFirst()) it.getLong(0) else return null }
        return runBlocking { db.habitDao().getById(id) }
    }

    private fun isDone(id: Long, day: LocalDate = today): Boolean =
        db.openHelper.readableDatabase.query(
            "SELECT 1 FROM completions WHERE habitId = ? AND date = ?",
            arrayOf(id, day.toEpochDay()),
        ).use { it.moveToFirst() }

    private fun isMinimal(id: Long, day: LocalDate = today): Boolean =
        db.openHelper.readableDatabase.query(
            "SELECT 1 FROM completions WHERE habitId = ? AND date = ? AND minimal = 1",
            arrayOf(id, day.toEpochDay()),
        ).use { it.moveToFirst() }

    /** Holds a habit's card on Home, opening its menu. */
    private fun hold(name: String) {
        rule.onNodeWithText(name).performTouchInput { longClick() }
    }

    /** A check section showing a dash: done minimally. */
    private val doneMinimally =
        SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Indeterminate)

    private fun menuClosed() =
        rule.onAllNodesWithText(MINIMAL_COMPLETION).fetchSemanticsNodes().isEmpty()

    /** Stores a category holding [habitIds] and returns its id. */
    private fun category(
        name: String,
        vararg habitIds: Long,
        color: String = "coral",
        icon: String = "heart",
    ): Long = runBlocking {
        db.categoryDao().create(Category(name = name, colorKey = color, iconKey = icon), habitIds.toList())
    }

    private fun categoryOf(id: Long): Long? = runBlocking { db.habitDao().getById(id)!!.categoryId }

    /** Inserts [habits], all in one category ("General", made here), as every habit now is. */
    private fun insertInCategory(vararg habits: Habit): List<Long> {
        val ids = insert(*habits)
        category("General", *ids.toLongArray())
        return ids
    }

    /** Picks [name] in the habit form's Category field. */
    private fun pickCategory(name: String) {
        rule.onNodeWithText(CATEGORY).performScrollTo().performClick()
        rule.onNode(hasText(name) and hasAnyAncestor(isPopup())).performClick()
    }

    private fun storedCategory(name: String): Category? = runBlocking {
        db.categoryDao().observeAll().first().firstOrNull { it.name == name }
    }

    private fun waitForEmptyCategories() =
        rule.waitUntilAtLeastOneExists(hasText("No categories yet.", substring = true), 10_000)

    private fun completionCount(): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM completions").use {
            it.moveToFirst()
            it.getInt(0)
        }

    // ---- Home --------------------------------------------------------------------------------

    @Test
    fun home_showsOnlyHabitsDueToday() {
        insert(
            habit("Started Earlier", start = today.minusDays(5)),
            habit("Starts Today"),
            habit("Starts Tomorrow", start = today.plusDays(1)),
        )
        waitForText("Started Earlier")
        rule.onNodeWithText("Starts Today").assertIsDisplayed()
        rule.onNodeWithText("Starts Tomorrow").assertDoesNotExist()
    }

    @Test
    fun home_showsAHabitOnlyOnItsWeekdays() {
        val todays = today.dayOfWeek
        insert(
            habit("On Today", days = setOf(todays)),
            habit("On Every Other Day", days = Weekdays.EveryDay - todays),
            habit("Every Day"),
        )
        waitForText("On Today")
        rule.onNodeWithText("Every Day").assertIsDisplayed()
        rule.onNodeWithText("On Every Other Day").assertDoesNotExist()
    }

    @Test
    fun home_emptyState() {
        waitForText("No habits for today.\nAdd one from the menu.")
    }

    @Test
    fun home_tickingCrossesOffAndSinksToTheBottom_untickAsksFirst() {
        val (alpha, _) = insert(habit("Alpha", position = 0), habit("Bravo", position = 1))
        waitForText("Alpha")
        assertTrue("Habit Order: Alpha first", top("Alpha") < top("Bravo"))

        rule.onNodeWithContentDescription("Alpha").performClick()
        waitFor { isDone(alpha) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Alpha").assertIsOn()
        waitFor { top("Alpha") > top("Bravo") }

        // Untick: asks first. Cancel keeps it done.
        rule.onNodeWithContentDescription("Alpha").performClick()
        waitForText("Mark as not done?")
        rule.onNodeWithText("Cancel").performClick()
        assertTrue(isDone(alpha))
        rule.onNodeWithContentDescription("Alpha").assertIsOn()

        // Confirm makes it not done, and it rises back above Bravo.
        rule.onNodeWithContentDescription("Alpha").performClick()
        waitForText("Mark as not done?")
        rule.onNodeWithText("Confirm").performClick()
        waitFor { !isDone(alpha) }
        rule.onNodeWithContentDescription("Alpha").assertIsOff()
        waitFor { top("Alpha") < top("Bravo") }
    }

    private fun exists(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun home_tickingTheLastHabit_popsAStar_thenTheCardStaysUntilAnUntick() {
        val (alpha, bravo) = insert(habit("Alpha"), habit("Bravo"))
        waitForText("Alpha")

        rule.onNodeWithContentDescription("Alpha").performClick()
        waitFor { isDone(alpha) }
        rule.waitForIdle()
        assertFalse("Not the last habit: no star", exists("celebrationStar"))
        assertFalse("Not all done: no card", exists("allDoneCard"))

        rule.onNodeWithContentDescription("Bravo").performClick()
        waitFor { exists("celebrationStar") }
        waitForText("Everything is complete. Fantastic!")
        // The star is only a moment; the card stays.
        waitFor { !exists("celebrationStar") }
        rule.onNodeWithTag("allDoneCard").assertIsDisplayed()
        assertTrue(isDone(bravo))

        rule.onNodeWithContentDescription("Alpha").performClick()
        waitForText("Mark as not done?")
        rule.onNodeWithText("Confirm").performClick()
        waitFor { !exists("allDoneCard") }
        assertFalse(exists("celebrationStar"))
    }

    @Test
    fun home_aDayAlreadyComplete_showsTheCardButNoStar() {
        val (id) = insert(habit("Finished"))
        runBlocking { db.completionDao().markDone(Completion(id, today)) }
        waitForText("Everything is complete. Fantastic!")
        rule.waitForIdle()
        assertFalse(exists("celebrationStar"))
    }

    @Test
    fun home_untickPromptCloses_ifTheHabitStopsBeingDoneWhileItIsOpen() {
        // What midnight does to an open "Mark as not done?" prompt: the new day has no tick, so
        // the habit is no longer done. Simulated by removing today's tick directly.
        val (id) = insert(habit("Stale Prompt"))
        runBlocking { db.completionDao().markDone(Completion(id, today)) }
        waitForText("Stale Prompt")
        rule.waitUntil(10_000) {
            runCatching { rule.onNodeWithContentDescription("Stale Prompt").assertIsOn() }.isSuccess
        }
        rule.onNodeWithContentDescription("Stale Prompt").performClick()
        waitForText("Mark as not done?")

        runBlocking { db.completionDao().markNotDone(id, today) }

        rule.waitUntil(10_000) {
            rule.onAllNodesWithText("Mark as not done?").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun home_followsTheHabitOrder_andHasNoSortButton() {
        val now = System.currentTimeMillis()
        insert(
            habit("Middle", createdAt = now - 2_000, position = 2),
            habit("Zed Oldest", createdAt = now - 3_000, position = 0),
            habit("Apple Newest", createdAt = now - 1_000, position = 1),
        )
        waitForText("Middle")
        // Neither A to Z nor by date: the order set in Habit Order.
        assertEquals(
            listOf("Zed Oldest", "Apple Newest", "Middle"),
            listOf("Apple Newest", "Middle", "Zed Oldest").sortedBy { top(it) },
        )
        rule.onNodeWithContentDescription("Change sort", substring = true).assertDoesNotExist()
    }

    // ---- Minimal completion ------------------------------------------------------------------

    @Test
    fun home_holdingAHabit_minimalCompletion_crossesItOffWithADash_untickGivesItBack() {
        val (alpha, _) = insert(
            habit("Alpha", position = 0, minimal = "Just a page."),
            habit("Bravo", position = 1),
        )
        waitForText("Alpha")

        hold("Alpha")
        waitForText(MINIMAL_COMPLETION)
        rule.onNodeWithText("Just a page.").assertIsDisplayed()
        rule.onNodeWithText("$MINIMAL_PER_MONTH of $MINIMAL_PER_MONTH left this month").assertIsDisplayed()
        rule.onNodeWithText(MINIMAL_COMPLETION).assertIsEnabled().performClick()

        waitFor { isMinimal(alpha) }
        waitFor { menuClosed() }
        // Crossed off and sunk like any tick, with a dash in the box.
        waitFor { runCatching { rule.onNodeWithContentDescription("Alpha").assert(doneMinimally) }.isSuccess }
        waitFor { top("Alpha") > top("Bravo") }

        // Holding it again: already done for today.
        hold("Alpha")
        waitForText("Done minimally today")
        rule.onNodeWithText(MINIMAL_COMPLETION).assertIsNotEnabled()
        Espresso.pressBack()
        waitFor { menuClosed() }

        // Unticking asks as usual, and gives this month's minimal completion back.
        rule.onNodeWithContentDescription("Alpha").performClick()
        waitForText("Mark as not done?")
        rule.onNodeWithText(
            "“Alpha” will go back to not done for today, and its minimal completion back to " +
                "this month's.",
        ).assertIsDisplayed()
        rule.onNodeWithText("Confirm").performClick()
        waitFor { !isDone(alpha) }
        rule.onNodeWithContentDescription("Alpha").assertIsOff()
        hold("Alpha")
        waitForText("$MINIMAL_PER_MONTH of $MINIMAL_PER_MONTH left this month")
    }

    @Test
    fun home_aFullyTickedHabit_isOfferedNoMinimalCompletion() {
        val (id) = insert(habit("Full"), habit("Other"))
        runBlocking { db.completionDao().markDone(Completion(id, today)) }
        waitForText("Full")
        waitFor { runCatching { rule.onNodeWithContentDescription("Full").assertIsOn() }.isSuccess }
        hold("Full")
        waitForText("Already done today")
        rule.onNodeWithText(MINIMAL_COMPLETION).assertIsNotEnabled().performClick()
        rule.waitForIdle()
        assertFalse(isMinimal(id))
    }

    @Test
    fun home_minimalCompletion_fourAMonth_thenSaysWhenMoreCome() {
        val (id) = insert(habit("Busy Month"))
        // This month's four already used, on days other than today.
        val month = YearMonth.from(today)
        runBlocking {
            (1..month.lengthOfMonth()).map(month::atDay).filter { it != today }
                .take(MINIMAL_PER_MONTH)
                .forEach { assertTrue(db.completionDao().markMinimal(id, it)) }
        }
        waitForText("Busy Month")
        hold("Busy Month")
        val next = month.plusMonths(1).atDay(1)
            .format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault()))
        waitForText("All $MINIMAL_PER_MONTH used this month. More on $next.")
        rule.onNodeWithText(MINIMAL_COMPLETION).assertIsNotEnabled().performClick()
        rule.waitForIdle()
        assertFalse(isDone(id))
    }

    @Test
    fun home_minimalMenuSurvivesRotation_andFinishingTheDayMinimallyStillCelebrates() {
        val (id) = insert(habit("Turned"))
        waitForText("Turned")
        hold("Turned")
        waitForText("$MINIMAL_PER_MONTH of $MINIMAL_PER_MONTH left this month")
        rule.activityRule.scenario.recreate()
        waitForText("$MINIMAL_PER_MONTH of $MINIMAL_PER_MONTH left this month")
        rule.onNodeWithText(MINIMAL_COMPLETION).performClick()
        waitFor { isMinimal(id) }
        waitForText("Everything is complete. Fantastic!")
    }

    @Test
    fun aHabitFromBeforeMinimalCompletion_saysToAddOne_andEditAsksForIt() {
        val (id) = insertInCategory(habit("Old Habit", minimal = ""))
        waitForText("Old Habit")
        hold("Old Habit")
        waitForText("Add a minimal version in Edit Habit first")
        rule.onNodeWithText(MINIMAL_COMPLETION).assertIsNotEnabled()
        Espresso.pressBack()
        waitFor { menuClosed() }

        openFromMenu("EDIT HABIT")
        waitForText("Old Habit")
        rule.onNodeWithText("Old Habit").performClick()
        waitForText("Save")
        rule.onNodeWithContentDescription("Coffee").performScrollTo().performClick()
        rule.onNodeWithText("Save").assertIsNotEnabled()
        rule.onNodeWithText(MINIMAL_VERSION).performScrollTo().performTextInput("Just start it.")
        rule.onNodeWithText("Save").assertIsEnabled().performClick()
        waitFor { runBlocking { db.habitDao().getById(id)!!.minimalDescription } == "Just start it." }
        assertEquals("coffee", runBlocking { db.habitDao().getById(id)!!.iconKey })
    }

    @Test
    fun statistics_aMinimalDayIsARing_inTheStreakButNotInDaysDone() {
        val (id) = insert(habit("Partly", start = today.minusDays(2)))
        val yesterday = today.minusDays(1)
        runBlocking {
            db.completionDao().markDone(Completion(id, today.minusDays(2)))
            db.completionDao().markMinimal(id, yesterday)
            db.completionDao().markDone(Completion(id, today))
        }
        openFromMenu("STATISTICS")
        waitForText("Partly")
        rule.onNodeWithText("Partly").performClick()
        waitForCrumbs("Home", "Menu", "Statistics", "Stats")
        rule.onNodeWithText("Partly").performClick()               // the strip
        waitForText("Days done")
        rule.onNodeWithText("2/3").assertIsDisplayed()
        rule.onNodeWithText("Done minimally").assertIsDisplayed()
        rule.onNodeWithText("1 day").assertIsDisplayed()
        rule.onAllNodesWithText("3 days").assertCountEquals(2)    // current and longest streak

        if (YearMonth.from(yesterday) != YearMonth.from(today)) {
            rule.onNodeWithContentDescription("Previous month").performClick()
        }
        rule.onNodeWithContentDescription("${yesterday.dayOfMonth}, done minimally").assertExists()
    }

    // ---- Categories ------------------------------------------------------------------------

    @Test
    fun categories_createWithHabits_thenEdit_untickingAsksWhereTo_andOnlyAnEmptyOneDeletes() {
        val (jog, swim, _) = insert(habit("Jog"), habit("Laps"), habit("Read Daily"))
        runBlocking { db.completionDao().markDone(Completion(jog, today)) }
        val pool = category("Pool", color = "teal")
        openFromMenu("CATEGORIES")
        waitForCrumbs("Home", "Menu", "Categories")
        waitForText("Pool")

        rule.onNodeWithText(NEW_CATEGORY).performClick()
        waitForCrumbs("Home", "Menu", "Categories", "New")
        val create = rule.onNodeWithText("Create")
        create.assertIsNotEnabled()
        // The habits come before the tall colour and icon grids.
        assertTrue(top(CATEGORY_NAME) < top("Habits"))
        assertTrue(top("Habits") < top("Colour"))
        // Pool's colour can't be picked: the colour tells the category.
        rule.onNodeWithContentDescription("Teal, used by Pool").performScrollTo().assertIsNotEnabled()

        rule.onNodeWithText(CATEGORY_NAME).performTextInput("cardio")
        rule.onNodeWithContentDescription("Jog").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Laps").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Coral").performScrollTo().performClick()
        create.assertIsNotEnabled()
        rule.onNodeWithContentDescription("Heart").performScrollTo().performClick()
        create.assertIsEnabled().performClick()

        waitForCrumbs("Home", "Menu", "Categories")
        waitForText("Cardio")                                       // capitalised like a habit
        rule.onNodeWithText("2 habits").assertIsDisplayed()
        val cardio = storedCategory("Cardio")!!
        assertEquals("coral", cardio.colorKey)
        assertEquals("heart", cardio.iconKey)
        assertEquals(cardio.id, categoryOf(jog))
        assertEquals(cardio.id, categoryOf(swim))
        assertNull(stored("Read Daily")!!.categoryId)

        // Its page: nothing changed yet, so no Save; an unsaved change asks before leaving.
        rule.onNodeWithText("Cardio").performClick()
        waitForCrumbs("Home", "Menu", "Categories", "Edit")
        waitForText("Save")
        rule.onNodeWithText("Save").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Sky").performScrollTo().performClick()
        Espresso.pressBack()
        waitForText("Discard changes?")
        rule.onNodeWithText("Discard").performClick()
        waitForCrumbs("Home", "Menu", "Categories")
        assertEquals("coral", storedCategory("Cardio")!!.colorKey)

        // Unticking Laps asks where it goes: Cancel keeps it here, Pool takes it.
        rule.onNodeWithText("Cardio").performClick()
        waitForText("Save")
        rule.onNodeWithContentDescription("Laps").performScrollTo().performClick()
        waitForText("Move “Laps” to…")
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithText("Save").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Laps").performScrollTo().performClick()
        waitForText("Move “Laps” to…")
        rule.onNode(hasText("Pool") and hasAnyAncestor(isDialog())).performClick()
        rule.onNodeWithText("Moves to Pool").performScrollTo().assertIsDisplayed()

        // Delete with Jog still in it: says to move it first, and deletes nothing.
        rule.onNodeWithText("Delete").performClick()
        waitForText("Move its habits first")
        rule.onNodeWithText("OK").performClick()
        assertNotNull(storedCategory("Cardio"))

        rule.onNodeWithText("Save").assertIsEnabled().performClick()
        waitForCrumbs("Home", "Menu", "Categories")
        waitForText("1 habit")
        assertEquals(pool, categoryOf(swim))
        assertEquals(cardio.id, categoryOf(jog))

        // Jog to Pool too; then, empty, it deletes, leaving Jog and its tick untouched.
        val ticks = completionCount()
        rule.onNodeWithText("Cardio").performClick()
        waitForText("Save")
        rule.onNodeWithContentDescription("Jog").performScrollTo().performClick()
        waitForText("Move “Jog” to…")
        rule.onNode(hasText("Pool") and hasAnyAncestor(isDialog())).performClick()
        rule.onNodeWithText("Save").performClick()
        waitForCrumbs("Home", "Menu", "Categories")
        waitFor { categoryOf(jog) == pool }
        rule.onNodeWithText("Cardio").performClick()
        waitForText("Save")
        rule.onNodeWithText("Delete").performClick()
        waitForText("Delete “Cardio”?")
        rule.onNodeWithText("It has no habits in it.").assertIsDisplayed()
        rule.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
        waitForCrumbs("Home", "Menu", "Categories")
        waitFor { storedCategory("Cardio") == null }
        assertEquals(pool, categoryOf(jog))
        assertEquals("Jog", stored("Jog")!!.name)
        assertEquals(ticks, completionCount())
        assertTrue(isDone(jog))
    }

    @Test
    fun categories_namesAreUnique_andAHabitInAnotherSaysSoAndMovesWhenTicked() {
        val (walkId) = insert(habit("Morning Walk"))
        val cardio = category("Cardio", walkId)
        openFromMenu("CATEGORIES")
        waitForText("Cardio")
        rule.onNodeWithText(NEW_CATEGORY).performClick()
        waitForText("Create")

        rule.onNodeWithText(CATEGORY_NAME).performTextInput(" CARDIO ")
        waitForText("There is already a category with this name.")
        rule.onNodeWithText("In Cardio").assertIsDisplayed()
        // Cardio's colour is taken too.
        rule.onNodeWithContentDescription("Coral, used by Cardio").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithContentDescription("Sky").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Heart").performScrollTo().performClick()
        rule.onNodeWithText("Create").assertIsNotEnabled()

        rule.onNodeWithText(CATEGORY_NAME).performTextClearance()
        rule.onNodeWithText(CATEGORY_NAME).performTextInput("Fitness")
        rule.onNodeWithText("There is already a category with this name.").assertDoesNotExist()
        rule.onNodeWithContentDescription("Morning Walk").performScrollTo().performClick()
        rule.onNodeWithText("Create").assertIsEnabled().performClick()

        waitForCrumbs("Home", "Menu", "Categories")
        waitForText("Fitness")
        val fitness = storedCategory("Fitness")!!.id
        assertEquals(fitness, categoryOf(walkId))
        // Cardio is still there, empty now.
        assertEquals("Cardio", runBlocking { db.categoryDao().getById(cardio) }!!.name)
        rule.onNodeWithText("No habits").assertIsDisplayed()
    }

    @Test
    fun home_holdingAHabit_showsItsCategoryAboveMinimalCompletion() {
        val (walk, _) = insert(habit("In One", position = 0), habit("In None", position = 1))
        category("Cardio", walk)
        waitForText("In One")

        hold("In One")
        waitForText(MINIMAL_COMPLETION)
        val heading = rule.onNodeWithContentDescription("Category: Cardio")
        heading.assertIsDisplayed()
        assertTrue(
            heading.fetchSemanticsNode().positionInRoot.y <
                rule.onNodeWithText(MINIMAL_COMPLETION).fetchSemanticsNode().positionInRoot.y,
        )
        Espresso.pressBack()
        waitFor { menuClosed() }

        hold("In None")
        waitForText(MINIMAL_COMPLETION)
        rule.onAllNodes(hasContentDescription("Category:", substring = true)).assertCountEquals(0)
    }

    @Test
    fun addAndEditHabit_needACategory_andTheHabitTakesItsColour() {
        // With no categories yet, the field says to make one first, and Create can't be done.
        openFromMenu("ADD HABIT")
        waitForText("Create")
        rule.onNodeWithText("No categories yet. Make one in Menu > Categories first.").performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithText("Habit name").performTextInput("Brisk Walk")
        rule.onNodeWithText("Description").performTextInput("Thirty minutes.")
        rule.onNodeWithText(MINIMAL_VERSION).performTextInput("Ten minutes.")
        rule.onNodeWithContentDescription("Walk").performScrollTo().performClick()
        rule.onNodeWithText("Create").assertIsNotEnabled()
        Espresso.closeSoftKeyboard()
        Espresso.pressBack()
        waitForText("ADD HABIT")

        val cardio = category("Cardio")
        val mind = category("Mind", color = "sky")
        rule.onNodeWithText("ADD HABIT").performClick()
        waitForText("Create")
        // Between the text fields and the tall icon grid; no colour to pick.
        assertTrue(top("Start from") < top(CATEGORY))
        assertTrue(top(CATEGORY) < top("Icon"))
        rule.onNodeWithText("Colour").assertDoesNotExist()
        rule.onNodeWithText("Habit name").performTextInput("Brisk Walk")
        rule.onNodeWithText("Description").performTextInput("Thirty minutes.")
        rule.onNodeWithText(MINIMAL_VERSION).performTextInput("Ten minutes.")
        rule.onNodeWithContentDescription("Walk").performScrollTo().performClick()
        rule.onNodeWithText("Create").assertIsNotEnabled()
        pickCategory("Cardio")
        rule.onNodeWithText("The habit takes its colour.").assertIsDisplayed()
        rule.onNodeWithText("Create").assertIsEnabled().performClick()
        waitForText("ADD HABIT")
        assertEquals(cardio, stored("Brisk Walk")!!.categoryId)
        assertEquals("coral", stored("Brisk Walk")!!.colorKey)

        // Edit moves it; there's no "no category" to pick.
        rule.onNodeWithText("EDIT HABIT").performClick()
        waitForText("Brisk Walk")
        rule.onNodeWithText("Brisk Walk").performClick()
        waitForText("Save")
        rule.onNodeWithText(CATEGORY).performScrollTo().performClick()
        waitForText("Mind")
        rule.onNodeWithText("No category").assertDoesNotExist()
        rule.onNode(hasText("Mind") and hasAnyAncestor(isPopup())).performClick()
        rule.onNodeWithText("Save").assertIsEnabled().performClick()
        waitFor { stored("Brisk Walk")!!.categoryId == mind }
        // Shown in Mind's colour from now on; its own colour is untouched.
        assertEquals("coral", stored("Brisk Walk")!!.colorKey)
    }

    @Test
    fun statistics_aCategoryPage_addsUpItsHabits_andItsStreakNeedsEveryHabitDone() {
        val twoAgo = today.minusDays(2)
        val yesterday = today.minusDays(1)
        val (a, b, _) = insert(
            habit("Squats", start = twoAgo),
            habit("Plank", start = twoAgo),
            habit("Outside It", start = twoAgo),
        )
        category("Strength", a, b)
        runBlocking {
            listOf(twoAgo, yesterday, today).forEach { db.completionDao().markDone(Completion(a, it)) }
            db.completionDao().markDone(Completion(b, twoAgo))
            db.completionDao().markMinimal(b, yesterday)
        }

        openFromMenu("STATISTICS")
        waitForText("Squats")
        rule.onNodeWithText(CATEGORY_STATS).performClick()
        waitForText("Strength")
        rule.onNodeWithText("2 habits").assertIsDisplayed()

        rule.onNodeWithText("Strength").performClick()
        waitForCrumbs("Home", "Menu", "Statistics", "Stats")
        rule.onNodeWithText("Strength").performClick()              // the strip
        waitForText("Habit-days done")
        // Squats: 3 of 3 (today ticked counts). Plank: 1 full of 2 settled days, 1 minimal.
        rule.onNodeWithText("4/5").assertIsDisplayed()
        rule.onNodeWithText("Habit-days done minimally").assertIsDisplayed()
        // Both days before today had everything done; today, half done so far, doesn't break it.
        rule.onAllNodesWithText("2 days").assertCountEquals(2)

        rule.onNodeWithContentDescription("${today.dayOfMonth}, 1 of 2 done, today").assertExists()
        if (YearMonth.from(yesterday) == YearMonth.from(today)) {
            rule.onNodeWithContentDescription("${yesterday.dayOfMonth}, all done, some minimally")
                .assertExists()
        }
    }

    @Test
    fun statistics_toggleShowsHabitsOrCategories_neverBoth_andStartsOnHabits() {
        val (squats, _, _) = insert(
            habit("Squats", start = today.minusDays(1)),
            habit("Plank", start = today.minusDays(1)),
            habit("Gone Habit", start = today.minusDays(3)),
        )
        category("Strength", squats)
        category("Empty One")
        runBlocking { db.habitDao().remove(listOf(stored("Gone Habit")!!.id), true, today) }

        openFromMenu("STATISTICS")
        waitForText("Squats")
        // Habits by default: the habits and the Deleted section, no categories.
        rule.onNodeWithText(HABIT_STATS).assertIsSelected()
        rule.onNodeWithText(CATEGORY_STATS).assertIsNotSelected()
        rule.onNodeWithText("Deleted").assertIsDisplayed()
        rule.onNodeWithText("Strength").assertDoesNotExist()

        // Categories: only categories with history, and no habits.
        rule.onNodeWithText(CATEGORY_STATS).performClick()
        waitForText("Strength")
        rule.onNodeWithText(CATEGORY_STATS).assertIsSelected()
        rule.onNodeWithText("Squats").assertDoesNotExist()
        rule.onNodeWithText("Deleted").assertDoesNotExist()
        rule.onNodeWithText("Empty One").assertDoesNotExist()
        waitForCrumbs("Home", "Menu", "Statistics")

        // Still on Categories after a rotation and after coming back from a category's page.
        rule.activityRule.scenario.recreate()
        waitForText("Strength")
        rule.onNodeWithText("Strength").performClick()
        waitForCrumbs("Home", "Menu", "Statistics", "Stats")
        Espresso.pressBack()
        waitForText("Strength")
        rule.onNodeWithText(CATEGORY_STATS).assertIsSelected()

        // The toggle isn't a step for Back: Back goes to the Menu, and the next visit starts on
        // Habits again.
        Espresso.pressBack()
        waitForText("STATISTICS")
        rule.onNodeWithText("STATISTICS").performClick()
        waitForText("Squats")
        rule.onNodeWithText(HABIT_STATS).assertIsSelected()
    }

    @Test
    fun statistics_categoriesSide_saysWhyItIsEmpty() {
        insert(habit("Lonely", start = today.minusDays(1)))
        openFromMenu("STATISTICS")
        waitForText("Lonely")
        rule.onNodeWithText(CATEGORY_STATS).performClick()
        rule.waitUntilAtLeastOneExists(hasText("No categories yet.", substring = true), 10_000)

        category("Not Started", *insert(habit("Later", start = today.plusDays(3))).toLongArray())
        rule.waitUntilAtLeastOneExists(hasText("No category stats yet.", substring = true), 10_000)
    }

    // ---- Navigation ------------------------------------------------------------------------

    @Test
    fun navigation_breadcrumbsAndBack() {
        openMenu()
        waitForCrumbs("Home", "Menu")
        rule.onNodeWithText("SETTINGS").performClick()
        waitForCrumbs("Home", "Menu", "Settings")
        rule.onNodeWithContentDescription("Back").performClick()
        waitForText("ADD HABIT")
        Espresso.pressBack()
        rule.waitUntilAtLeastOneExists(hasContentDescription("Menu"))
    }

    @Test
    fun breadcrumbs_jumpStraightToAnyEarlierScreen() {
        insert(habit("Crumbed", start = today.minusDays(1)))
        openFromMenu("STATISTICS")
        waitForText("Crumbed")
        rule.onNodeWithText("Crumbed").performClick()
        waitForCrumbs("Home", "Menu", "Statistics", "Stats")
        crumb("Stats").assertHasNoClickAction()                 // the current screen

        crumb("Statistics").performClick()
        waitForCrumbs("Home", "Menu", "Statistics")
        rule.onNodeWithText("Crumbed").performClick()
        waitForCrumbs("Home", "Menu", "Statistics", "Stats")

        crumb("Menu").performClick()                            // two screens in one tap
        waitForCrumbs("Home", "Menu")
        rule.onNodeWithText("SETTINGS").performClick()
        waitForCrumbs("Home", "Menu", "Settings")

        crumb("Home").performClick()
        rule.waitUntilAtLeastOneExists(hasContentDescription("Menu"))
        rule.onNodeWithContentDescription("Back").assertDoesNotExist()
    }

    @Test
    fun breadcrumbs_fromAnEditorWithChanges_askThenGoWhereTapped() {
        val (id) = insertInCategory(habit("Guarded"))
        openFromMenu("EDIT HABIT")
        waitForText("Guarded")
        rule.onNodeWithText("Guarded").performClick()
        waitForText("Save")

        // Nothing changed: a crumb leaves at once.
        crumb("Menu").performClick()
        waitForCrumbs("Home", "Menu")

        rule.onNodeWithText("EDIT HABIT").performClick()
        waitForText("Guarded")
        rule.onNodeWithText("Guarded").performClick()
        waitForText("Save")
        rule.onNodeWithContentDescription("Coffee").performScrollTo().performClick()

        // Changed: asks first. Keep editing stays put with the change intact.
        crumb("Home").performClick()
        waitForText("Discard changes?")
        rule.onNodeWithText("Keep editing").performClick()
        waitForCrumbs("Home", "Menu", "Edit Habit", "Edit")
        rule.onNodeWithText("Save").assertIsEnabled()

        // Discard goes to the crumb that was tapped — the Menu, two screens up — not one back.
        crumb("Menu").performClick()
        waitForText("Discard changes?")
        rule.onNodeWithText("Discard").performClick()
        waitForCrumbs("Home", "Menu")
        rule.onNodeWithText("ADD HABIT").assertIsDisplayed()
        assertEquals("run", runBlocking { db.habitDao().getById(id)!!.iconKey })
    }

    @Test
    fun breadcrumbs_discardDialogSurvivesRotationAndKeepsItsTarget() {
        insertInCategory(habit("Rotated"))
        openFromMenu("EDIT HABIT")
        waitForText("Rotated")
        rule.onNodeWithText("Rotated").performClick()
        waitForText("Save")
        rule.onNodeWithContentDescription("Coffee").performScrollTo().performClick()
        crumb("Home").performClick()
        waitForText("Discard changes?")

        rule.activityRule.scenario.recreate()
        waitForText("Discard changes?")
        rule.onNodeWithText("Discard").performClick()
        rule.waitUntilAtLeastOneExists(hasContentDescription("Menu"))   // Home, as tapped
        rule.onNodeWithContentDescription("Back").assertDoesNotExist()
    }

    // ---- Add Habit -------------------------------------------------------------------------

    @Test
    fun addHabit_everyFieldRequired_capitalises_andCreatesForTomorrow() {
        category("Health", color = "sky")
        openFromMenu("ADD HABIT")
        waitForText("Create")
        val create = rule.onNodeWithText("Create")
        create.assertIsNotEnabled()

        // The minimal version follows Description; Start From comes next, then the category,
        // above the tall icon grid. No colour: the habit takes its category's.
        assertTrue(top("Description") < top(MINIMAL_VERSION))
        assertTrue(top(MINIMAL_VERSION) < top("Start from"))
        assertTrue(top("Start from") < top(CATEGORY))
        assertTrue(top(CATEGORY) < top("Icon"))
        rule.onNodeWithText("Colour").assertDoesNotExist()

        rule.onNodeWithText("Habit name").performTextInput("drink water")
        create.assertIsNotEnabled()
        rule.onNodeWithText("Description").performTextInput("Eight glasses.")
        create.assertIsNotEnabled()
        rule.onNodeWithText(MINIMAL_VERSION).performTextInput("Two glasses.")
        create.assertIsNotEnabled()
        pickCategory("Health")
        create.assertIsNotEnabled()
        rule.onNodeWithContentDescription("Water").performScrollTo().performClick()
        create.assertIsEnabled()
        // The minimal version is required too.
        rule.onNodeWithText(MINIMAL_VERSION).performScrollTo().performTextClearance()
        create.assertIsNotEnabled()
        rule.onNodeWithText(MINIMAL_VERSION).performTextInput("Two glasses.")
        create.assertIsEnabled()
        // Shown capitalised as typed. Scrolled back into view: picking the icon scrolled past it.
        rule.onNodeWithText("Drink Water").performScrollTo().assertIsDisplayed()

        create.performClick()
        waitForText("ADD HABIT")                                   // back on the Menu
        val saved = stored("Drink Water")!!
        assertEquals("Eight glasses.", saved.description)
        assertEquals("Two glasses.", saved.minimalDescription)
        assertEquals("sky", saved.colorKey)
        assertEquals("water", saved.iconKey)
        assertEquals(today.plusDays(1), saved.startDate)
    }

    private fun dayName(day: DayOfWeek) = day.getDisplayName(TextStyle.FULL, Locale.getDefault())

    @Test
    fun addHabit_advancedOptions_picksTheDays_andTheFormKeepsEverythingTyped() {
        category("Health", color = "sky")
        openFromMenu("ADD HABIT")
        waitForText("Create")
        rule.onNodeWithText("Habit name").performTextInput("gym day")
        rule.onNodeWithText("Description").performTextInput("Legs.")
        rule.onNodeWithText(MINIMAL_VERSION).performTextInput("Just squats.")
        pickCategory("Health")
        rule.onNodeWithContentDescription("Water").performScrollTo().performClick()

        // Every day by default.
        rule.onNodeWithContentDescription(ADVANCED_OPTIONS).performClick()
        waitForCrumbs("Home", "Menu", "Add Habit", "Advanced")
        rule.onNodeWithText("Every day").assertIsDisplayed()
        DayOfWeek.entries.forEach { rule.onNodeWithContentDescription(dayName(it)).assertIsOn() }

        // No days at all can't be created.
        DayOfWeek.entries.forEach { rule.onNodeWithContentDescription(dayName(it)).performClick() }
        rule.onNodeWithText("Pick at least one day.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performClick()
        waitForCrumbs("Home", "Menu", "Add Habit")
        rule.onNodeWithText("No days").assertIsDisplayed()
        rule.onNodeWithText("Create").assertIsNotEnabled()

        // Pick two; they survive a rotation on the options page.
        rule.onNodeWithContentDescription(ADVANCED_OPTIONS).performClick()
        waitForCrumbs("Home", "Menu", "Add Habit", "Advanced")
        rule.onNodeWithContentDescription(dayName(DayOfWeek.TUESDAY)).performClick()
        rule.onNodeWithContentDescription(dayName(DayOfWeek.FRIDAY)).performClick()
        rule.activityRule.scenario.recreate()
        waitForCrumbs("Home", "Menu", "Add Habit", "Advanced")
        rule.onNodeWithContentDescription(dayName(DayOfWeek.FRIDAY)).assertIsOn()
        rule.onNodeWithContentDescription(dayName(DayOfWeek.MONDAY)).assertIsOff()

        // System back returns to the form just as it was left, with the days shown in the bar.
        Espresso.pressBack()
        waitForCrumbs("Home", "Menu", "Add Habit")
        rule.onNodeWithText("Gym Day").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Tue, Fri").assertIsDisplayed()
        rule.onNodeWithText("Create").assertIsEnabled().performClick()

        waitForText("ADD HABIT")
        val saved = stored("Gym Day")!!
        assertEquals(setOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY), saved.days)
        assertEquals("sky", saved.colorKey)
        assertEquals("water", saved.iconKey)
    }

    @Test
    fun addHabit_daysOfTheMonth_makeAMonthlyHabit_andTheWeekdaysWaitAsTheyWere() {
        category("Health", color = "sky")
        openFromMenu("ADD HABIT")
        waitForText("Create")
        rule.onNodeWithText("Habit name").performTextInput("pay rent")
        rule.onNodeWithText("Description").performTextInput("Before the bank shuts.")
        rule.onNodeWithText(MINIMAL_VERSION).performTextInput("Set up the transfer.")
        pickCategory("Health")
        rule.onNodeWithContentDescription("Water").performScrollTo().performClick()

        rule.onNodeWithContentDescription(ADVANCED_OPTIONS).performClick()
        waitForCrumbs("Home", "Menu", "Add Habit", "Advanced")
        rule.onNodeWithContentDescription(dayName(DayOfWeek.MONDAY)).performClick() // a weekday off
        rule.onNodeWithText(DAYS_OF_THE_MONTH).performClick()
        rule.onNodeWithText("Pick at least one day.").assertIsDisplayed()
        rule.onNodeWithContentDescription("1st").performScrollTo().performClick()
        rule.onNodeWithContentDescription("31st").performScrollTo().performClick()
        rule.onNodeWithText("Monthly: 1st, 31st").assertIsDisplayed()
        rule.onNodeWithText("In a month without the 31st, that day is skipped.", substring = true)
            .performScrollTo().assertIsDisplayed()
        // The weekdays are kept as they were, should it go back to them.
        rule.onNodeWithText(DAYS_OF_THE_WEEK).performClick()
        rule.onNodeWithContentDescription(dayName(DayOfWeek.MONDAY)).assertIsOff()
        rule.onNodeWithContentDescription(dayName(DayOfWeek.TUESDAY)).assertIsOn()
        rule.onNodeWithText(DAYS_OF_THE_MONTH).performClick()
        rule.onNodeWithContentDescription("31st").assertIsOn()

        Espresso.pressBack()
        waitForCrumbs("Home", "Menu", "Add Habit")
        rule.onNodeWithText("Monthly: 1st, 31st").assertIsDisplayed()
        rule.onNodeWithText("Create").assertIsEnabled().performClick()
        waitForText("ADD HABIT")
        val saved = stored("Pay Rent")!!
        assertEquals(setOf(1, 31), saved.monthDays)
        assertEquals(Schedule.Monthly(setOf(1, 31)), saved.schedule)
    }

    @Test
    fun addHabit_advancedOptionsLeftAlone_makeAnEveryDayHabit() {
        category("Health", color = "sky")
        openFromMenu("ADD HABIT")
        waitForText("Create")
        rule.onNodeWithText("Habit name").performTextInput("daily")
        rule.onNodeWithText("Description").performTextInput("Every day.")
        rule.onNodeWithText(MINIMAL_VERSION).performTextInput("Once.")
        pickCategory("Health")
        rule.onNodeWithContentDescription("Water").performScrollTo().performClick()
        rule.onNodeWithText("Create").performClick()
        waitForText("ADD HABIT")
        assertEquals(Weekdays.EveryDay, stored("Daily")!!.days)
    }

    @Test
    fun addHabit_doubleTapOnCreate_makesOneHabitAndStopsAtTheMenu() {
        category("Health", color = "sky")
        openFromMenu("ADD HABIT")
        waitForText("Create")
        rule.onNodeWithText("Habit name").performTextInput("only once")
        rule.onNodeWithText("Description").performTextInput("Just one.")
        rule.onNodeWithText(MINIMAL_VERSION).performTextInput("Half of one.")
        pickCategory("Health")
        rule.onNodeWithContentDescription("Water").performScrollTo().performClick()

        // Both taps arrive before the screen can redraw and disable the button.
        rule.onNodeWithText("Create").performTouchInput {
            click()
            click()
        }

        waitForText("ADD HABIT")
        rule.waitForIdle()
        val count = db.openHelper.readableDatabase
            .query("SELECT COUNT(*) FROM habits WHERE name = 'Only Once'")
            .use { it.moveToFirst(); it.getInt(0) }
        assertEquals(1, count)
        rule.onNodeWithText("ADD HABIT").assertIsDisplayed()   // not popped past the Menu
    }

    @Test
    fun addHabit_rotatingRightAfterCreate_stillLeavesOnceWithOneHabit() {
        category("Health", color = "sky")
        openFromMenu("ADD HABIT")
        waitForText("Create")
        rule.onNodeWithText("Habit name").performTextInput("rotated create")
        rule.onNodeWithText("Description").performTextInput("Mid-save rotation.")
        rule.onNodeWithText(MINIMAL_VERSION).performTextInput("A turn.")
        pickCategory("Health")
        rule.onNodeWithContentDescription("Water").performScrollTo().performClick()

        // Rotate straight after Create, while the insert may still be running. Whichever finishes
        // first, the new screen must still leave, and Create must not be live again meanwhile.
        rule.onNodeWithText("Create").performClick()
        rule.activityRule.scenario.recreate()

        waitForText("ADD HABIT")
        rule.waitForIdle()
        val count = db.openHelper.readableDatabase
            .query("SELECT COUNT(*) FROM habits WHERE name = 'Rotated Create'")
            .use { it.moveToFirst(); it.getInt(0) }
        assertEquals(1, count)
        waitForCrumbs("Home", "Menu")
    }

    @Test
    fun editHabit_doubleTapOnSave_returnsToTheListOnce() {
        insertInCategory(habit("Twice Saved"))
        openFromMenu("EDIT HABIT")
        waitForText("Twice Saved")
        rule.onNodeWithText("Twice Saved").performClick()
        waitForText("Save")
        rule.onNodeWithContentDescription("Coffee").performScrollTo().performClick()
        rule.onNodeWithText("Save").performTouchInput {
            click()
            click()
        }
        waitForCrumbs("Home", "Menu", "Edit Habit")
        rule.waitForIdle()
        assertEquals(listOf("Home", "Menu", "Edit Habit"), crumbs())
    }

    @Test
    fun addHabit_formSurvivesRotation_andIsFreshOnNextVisit() {
        openFromMenu("ADD HABIT")
        waitForText("Create")
        category("Cardio")
        rule.onNodeWithText("Habit name").performTextInput("keep me")
        pickCategory("Cardio")

        rule.activityRule.scenario.recreate()
        waitForText("Keep Me")
        rule.onNodeWithText("Cardio").performScrollTo().assertIsDisplayed()  // in the Category field

        rule.onNodeWithContentDescription("Back").performClick()
        waitForText("ADD HABIT")
        rule.onNodeWithText("ADD HABIT").performClick()
        waitForText("Create")
        rule.onNodeWithText("Keep Me").assertDoesNotExist()
    }

    // ---- Remove Habit ----------------------------------------------------------------------

    @Test
    fun removeHabit_keepStatsThenDeleteForGood() {
        val (kept, gone) = insert(habit("Kept Habit"), habit("Gone Habit"))
        runBlocking { db.completionDao().markDone(Completion(gone, today)) }

        openFromMenu("REMOVE HABIT")
        waitForText("Kept Habit")
        rule.onNodeWithText("Remove Habit(s)").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Kept Habit").performClick()
        rule.onNodeWithText("1 selected").assertIsDisplayed()
        rule.onNodeWithText("Remove Habit(s)").performClick()
        waitForText("Remove this habit?")
        rule.onNodeWithText("Keep stats").assertIsOn()
        rule.onNodeWithText("Remove").performClick()
        waitForText("ADD HABIT")
        waitFor { runBlocking { db.habitDao().getById(kept)?.deletedOn } == today }

        rule.onNodeWithText("REMOVE HABIT").performClick()
        waitForText("Gone Habit")
        rule.onNodeWithText("Kept Habit").assertDoesNotExist()
        rule.onNodeWithContentDescription("Gone Habit").performClick()
        rule.onNodeWithText("Remove Habit(s)").performClick()
        waitForText("Remove this habit?")
        rule.onNodeWithText("Keep stats").performClick()
        rule.onNodeWithText("Keep stats").assertIsOff()
        rule.onNodeWithText("Its history is deleted for good. This can't be undone.").assertIsDisplayed()
        rule.onNodeWithText("Remove").performClick()
        waitForText("ADD HABIT")
        waitFor { runBlocking { db.habitDao().getById(gone) } == null }
        assertTrue("completions cascaded", !isDone(gone))
    }

    @Test
    fun removeHabit_notStartedYet_saysThereIsNoHistoryToKeep() {
        val (id) = insert(habit("Scheduled", start = today.plusDays(3)))
        openFromMenu("REMOVE HABIT")
        waitForText("Scheduled")
        rule.onNodeWithContentDescription("Scheduled").performClick()
        rule.onNodeWithText("Remove Habit(s)").performClick()
        waitForText("Remove this habit?")
        rule.onNodeWithText("It hasn't started yet, so there is no history to keep.")
            .assertIsDisplayed()
        rule.onNodeWithText("Remove").performClick()
        waitForText("ADD HABIT")
        waitFor { runBlocking { db.habitDao().getById(id) } == null }

        // So Settings has no phantom "deleted habit with stats" to count.
        rule.onNodeWithText("SETTINGS").performClick()
        waitForText("No deleted habits have stats kept.")
    }

    @Test
    fun removeHabit_selectionSurvivesRotation() {
        insert(habit("One"), habit("Two"))
        openFromMenu("REMOVE HABIT")
        waitForText("One")
        rule.onNodeWithContentDescription("Two").performClick()
        rule.activityRule.scenario.recreate()
        waitForText("1 selected")
        rule.onNodeWithContentDescription("Two").assertIsOn()
        rule.onNodeWithContentDescription("One").assertIsOff()
    }

    // ---- Edit Habit ------------------------------------------------------------------------

    @Test
    fun editHabit_saveOnlyRealChanges_discardAsksFirst() {
        val (id) = insertInCategory(habit("Editable"))
        openFromMenu("EDIT HABIT")
        waitForText("Editable")
        rule.onNodeWithText("Editable").performClick()
        waitForText("Save")
        waitForCrumbs("Home", "Menu", "Edit Habit", "Edit")
        rule.onNodeWithText("Save").assertIsNotEnabled()

        // Back with no change leaves at once.
        Espresso.pressBack()
        waitForText("Editable")
        rule.onNodeWithText("Save").assertDoesNotExist()

        // Change the icon; header back asks; keep editing; save.
        rule.onNodeWithText("Editable").performClick()
        waitForText("Save")
        rule.onNodeWithContentDescription("Coffee").performScrollTo().performClick()
        rule.onNodeWithText("Save").assertIsEnabled()
        rule.onNodeWithContentDescription("Back").performClick()
        waitForText("Discard changes?")
        rule.onNodeWithText("Keep editing").performClick()
        rule.onNodeWithText("Save").performClick()
        waitFor { runBlocking { db.habitDao().getById(id)!!.iconKey } == "coffee" }

        // Rename, then system back, then discard: nothing saved.
        waitForText("Editable")
        rule.onNodeWithText("Editable").performClick()
        waitForText("Save")
        rule.onNodeWithText("Editable").performTextInput(" twice")
        Espresso.closeSoftKeyboard()
        Espresso.pressBack()
        waitForText("Discard changes?")
        rule.onNodeWithText("Discard").performClick()
        waitForText("Editable")
        assertEquals("Editable", runBlocking { db.habitDao().getById(id)!!.name })
    }

    @Test
    fun editHabit_advancedOptions_newDaysCountFromToday_andThePastStaysAsItWas() {
        // Pushups, every day for the last six days, every one done: 6/6, a streak of six.
        val (id) = insertInCategory(habit("Pushups", start = today.minusDays(6)))
        runBlocking {
            (1L..6L).forEach { db.completionDao().markDone(Completion(id, today.minusDays(it))) }
        }
        val tomorrow = today.plusDays(1).dayOfWeek
        openFromMenu("EDIT HABIT")
        waitForText("Pushups")
        rule.onNodeWithText("Pushups").performClick()
        waitForText("Save")
        rule.onNodeWithText("Save").assertIsNotEnabled()

        // From now on only on tomorrow's weekday.
        rule.onNodeWithContentDescription(ADVANCED_OPTIONS).performClick()
        waitForCrumbs("Home", "Menu", "Edit Habit", "Edit", "Advanced")
        rule.onNodeWithText("Every day").assertIsDisplayed()
        rule.onNodeWithText("A change of days counts from today on.", substring = true)
            .performScrollTo().assertIsDisplayed()
        DayOfWeek.entries.filter { it != tomorrow }.forEach {
            rule.onNodeWithContentDescription(dayName(it)).performClick()
        }
        // The edit survives a rotation on this page.
        rule.activityRule.scenario.recreate()
        waitForCrumbs("Home", "Menu", "Edit Habit", "Edit", "Advanced")
        rule.onNodeWithContentDescription(dayName(tomorrow)).assertIsOn()
        rule.onNodeWithContentDescription(dayName(today.dayOfWeek)).assertIsOff()

        // Back to the editor: no "Discard changes?" — it hasn't left the editor.
        rule.onNodeWithContentDescription("Back").performClick()
        waitForCrumbs("Home", "Menu", "Edit Habit", "Edit")
        rule.onNodeWithText("Discard changes?").assertDoesNotExist()
        rule.onNodeWithText(tomorrow.getDisplayName(TextStyle.SHORT, Locale.getDefault())).assertIsDisplayed()
        rule.onNodeWithText("Save").assertIsEnabled().performClick()
        waitFor { runBlocking { db.habitDao().getById(id)!!.schedule } == Schedule.Weekly(setOf(tomorrow)) }
        assertEquals(
            listOf(PastSchedule(today.minusDays(1), Schedule.EveryDay)),
            runBlocking { db.habitDao().getById(id)!!.pastSchedules },
        )

        // Not due today any more: it leaves Home at once.
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithContentDescription("Back").performClick()
        waitForText("No habits for today.\nAdd one from the menu.")

        // Its statistics are as they were: the six days before still count.
        openFromMenu("STATISTICS")
        waitForText("Pushups")
        rule.onNodeWithText("Pushups").performClick()
        waitForCrumbs("Home", "Menu", "Statistics", "Stats")
        rule.onNodeWithText("Pushups").performClick() // the strip
        waitForText("Days done")
        rule.onNodeWithText("6/6").assertIsDisplayed()
        rule.onAllNodesWithText("6 days").assertCountEquals(2)
    }

    @Test
    fun editHabit_daysOfTheMonth_leavingTheEditorStillAsksFirst() {
        val (id) = insertInCategory(habit("Rent"))
        openFromMenu("EDIT HABIT")
        waitForText("Rent")
        rule.onNodeWithText("Rent").performClick()
        waitForText("Save")
        rule.onNodeWithContentDescription(ADVANCED_OPTIONS).performClick()
        waitForCrumbs("Home", "Menu", "Edit Habit", "Edit", "Advanced")
        rule.onNodeWithText(DAYS_OF_THE_MONTH).performClick()
        val dayOfMonth = today.dayOfMonth
        rule.onNodeWithContentDescription(ordinal(dayOfMonth)).performScrollTo().performClick()
        Espresso.pressBack()
        waitForCrumbs("Home", "Menu", "Edit Habit", "Edit")
        rule.onNodeWithText("Monthly: ${ordinal(dayOfMonth)}").assertIsDisplayed()

        // Leaving the editor itself asks, as for any change.
        Espresso.pressBack()
        waitForText("Discard changes?")
        rule.onNodeWithText("Keep editing").performClick()
        rule.onNodeWithText("Save").performClick()
        waitFor { runBlocking { db.habitDao().getById(id)!!.monthDays } == setOf(dayOfMonth) }

        // Due today by the day of the month: still on Home.
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithContentDescription("Back").performClick()
        waitForText("Rent")
    }

    // ---- Statistics ------------------------------------------------------------------------

    @Test
    fun statistics_listSectionsAndNumbers() {
        val (active, deleted, _) = insert(
            habit("Tracked", start = today.minusDays(4)),
            habit("Retired", start = today.minusDays(10)),
            habit("Not Yet", start = today.plusDays(2)),
        )
        runBlocking {
            // Tracked: done 2, 3 and 4 days ago and today → 4/5 due once today counts, streak 3+1.
            listOf(4L, 3L, 1L, 0L).forEach {
                db.completionDao().markDone(Completion(active, today.minusDays(it)))
            }
            db.habitDao().remove(listOf(deleted), keepStats = true, today = today.minusDays(2))
        }

        openFromMenu("STATISTICS")
        waitForText("Tracked")
        rule.onNodeWithText("Deleted").assertIsDisplayed()
        rule.onNodeWithText("Retired").assertIsDisplayed()
        rule.onNodeWithText("Not Yet").assertDoesNotExist()
        assertTrue(top("Tracked") < top("Deleted"))
        assertTrue(top("Deleted") < top("Retired"))

        rule.onNodeWithText("Tracked").performClick()
        waitForCrumbs("Home", "Menu", "Statistics", "Stats")
        rule.onNodeWithText("Days done").assertDoesNotExist()      // collapsed by default
        rule.onNodeWithText("Tracked").performClick()               // the strip
        waitForText("Days done")
        // Due: 4 days ago .. today = 5; done 4, 3, 1, 0 days ago = 4. Missed 2 days ago.
        rule.onNodeWithText("4/5").assertIsDisplayed()
        // Current: yesterday + today. Longest: also 2 (4–3 days ago, or yesterday + today).
        rule.onAllNodesWithText("2 days").assertCountEquals(2)
    }

    @Test
    fun editingAHabit_leavesItsStatisticsExactlyAsTheyWere() {
        // 21 due days (20 days ago .. today), missed 15, 9 and 4 days ago, today done:
        // 18/21, current streak 4 (3 days ago .. today), longest 5.
        val (id) = insertInCategory(
            habit("Before Edit", start = today.minusDays(20), color = "coral", icon = "dumbbell"),
        )
        val mind = category("Mind", color = "green")
        val missed = setOf(15L, 9L, 4L)
        runBlocking {
            (0L..20L).filter { it !in missed }.forEach {
                db.completionDao().markDone(Completion(id, today.minusDays(it)))
            }
        }

        fun openStatsFor(name: String) {
            openFromMenu("STATISTICS")
            waitForText(name)
            rule.onNodeWithText(name).performClick()
            waitForCrumbs("Home", "Menu", "Statistics", "Stats")
            rule.onNodeWithText(name).performClick()           // expand the strip
            waitForText("Days done")
        }

        /** Everything Statistics shows for the habit: the strip's numbers and the calendar. */
        fun snapshot(): List<String> {
            val numbers = listOf("18/21", "4 days", "5 days").map { text ->
                "$text×" + rule.onAllNodesWithText(text).fetchSemanticsNodes().size
            }
            val days = listOf("done", "missed", "upcoming").map { status ->
                "$status×" + rule.onAllNodes(hasContentDescription(", $status", substring = true))
                    .fetchSemanticsNodes().size
            }
            return numbers + days
        }

        fun backToHome() {
            repeat(3) {
                rule.onNodeWithContentDescription("Back").performClick()
                rule.waitForIdle()
            }
            rule.waitUntilAtLeastOneExists(hasContentDescription("Menu"))
        }

        openStatsFor("Before Edit")
        val before = snapshot()
        assertTrue("numbers are on screen: $before", before.take(3).none { it.endsWith("×0") })
        backToHome()

        // Edit every editable field.
        openFromMenu("EDIT HABIT")
        waitForText("Before Edit")
        rule.onNodeWithText("Before Edit").performClick()
        waitForText("Save")
        rule.onNodeWithText("Before Edit").performTextClearance()
        rule.onNodeWithText("Habit name").performTextInput("after edit")
        rule.onNodeWithText("About Before Edit.").performTextClearance()
        rule.onNodeWithText("Description").performTextInput("Changed.")
        rule.onNodeWithText("A little Before Edit.").performTextClearance()
        rule.onNodeWithText(MINIMAL_VERSION).performTextInput("Changed a little.")
        pickCategory("Mind")
        rule.onNodeWithContentDescription("Coffee").performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()
        waitForText("After Edit")                               // back on the Edit list
        rule.onNodeWithContentDescription("Back").performClick()
        waitForText("ADD HABIT")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitUntilAtLeastOneExists(hasContentDescription("Menu"))

        openStatsFor("After Edit")
        assertEquals(before, snapshot())

        val saved = runBlocking { db.habitDao().getById(id)!! }
        assertEquals("After Edit", saved.name)
        assertEquals("Changed a little.", saved.minimalDescription)
        assertEquals(mind, saved.categoryId)
        assertEquals("coral", saved.colorKey)                // its own; it shows Mind's
        assertEquals("coffee", saved.iconKey)
        assertEquals(today.minusDays(20), saved.startDate)
    }

    /** A one-line description and one that wraps to two lines, to compare card heights. */
    private fun insertShortAndLong(): List<Long> = insert(
        habit("Short").copy(description = "Brief."),
        habit("Long").copy(
            description = "Read at least twenty pages of a good book every single night " +
                "before going to sleep, without the phone.",
        ),
    )

    @Test
    fun editHabit_everyCardIsAsTallAsTheTallest() {
        insertShortAndLong()
        openFromMenu("EDIT HABIT")
        waitForText("Long")
        // The merged (tappable) card node carries its name, so its bounds are the whole card.
        fun height(name: String) = rule.onNodeWithText(name).fetchSemanticsNode().boundsInRoot.height
        assertEquals(height("Long"), height("Short"), 0.5f)
    }

    @Test
    fun removeHabit_everyCardIsAsTallAsTheTallest() {
        insertShortAndLong()
        openFromMenu("REMOVE HABIT")
        waitForText("Long")
        // The tick section runs the card's full height and carries the habit's name.
        fun height(name: String) =
            rule.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot.height
        assertEquals(height("Long"), height("Short"), 0.5f)
    }

    @Test
    fun statistics_everyCardIsAsTallAsTheTallest() {
        insertShortAndLong()
        val (gone) = insert(habit("Gone").copy(description = "Old."))
        runBlocking { db.habitDao().remove(listOf(gone), keepStats = true, today = today) }
        openFromMenu("STATISTICS")
        waitForText("Deleted")

        // The merged card node carries its name, so its bounds are the whole card.
        fun height(name: String) = rule.onNodeWithText(name).fetchSemanticsNode().boundsInRoot.height
        val tallest = height("Long")
        assertEquals(tallest, height("Short"), 0.5f)
        assertEquals(tallest, height("Gone"), 0.5f)
    }

    @Test
    fun statistics_countOnlyTheHabitsOwnWeekdays() {
        // Due on today's weekday and the one three days back, from 13 days ago: so far 10, 7 and
        // 3 days ago (today is due too, but unticked it doesn't count yet). All three done.
        val days = setOf(today.dayOfWeek, today.minusDays(3).dayOfWeek)
        val (id) = insert(habit("Twice Weekly", start = today.minusDays(13), days = days))
        runBlocking {
            listOf(10L, 7L, 3L).forEach {
                db.completionDao().markDone(Completion(id, today.minusDays(it)))
            }
        }
        openFromMenu("STATISTICS")
        waitForText("Twice Weekly")
        rule.onNodeWithText("Twice Weekly").performClick()
        waitForCrumbs("Home", "Menu", "Statistics", "Stats")
        rule.onNodeWithText("Twice Weekly").performClick()               // the strip
        waitForText("Days done")
        // Due every day it would be 3/13 with no streak; the off days count for nothing.
        rule.onNodeWithText("3/3").assertIsDisplayed()
        rule.onAllNodesWithText("3 days").assertCountEquals(2)
    }

    @Test
    fun statistics_monthShownSurvivesRotation() {
        insert(habit("Paged", start = today.minusMonths(2).withDayOfMonth(1)))
        openFromMenu("STATISTICS")
        waitForText("Paged")
        rule.onNodeWithText("Paged").performClick()
        rule.waitUntilAtLeastOneExists(hasContentDescription("Previous month"))
        rule.onNodeWithContentDescription("Previous month").performClick()
        val previous = java.time.YearMonth.from(today).minusMonths(1)
        val label = previous.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy"))
        waitForText(label)
        rule.activityRule.scenario.recreate()
        waitForText(label)
    }

    // ---- Habit Order -----------------------------------------------------------------------

    /** The Habit Order card for [name] — its merged node, holding name, description and place. */
    private fun orderCard(name: String) = rule.onNode(hasText(name) and hasText("About $name."))

    /** The names on Habit Order (or any list), top to bottom. */
    private fun shownTopToBottom(vararg names: String) = names.sortedBy { top(it) }

    private fun place(name: String): Int = stored(name)!!.homePosition

    @Test
    fun habitOrder_listsEveryActiveHabitNumbered_inHomeOrder() {
        val (_, _, _, gone) = insert(
            habit("Second", position = 1),
            habit("First", position = 0),
            habit("Later", start = today.plusDays(3), position = 2),       // not started yet
            habit("Gone", position = 3),
        )
        runBlocking { db.habitDao().remove(listOf(gone), keepStats = true, today = today) }
        openFromMenu("HABIT ORDER")
        waitForCrumbs("Home", "Menu", "Habit Order")
        waitForText("First")
        assertEquals(listOf("First", "Second", "Later"), shownTopToBottom("Later", "First", "Second"))
        rule.onNode(hasText("First") and hasText("1")).assertIsDisplayed()
        rule.onNode(hasText("Second") and hasText("2")).assertIsDisplayed()
        rule.onNode(hasText("Later") and hasText("3")).assertIsDisplayed()
        rule.onNodeWithText("About First.").assertIsDisplayed()         // descriptions shown
        rule.onNodeWithText("Gone").assertDoesNotExist()
        rule.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun habitOrder_movedAndSaved_changesHomeAndNothingElse() {
        insert(
            habit("Alpha", position = 0),
            habit("Bravo", position = 1),
            habit("Charlie", position = 2),
        )
        openFromMenu("HABIT ORDER")
        waitForText("Alpha")
        orderCard("Alpha").performCustomAccessibilityActionWithLabel(MOVE_DOWN)
        orderCard("Alpha").performCustomAccessibilityActionWithLabel(MOVE_DOWN)
        orderCard("Charlie").performCustomAccessibilityActionWithLabel(MOVE_UP)
        waitFor { shownTopToBottom("Alpha", "Bravo", "Charlie") == listOf("Charlie", "Bravo", "Alpha") }
        rule.onNode(hasText("Charlie") and hasText("1")).assertIsDisplayed()
        rule.onNode(hasText("Alpha") and hasText("3")).assertIsDisplayed()

        // The unsaved order survives a rotation.
        rule.activityRule.scenario.recreate()
        waitForText("Alpha")
        assertEquals(listOf("Charlie", "Bravo", "Alpha"), shownTopToBottom("Alpha", "Bravo", "Charlie"))
        assertEquals(0, place("Alpha"))                                   // nothing stored yet

        rule.onNodeWithText("Save").assertIsEnabled().performClick()
        waitForText("HABIT ORDER")                                        // back on the Menu
        assertEquals(listOf(2, 1, 0), listOf("Alpha", "Bravo", "Charlie").map(::place))

        // Home follows it…
        rule.onNodeWithContentDescription("Back").performClick()
        waitForText("Alpha")
        assertEquals(listOf("Charlie", "Bravo", "Alpha"), shownTopToBottom("Alpha", "Bravo", "Charlie"))

        // …and Edit Habit keeps its own order (A to Z, the sort last picked).
        openFromMenu("EDIT HABIT")
        waitForText("Alpha")
        assertEquals(listOf("Alpha", "Bravo", "Charlie"), shownTopToBottom("Alpha", "Bravo", "Charlie"))
    }

    @Test
    fun habitOrder_holdAndDrag_movesTheCard() {
        insert(
            habit("Alpha", position = 0),
            habit("Bravo", position = 1),
            habit("Charlie", position = 2),
            habit("Delta", position = 3),
        )
        openFromMenu("HABIT ORDER")
        waitForText("Alpha")
        val height = orderCard("Alpha").fetchSemanticsNode().boundsInRoot.height
        // Hold, then drag down two and a half cards: Alpha passes Bravo and Charlie.
        orderCard("Alpha").performTouchInput {
            down(center)
            advanceEventTime(1_000)
            repeat(10) {
                moveBy(Offset(0f, height * 0.25f))
                advanceEventTime(16)
            }
            up()
        }
        waitFor {
            shownTopToBottom("Alpha", "Bravo", "Charlie", "Delta") ==
                listOf("Bravo", "Charlie", "Alpha", "Delta")
        }
        rule.onNode(hasText("Alpha") and hasText("3")).assertIsDisplayed()
        rule.onNodeWithText("Save").assertIsEnabled()
    }

    @Test
    fun habitOrder_leavingUnsaved_asksFirst_andDiscardKeepsTheOldOrder() {
        insert(habit("Alpha", position = 0), habit("Bravo", position = 1))
        openFromMenu("HABIT ORDER")
        waitForText("Alpha")
        orderCard("Alpha").performCustomAccessibilityActionWithLabel(MOVE_DOWN)

        Espresso.pressBack()
        waitForText("Discard changes?")
        rule.onNodeWithText("Keep editing").performClick()
        waitForCrumbs("Home", "Menu", "Habit Order")
        assertEquals(listOf("Bravo", "Alpha"), shownTopToBottom("Alpha", "Bravo"))

        crumb("Home").performClick()
        waitForText("Discard changes?")
        rule.onNodeWithText("Discard").performClick()
        // Straight to Home: no breadcrumb header any more.
        waitFor { rule.onAllNodesWithTag(BREADCRUMBS_TAG).fetchSemanticsNodes().isEmpty() }
        waitForText("Alpha")
        assertEquals(listOf("Alpha", "Bravo"), shownTopToBottom("Alpha", "Bravo"))
        assertEquals(listOf(0, 1), listOf("Alpha", "Bravo").map(::place))
    }

    @Test
    fun habitOrder_aNewHabitGoesOnTop() {
        category("Health", color = "sky")
        insert(habit("Existing", position = 0))
        openFromMenu("ADD HABIT")
        waitForText("Create")
        rule.onNodeWithText("Habit name").performTextInput("newcomer")
        rule.onNodeWithText("Description").performTextInput("Fresh.")
        rule.onNodeWithText(MINIMAL_VERSION).performTextInput("Fresher.")
        pickCategory("Health")
        rule.onNodeWithContentDescription("Water").performScrollTo().performClick()
        rule.onNodeWithText("Create").performClick()
        waitForText("HABIT ORDER")
        assertTrue(place("Newcomer") < place("Existing"))

        rule.onNodeWithText("HABIT ORDER").performClick()
        waitForText("Newcomer")
        rule.onNode(hasText("Newcomer") and hasText("1")).assertIsDisplayed()
    }

    @Test
    fun habitOrder_noHabits_saysSo() {
        openFromMenu("HABIT ORDER")
        waitForText("No habits to order.")
    }

    // ---- Timer -----------------------------------------------------------------------------

    private fun left(text: String): Float =
        rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.left

    @Test
    fun timer_firstTime_numberPadStartsAndSavesACard_thatStartsAgainInOneTap() {
        openFromMenu("TIMER")
        waitForCrumbs("Home", "Menu", "Timer")
        // Nothing saved yet: the number pad shows straight away.
        rule.onNodeWithContentDescription("Start").assertDoesNotExist()

        // Digits fill hh mm ss from the right, like the Clock app.
        listOf("1", "3", "0").forEach { rule.onNodeWithText(it).performClick() }
        rule.onNodeWithText("00h 01m 30s").assertIsDisplayed()
        rule.onNodeWithContentDescription("Delete").performClick()
        rule.onNodeWithText("00h 00m 13s").assertIsDisplayed()
        rule.onNodeWithText("0").performClick()

        rule.onNodeWithContentDescription("Start").performClick()
        waitForCrumbs("Home", "Menu", "Timer", "1:30")
        waitFor { timer.state.value is TimerState.Running }
        assertEquals(90_000L, timer.state.value.preset)
        assertEquals(listOf(90_000L), timer.saved.value)

        rule.onNodeWithContentDescription("Pause").performClick()
        waitFor { timer.state.value is TimerState.Paused }
        val left = (timer.state.value as TimerState.Paused).left
        assertTrue("Paused partway: $left", left in 80_000..90_000)
        waitForText(formatTimer(left))
        rule.onNodeWithContentDescription("Resume").performClick()
        waitFor { timer.state.value is TimerState.Running }

        // Reset brings the page back to its full time, ready to start again.
        rule.onNodeWithText("Reset").performClick()
        waitFor { timer.state.value == TimerState.Idle }
        rule.onNodeWithContentDescription("Start").assertIsDisplayed()
        rule.onNodeWithContentDescription("Delete timer").assertIsDisplayed()

        // Back leads to the saved timers, not the number pad; the card starts it again.
        rule.onNodeWithContentDescription("Back").performClick()
        waitForCrumbs("Home", "Menu", "Timer")
        rule.onNodeWithText("1:30").performClick()
        waitForCrumbs("Home", "Menu", "Timer", "1:30")
        rule.onNodeWithContentDescription("Start").performClick()
        waitFor { timer.state.value is TimerState.Running }
        assertEquals(90_000L, timer.state.value.preset)
    }

    @Test
    fun timer_cardsShortestFirst_plusMakesAnother_replacingAsks_binDeletes() {
        val five = 5 * ONE_MINUTE
        val twentyFive = 25 * ONE_MINUTE
        timer.start(twentyFive)
        timer.start(five)
        timer.reset()

        openFromMenu("TIMER")
        waitForText("25:00")
        assertTrue("5:00 before 25:00", left("5:00") < left("25:00"))

        rule.onNodeWithContentDescription("New timer").performClick()
        waitForCrumbs("Home", "Menu", "Timer", "New")
        listOf("1", "0", "0").forEach { rule.onNodeWithText(it).performClick() }
        rule.onNodeWithContentDescription("Start").performClick()
        waitForCrumbs("Home", "Menu", "Timer", "1:00")
        waitFor { timer.state.value.preset == ONE_MINUTE }
        assertEquals(listOf(ONE_MINUTE, five, twentyFive), timer.saved.value)

        // The running one's card says so.
        rule.onNodeWithContentDescription("Back").performClick()
        waitForCrumbs("Home", "Menu", "Timer")
        waitForText("Running")

        // Starting another while one runs asks first.
        rule.onNodeWithText("25:00").performClick()
        waitForCrumbs("Home", "Menu", "Timer", "25:00")
        rule.onNodeWithContentDescription("Start").performClick()
        waitForText("Replace the running timer?")
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(ONE_MINUTE, timer.state.value.preset)
        rule.onNodeWithContentDescription("Start").performClick()
        waitForText("Replace the running timer?")
        rule.onNodeWithText("Replace").performClick()
        waitFor { timer.state.value.preset == twentyFive }

        // The bin forgets it and returns to the cards.
        rule.onNodeWithText("Reset").performClick()
        waitFor { timer.state.value == TimerState.Idle }
        rule.onNodeWithContentDescription("Delete timer").performClick()
        waitForCrumbs("Home", "Menu", "Timer")
        assertEquals(listOf(ONE_MINUTE, five), timer.saved.value)
        rule.onNodeWithText("25:00").assertDoesNotExist()
    }

    @Test
    fun timer_ringsWhenTimeIsUp_plusMinuteRunsOn_stopReturnsToReady() {
        openFromMenu("TIMER")
        rule.onNodeWithText("2").performClick()
        rule.onNodeWithContentDescription("Start").performClick()
        waitForCrumbs("Home", "Menu", "Timer", "0:02")

        // The alarm settles it, as it would with the app closed.
        waitForText("Time's up", timeoutMillis = 20_000)
        assertTrue(timer.state.value is TimerState.Ringing)
        rule.onNodeWithContentDescription("Add one minute").performClick()
        waitFor { timer.state.value is TimerState.Running }
        val running = timer.state.value as TimerState.Running
        assertEquals(ONE_MINUTE, running.total)
        assertEquals(2_000L, running.preset)
        rule.onNodeWithText("Time's up").assertDoesNotExist()

        rule.onNodeWithText("Reset").performClick()
        waitFor { timer.state.value == TimerState.Idle }
        rule.onNodeWithContentDescription("Start").performClick()
        waitForText("Time's up", timeoutMillis = 20_000)
        rule.onNodeWithContentDescription("Stop").performClick()
        waitFor { timer.state.value == TimerState.Idle }
        rule.onNodeWithContentDescription("Start").assertIsDisplayed()
    }

    @Test
    fun tappingATimerNotification_opensTheRunningTimersPage() {
        waitForText("No habits for today.\nAdd one from the menu.")
        context.startActivity(TimerNotifications.openTimerIntent(context))
        waitForCrumbs("Home", "Menu", "Timer")

        timer.start(ONE_MINUTE)
        crumb("Home").performClick()
        waitForText("No habits for today.\nAdd one from the menu.")
        context.startActivity(TimerNotifications.openTimerIntent(context))
        waitForCrumbs("Home", "Menu", "Timer", "1:00")
    }

    // ---- Settings --------------------------------------------------------------------------

    @Test
    fun settings_themeIsSaved() {
        openFromMenu("SETTINGS")
        waitForText("Tokyo Night")
        rule.onNodeWithText("Tokyo Night").performClick()
        waitFor { runBlocking { db.appSettingsDao().get()?.themeMode } == ThemeMode.TOKYO_NIGHT }
        rule.onNodeWithText("Light").performClick()
        waitFor { runBlocking { db.appSettingsDao().get()?.themeMode } == ThemeMode.LIGHT }
    }

    @Test
    fun settings_clearDeletedStats_asksThenPurgesOnlyDeleted() {
        val (keep, purge) = insert(habit("Still Here"), habit("Old One"))
        runBlocking {
            db.completionDao().markDone(Completion(purge, today))
            db.habitDao().remove(listOf(purge), keepStats = true, today = today)
        }
        openFromMenu("SETTINGS")
        waitForText("1 deleted habit still has its stats kept.")
        rule.onNodeWithText("Clear deleted stats").performClick()
        waitForText("Clear deleted stats?")
        rule.onNodeWithText("Cancel").performClick()
        assertTrue(runBlocking { db.habitDao().getById(purge) } != null)

        rule.onNodeWithText("Clear deleted stats").performClick()
        waitForText("Clear deleted stats?")
        rule.onNodeWithText("Clear").performClick()
        waitForText("No deleted habits have stats kept.")
        assertNull(runBlocking { db.habitDao().getById(purge) })
        assertTrue(runBlocking { db.habitDao().getById(keep) } != null)
    }

    @Test
    fun settings_cloudBackup_signInDialog_needsBoth_andCanCreateAnAccount_orCancel() {
        openFromMenu("SETTINGS")
        rule.onNodeWithText("Back up and sync").performScrollTo().performClick()
        val inDialog = hasAnyAncestor(isDialog())
        val fields = rule.onAllNodes(hasSetTextAction() and inDialog)
        val signIn = rule.onNode(hasText("Sign in") and hasClickAction() and inDialog)
        waitFor { fields.fetchSemanticsNodes().size == 2 }
        signIn.assertIsNotEnabled()

        fields[0].performTextInput("me@example.com")
        signIn.assertIsNotEnabled()
        fields[1].performTextInput("secret")
        signIn.assertIsEnabled()

        rule.onNodeWithText("New here? Create an account").performClick()
        waitForText("At least 8 characters")
        rule.onNode(hasText("Create account") and hasClickAction() and inDialog).assertIsEnabled()
        rule.onNodeWithText("I already have an account").performClick()
        signIn.assertIsDisplayed()

        // Cancel: nothing was sent, and the app stays signed out.
        rule.onNode(hasText("Cancel") and inDialog).performClick()
        waitFor { rule.onAllNodes(inDialog).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("Back up and sync").assertIsDisplayed()
        assertFalse((context as ReevzHabitzApplication).cloud.signedIn)
    }
}
