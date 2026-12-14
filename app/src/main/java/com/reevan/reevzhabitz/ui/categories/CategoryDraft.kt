package com.reevan.reevzhabitz.ui.categories

import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.util.capitalizeWords

/**
 * What the New Category form and a category's page hold. Nullable fields are ones not picked yet.
 *
 * Name, colour and icon are required, as for a habit; [habitIds] (its active habits) may be
 * empty. The name is stored like a habit name: trimmed, every word capitalised. No two categories
 * share a name, ignoring case.
 */
data class CategoryDraft(
    val name: String,
    val colorKey: String?,
    val iconKey: String?,
    val habitIds: Set<Long>,
) {
    /** The name as it will be stored. */
    val storedName: String get() = capitalizeWords(name.trim())

    /** Whether another of [categories] (any but the one with id [self]) already has this name. */
    fun nameTaken(categories: List<Category>, self: Long? = null): Boolean =
        name.isNotBlank() &&
            categories.any { it.id != self && it.name.equals(storedName, ignoreCase = true) }

    fun isComplete(categories: List<Category>, self: Long? = null): Boolean =
        name.isNotBlank() && colorKey != null && iconKey != null && !nameTaken(categories, self)

    fun toCategory(id: Long = 0): Category {
        val color = requireNotNull(colorKey) { "No colour picked" }
        val icon = requireNotNull(iconKey) { "No icon picked" }
        return Category(id = id, name = storedName, colorKey = color, iconKey = icon)
    }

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
    }
}
