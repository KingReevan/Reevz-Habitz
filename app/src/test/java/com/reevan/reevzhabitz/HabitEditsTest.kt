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
        assertTrue(unchanged.copy(colorKey = "teal").changes(original))
        assertTrue(unchanged.copy(iconKey = "coffee").changes(original))
        assertTrue(unchanged.copy(categoryId = 3).changes(original))
    }

    @Test
    fun category_movesAndClears_andIsKeptWhenUntouched() {
        val inCardio = original.copy(categoryId = 3)
        assertEquals(3L, HabitEdits.from(inCardio).applyTo(inCardio).categoryId)
        assertEquals(5L, HabitEdits.from(inCardio).copy(categoryId = 5).applyTo(inCardio).categoryId)
        // No category is a valid choice, and saving it takes the habit out of its category.
        val cleared = HabitEdits.from(inCardio).copy(categoryId = null)
        assertTrue(cleared.isComplete)
        assertTrue(cleared.changes(inCardio))
        assertEquals(null, cleared.applyTo(inCardio).categoryId)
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
            colorKey = "coral",
            iconKey = "run",
            categoryId = 9,
            schedule = Schedule.Weekly(setOf(DayOfWeek.MONDAY)),
        ).applyTo(original.copy(deletedOn = null))

        assertEquals("Go For A Run", edited.name)
        assertEquals("Before work.", edited.description)
        assertEquals("Round the block.", edited.minimalDescription)
        assertEquals("coral", edited.colorKey)
        assertEquals("run", edited.iconKey)
        assertEquals(9L, edited.categoryId)
        // Not here: identity and creation time carry over untouched, and so does the schedule —
        // a new one is written on its own, from today on (HabitDao.changeSchedule).
        assertEquals(original.id, edited.id)
        assertEquals(original.days, edited.days)
        assertEquals(original.pastSchedules, edited.pastSchedules)
        assertEquals(original.startDate, edited.startDate)
        assertEquals(original.createdAt, edited.createdAt)
    }

    @Test
    fun complete_needsNameAndBothDescriptions() {
        assertTrue(unchanged.isComplete)
        assertFalse(unchanged.copy(name = " ").isComplete)
        assertFalse(unchanged.copy(description = "").isComplete)
        assertFalse(unchanged.copy(minimalDescription = " ").isComplete)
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
        val recoloured = HabitEdits.from(old).copy(colorKey = "teal")
        assertTrue(recoloured.changes(old))
        assertFalse(recoloured.isComplete)
        assertTrue(recoloured.copy(minimalDescription = "One glass.").isComplete)
    }
}
