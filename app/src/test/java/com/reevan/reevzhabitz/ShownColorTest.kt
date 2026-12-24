package com.reevan.reevzhabitz

import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.data.shownColorKey
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** A habit is shown in its category's colour (data/Category.kt). */
class ShownColorTest {

    private val cardio = Category(id = 1, name = "Cardio", colorKey = "coral", iconKey = "run")
    private val mind = Category(id = 2, name = "Mind", colorKey = "sky", iconKey = "book")
    private val categories = listOf(cardio, mind).associateBy { it.id }

    private val walk = Habit(
        id = 7,
        name = "Walk",
        description = "Twenty minutes.",
        colorKey = "slate",
        iconKey = "walk",
        startDate = LocalDate.of(2026, 12, 1),
        createdAt = 0,
        categoryId = cardio.id,
    )

    @Test
    fun aHabitIsShownInItsCategorysColour_notItsOwn() {
        assertEquals("coral", walk.shownColorKey(categories))
        assertEquals("coral", walk.shownColorKey(cardio))
        // Moved, it takes the new category's colour; recoloured, the category takes its habits along.
        assertEquals("sky", walk.copy(categoryId = mind.id).shownColorKey(categories))
        assertEquals("teal", walk.shownColorKey(cardio.copy(colorKey = "teal")))
    }

    @Test
    fun withNoCategory_itsOwnColourShows() {
        // Removed with its category deleted, or from before every habit had one.
        assertEquals("slate", walk.copy(categoryId = null).shownColorKey(categories))
        // A category id that matches none (deleted on another device) reads as none.
        assertEquals("slate", walk.copy(categoryId = 99).shownColorKey(categories))
        assertEquals("slate", walk.shownColorKey(null))
        // Never another category's colour, even if handed the wrong one.
        assertEquals("slate", walk.copy(categoryId = 99).shownColorKey(mind))
    }
}
