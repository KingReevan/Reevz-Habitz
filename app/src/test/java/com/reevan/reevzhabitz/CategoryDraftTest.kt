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
    fun colour_mustDifferFromEveryOtherCategory() {
        // Habits take their category's colour, so the colour tells the category.
        assertTrue(complete.copy(colorKey = "coral").colorTaken(all))
        assertFalse(complete.copy(colorKey = "coral").isComplete(all))
        assertFalse(complete.colorTaken(all))
        // A category keeps its own colour when edited, but can't take another's.
        assertFalse(CategoryDraft.from(cardio, emptySet()).colorTaken(all, self = cardio.id))
        assertTrue(CategoryDraft.from(cardio, emptySet()).copy(colorKey = "sky").colorTaken(all, self = cardio.id))
        assertEquals(mapOf("sky" to "General Knowledge"), CategoryDraft.takenColors(all, self = cardio.id))
        assertEquals(mapOf("coral" to "Cardio", "sky" to "General Knowledge"), CategoryDraft.takenColors(all))
    }

    @Test
    fun anUntickedHabitOfItsOwn_needsACategoryToMoveTo() {
        val stored = setOf(4L, 5L)
        val unticked = CategoryDraft.from(cardio, stored).copy(habitIds = setOf(4L))
        // Every habit is in a category: 5 can't just leave.
        assertFalse(unticked.isComplete(all, self = cardio.id, originalHabits = stored))
        val moving = unticked.copy(moves = mapOf(5L to reading.id))
        assertTrue(moving.isComplete(all, self = cardio.id, originalHabits = stored))
        assertEquals(mapOf(5L to reading.id), moving.movesOut(stored))
        // Not to itself, nor to a category that no longer exists.
        assertFalse(unticked.copy(moves = mapOf(5L to cardio.id)).isComplete(all, cardio.id, stored))
        assertFalse(unticked.copy(moves = mapOf(5L to 99L)).isComplete(all, cardio.id, stored))
        // Ticked again, it stays, and its old move is no move.
        val back = moving.copy(habitIds = stored)
        assertTrue(back.isComplete(all, self = cardio.id, originalHabits = stored))
        assertEquals(emptyMap<Long, Long>(), back.movesOut(stored))
        // A habit ticked here from elsewhere and unticked again needs no move: it never left.
        val fromElsewhere = CategoryDraft.from(cardio, stored).copy(habitIds = stored)
        assertTrue(fromElsewhere.isComplete(all, self = cardio.id, originalHabits = stored))
    }

    @Test
    fun toCategory_refusesAMissingColourOrIcon() {
        assertThrows(IllegalArgumentException::class.java) { complete.copy(colorKey = null).toCategory() }
        assertThrows(IllegalArgumentException::class.java) { complete.copy(iconKey = null).toCategory() }
    }
}
