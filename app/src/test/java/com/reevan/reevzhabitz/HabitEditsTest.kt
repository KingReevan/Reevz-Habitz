package com.reevan.reevzhabitz

import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.data.Schedule
import com.reevan.reevzhabitz.ui.habitform.HabitEdits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class HabitEditsTest {

    private val original = Habit(
        id = 7,
        name = "Drink Water",
        description = "Eight glasses.",
        colorKey = "sky",
        iconKey = "water",
        startDate = LocalDate.of(2026, 10, 4),
        createdAt = 1234,
        minimalDescription = "Two glasses.",
        categoryId = 3,
    )
    private val unchanged = HabitEdits.from(original)

    @Test
    fun startingFromTheHabit_isNotAChange() {
        assertFalse(unchanged.changes(original))
        assertEquals(original, unchanged.applyTo(original))
    }

    @Test
    fun eachEditableField_countsAsAChange() {
        assertTrue(unchanged.copy(name = "Drink More Water").changes(original))
        assertTrue(unchanged.copy(description = "Ten glasses.").changes(original))
        assertTrue(unchanged.copy(minimalDescription = "One glass.").changes(original))
        assertTrue(unchanged.copy(iconKey = "coffee").changes(original))
        assertTrue(unchanged.copy(categoryId = 5).changes(original))
    }

    @Test
    fun category_moves_isKeptWhenUntouched_andIsRequired() {
        assertEquals(3L, unchanged.applyTo(original).categoryId)
        val moved = unchanged.copy(categoryId = 5).applyTo(original)
        assertEquals(5L, moved.categoryId)
        // Its own colour stays: it is shown in its category's (data/Category.shownColorKey).
        assertEquals("sky", moved.colorKey)
        // Every habit is in a category: none is not a choice.
        assertFalse(unchanged.copy(categoryId = null).isComplete)
    }

    @Test
    fun aHabitWithNoCategory_needsOneToSave() {
        // From before every habit had one, or its category was deleted.
        val old = original.copy(categoryId = null)
        val renamed = HabitEdits.from(old).copy(name = "Drink More Water")
        assertTrue(renamed.changes(old))
        assertFalse(renamed.isComplete)
        assertTrue(renamed.copy(categoryId = 3).isComplete)
    }

    @Test
    fun whitespaceAndCapitalisationOnly_isNotAChange() {
        // The stored name is normalised exactly like Add Habit's, so these save to the same thing.
        assertFalse(unchanged.copy(name = "drink water ").changes(original))
        assertFalse(unchanged.copy(description = "  Eight glasses.\n").changes(original))
        assertFalse(unchanged.copy(minimalDescription = " Two glasses. ").changes(original))
    }

    @Test
    fun applyTo_normalisesAndKeepsEverythingElse() {
        val edited = HabitEdits(
            name = " go for a run ",
            description = " Before work. ",
            minimalDescription = " Round the block. ",
            iconKey = "run",
            categoryId = 9,
            schedule = Schedule.Weekly(setOf(DayOfWeek.MONDAY)),
        ).applyTo(original.copy(deletedOn = null))

        assertEquals("Go For A Run", edited.name)
        assertEquals("Before work.", edited.description)
        assertEquals("Round the block.", edited.minimalDescription)
        assertEquals("run", edited.iconKey)
        assertEquals(9L, edited.categoryId)
        // Not here: identity, creation time and its own colour carry over untouched, and so does
        // the schedule — a new one is written on its own, from today on (HabitDao.changeSchedule).
        assertEquals(original.colorKey, edited.colorKey)
        assertEquals(original.id, edited.id)
        assertEquals(original.days, edited.days)
        assertEquals(original.pastSchedules, edited.pastSchedules)
        assertEquals(original.startDate, edited.startDate)
        assertEquals(original.createdAt, edited.createdAt)
    }

    @Test
    fun complete_needsNameBothDescriptionsAndACategory() {
        assertTrue(unchanged.isComplete)
        assertFalse(unchanged.copy(name = " ").isComplete)
        assertFalse(unchanged.copy(description = "").isComplete)
        assertFalse(unchanged.copy(minimalDescription = " ").isComplete)
        assertFalse(unchanged.copy(categoryId = null).isComplete)
    }

    @Test
    fun changingItsDays_isAChange_andNeedsAtLeastOneDay() {
        val mondays = unchanged.copy(schedule = Schedule.Weekly(setOf(DayOfWeek.MONDAY)))
        assertTrue(mondays.changes(original))
        assertTrue(mondays.changesSchedule(original))
        assertFalse(unchanged.changesSchedule(original))
        assertFalse(unchanged.copy(schedule = Schedule.Weekly(emptySet())).isComplete)
        val monthly = unchanged.copy(schedule = Schedule.Monthly(setOf(1)))
        assertTrue(monthly.changes(original))
        assertTrue(monthly.isComplete)
        assertFalse(unchanged.copy(schedule = Schedule.Monthly(emptySet())).isComplete)
        // The same days, picked again, are no change.
        assertFalse(unchanged.copy(schedule = Schedule.Weekly(DayOfWeek.entries.toSet())).changes(original))
    }

    @Test
    fun aHabitFromBeforeMinimalCompletion_needsAMinimalVersionToSave() {
        val old = original.copy(minimalDescription = "")
        val renamed = HabitEdits.from(old).copy(name = "Drink More Water")
        assertTrue(renamed.changes(old))
        assertFalse(renamed.isComplete)
        assertTrue(renamed.copy(minimalDescription = "One glass.").isComplete)
    }
}
