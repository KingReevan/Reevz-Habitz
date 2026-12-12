package com.reevan.reevzhabitz

import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.ui.categories.CategoryDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryDraftTest {

    private val cardio = Category(id = 1, name = "Cardio", colorKey = "coral", iconKey = "run")
    private val reading = Category(id = 2, name = "General Knowledge", colorKey = "sky", iconKey = "book")
    private val all = listOf(cardio, reading)

    private val complete = CategoryDraft(
        name = "  muscle building ",
        colorKey = "teal",
        iconKey = "dumbbell",
        habitIds = emptySet(),
    )

    @Test
    fun complete_needsNameColourAndIcon_butNoHabits() {
        assertTrue(complete.isComplete(all))
        assertFalse(complete.copy(name = "  ").isComplete(all))
        assertFalse(complete.copy(colorKey = null).isComplete(all))
        assertFalse(complete.copy(iconKey = null).isComplete(all))
        assertTrue(complete.copy(habitIds = setOf(4L, 5L)).isComplete(all))
    }

    @Test
    fun name_isStoredTrimmedAndCapitalised_likeAHabitName() {
        val category = complete.toCategory()
        assertEquals("Muscle Building", category.name)
        assertEquals("teal", category.colorKey)
        assertEquals("dumbbell", category.iconKey)
        assertEquals(0L, category.id)
        assertEquals(7L, complete.toCategory(id = 7).id)
    }

    @Test
    fun name_mustDifferFromEveryOtherCategory_ignoringCaseAndSpaces() {
        assertTrue(complete.copy(name = "cardio").nameTaken(all))
        assertTrue(complete.copy(name = " CARDIO ").nameTaken(all))
        assertTrue(complete.copy(name = "general knowledge").nameTaken(all))
        assertFalse(complete.copy(name = "cardio").isComplete(all))
        assertFalse(complete.copy(name = "Cardio Two").nameTaken(all))
        // A category keeps its own name when edited.
        assertFalse(CategoryDraft.from(cardio, emptySet()).nameTaken(all, self = cardio.id))
        assertTrue(CategoryDraft.from(cardio, emptySet()).nameTaken(all, self = reading.id))
        // A blank name is incomplete, not taken.
        assertFalse(complete.copy(name = "").nameTaken(all))
    }

    @Test
    fun changes_countsEveryFieldAndTheHabits_butNotSpacesOrCase() {
        val stored = setOf(4L, 5L)
        val unchanged = CategoryDraft.from(cardio, stored)
        assertFalse(unchanged.changes(cardio, stored))
        assertFalse(unchanged.copy(name = " cardio ").changes(cardio, stored))

        assertTrue(unchanged.copy(name = "Running").changes(cardio, stored))
        assertTrue(unchanged.copy(colorKey = "sky").changes(cardio, stored))
        assertTrue(unchanged.copy(iconKey = "walk").changes(cardio, stored))
        assertTrue(unchanged.copy(habitIds = setOf(4L)).changes(cardio, stored))
        assertTrue(unchanged.copy(habitIds = setOf(4L, 5L, 6L)).changes(cardio, stored))
        assertTrue(unchanged.copy(habitIds = emptySet()).changes(cardio, stored))
    }

    @Test
    fun toCategory_refusesAMissingColourOrIcon() {
        assertThrows(IllegalArgumentException::class.java) { complete.copy(colorKey = null).toCategory() }
        assertThrows(IllegalArgumentException::class.java) { complete.copy(iconKey = null).toCategory() }
    }
}
