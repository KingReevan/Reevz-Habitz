package com.reevan.reevzhabitz.ui.categories

import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.util.capitalizeWords

/**
 * What the New Category form and a category's page hold. Nullable fields are ones not picked yet.
 *
 * Name, colour and icon are required, as for a habit; [habitIds] (its active habits) may be
 * empty. The name is stored like a habit name: trimmed, every word capitalised. No two categories
 * share a name, ignoring case, nor a colour: its habits take its colour, so the colour tells the
 * category.
 *
 * Every habit is in a category, so on a category's page one of its own habits can't just be
 * unticked: unticking asks where it goes, and [moves] holds the answer (habit id → the category
 * it moves to). A new category has none of its own, so its [moves] stay empty.
 */
data class CategoryDraft(
    val name: String,
    val colorKey: String?,
    val iconKey: String?,
    val habitIds: Set<Long>,
    val moves: Map<Long, Long> = emptyMap(),
) {
    /** The name as it will be stored. */
    val storedName: String get() = capitalizeWords(name.trim())

    /** Whether another of [categories] (any but the one with id [self]) already has this name. */
    fun nameTaken(categories: List<Category>, self: Long? = null): Boolean =
        name.isNotBlank() &&
            categories.any { it.id != self && it.name.equals(storedName, ignoreCase = true) }

    /** Whether another of [categories] (any but [self]) already has this colour. */
    fun colorTaken(categories: List<Category>, self: Long? = null): Boolean =
        colorKey != null && colorKey in takenColors(categories, self)

    /**
     * Ready to store: name, colour and icon picked, neither name nor colour another category's,
     * and every one of [originalHabits] (its own, as stored) either still ticked or moving to a
     * category that exists.
     */
    fun isComplete(
        categories: List<Category>,
        self: Long? = null,
        originalHabits: Set<Long> = emptySet(),
    ): Boolean =
        name.isNotBlank() && colorKey != null && iconKey != null &&
            !nameTaken(categories, self) && !colorTaken(categories, self) &&
            (originalHabits - habitIds).all { habit ->
                moves[habit]?.let { to -> to != self && categories.any { it.id == to } } == true
            }

    fun toCategory(id: Long = 0): Category {
        val color = requireNotNull(colorKey) { "No colour picked" }
        val icon = requireNotNull(iconKey) { "No icon picked" }
        return Category(id = id, name = storedName, colorKey = color, iconKey = icon)
    }

    /** The [moves] of habits that are really leaving: unticked, and in [originalHabits]. */
    fun movesOut(originalHabits: Set<Long>): Map<Long, Long> =
        moves.filterKeys { it in originalHabits && it !in habitIds }

    /**
     * Whether saving over [original], whose active habits are [originalHabits], would change
     * anything. Normalised like the stored name, so a trailing space alone is no change.
     */
    fun changes(original: Category, originalHabits: Set<Long>): Boolean =
        colorKey == null || iconKey == null ||
            original.copy(name = storedName, colorKey = colorKey, iconKey = iconKey) != original ||
            habitIds != originalHabits

    companion object {
        fun from(category: Category, habitIds: Set<Long>) = CategoryDraft(
            name = category.name,
            colorKey = category.colorKey,
            iconKey = category.iconKey,
            habitIds = habitIds,
        )

        /** The colours [categories] (all but [self]) use, each with the category using it. */
        fun takenColors(categories: List<Category>, self: Long? = null): Map<String, String> =
            categories.filter { it.id != self }.associate { it.colorKey to it.name }
    }
}
