package com.reevan.reevzhabitz.ui.habitform

import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.util.capitalizeWords

/**
 * What the Edit Habit editor holds. Only these fields are editable; start date, weekdays, creation
 * time and deletion state always carry over from the original untouched. None of them feeds the
 * habit's statistics, so editing never changes its history. (Moving it to another [categoryId]
 * moves its history into that category's statistics, by design.)
 */
data class HabitEdits(
    val name: String,
    val description: String,
    val minimalDescription: String,
    val colorKey: String,
    val iconKey: String,
    /** Its category; null for none, which is allowed. */
    val categoryId: Long?,
) {
    /**
     * Same rule as Add Habit: every field filled in. A habit from before minimal completion has no
     * minimal version yet, so its first edit needs one.
     */
    val isComplete: Boolean
        get() = name.isNotBlank() && description.isNotBlank() && minimalDescription.isNotBlank()

    /**
     * [original] with these edits applied, normalised exactly as Add Habit normalises a new habit
     * (trimmed, name capitalised), so an edit that only adds a trailing space isn't a change.
     */
    fun applyTo(original: Habit): Habit = original.copy(
        name = capitalizeWords(name.trim()),
        description = description.trim(),
        minimalDescription = minimalDescription.trim(),
        colorKey = colorKey,
        iconKey = iconKey,
        categoryId = categoryId,
    )

    /** Whether saving would change anything. */
    fun changes(original: Habit): Boolean = applyTo(original) != original

    companion object {
        fun from(habit: Habit) = HabitEdits(
            name = habit.name,
            description = habit.description,
            minimalDescription = habit.minimalDescription,
            colorKey = habit.colorKey,
            iconKey = habit.iconKey,
            categoryId = habit.categoryId,
        )
    }
}
