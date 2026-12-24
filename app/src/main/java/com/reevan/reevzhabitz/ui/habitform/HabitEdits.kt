package com.reevan.reevzhabitz.ui.habitform

import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.data.Schedule
import com.reevan.reevzhabitz.data.schedule
import com.reevan.reevzhabitz.util.capitalizeWords

/**
 * What the Edit Habit editor holds. Only these fields are editable; start date, creation time,
 * deletion state and its own colour always carry over from the original untouched — it is shown
 * in its category's colour, so moving it to another [categoryId] recolours it (and moves its
 * history into that category's statistics, by design). Its [schedule] — the days it is due on,
 * from its Advanced options — changes only from the day of the change on (see
 * HabitDao.changeSchedule), so editing never changes its history.
 */
data class HabitEdits(
    val name: String,
    val description: String,
    val minimalDescription: String,
    val iconKey: String,
    /**
     * Its category: required. Null if it has none — a habit from before every habit had one, or
     * whose category was deleted — so its next edit asks for one.
     */
    val categoryId: Long?,
    /** The days it is due on from now on: some weekdays, or some days of the month. */
    val schedule: Schedule,
) {
    /**
     * Same rule as Add Habit: every field filled in. A habit from before minimal completion has no
     * minimal version yet, and one from before categories coloured habits may have no category,
     * so its first edit needs them.
     */
    val isComplete: Boolean
        get() = name.isNotBlank() && description.isNotBlank() && minimalDescription.isNotBlank() &&
            categoryId != null && schedule.isValid

    /**
     * [original] with these edits applied, normalised exactly as Add Habit normalises a new habit
     * (trimmed, name capitalised), so an edit that only adds a trailing space isn't a change. Not
     * the [schedule]: that is written on its own, from today on, by HabitDao.changeSchedule.
     */
    fun applyTo(original: Habit): Habit = original.copy(
        name = capitalizeWords(name.trim()),
        description = description.trim(),
        minimalDescription = minimalDescription.trim(),
        iconKey = iconKey,
        categoryId = categoryId,
    )

    /** Whether saving would change anything. */
    fun changes(original: Habit): Boolean = applyTo(original) != original || changesSchedule(original)

    /** Whether the days it is due on would change. */
    fun changesSchedule(original: Habit): Boolean = schedule != original.schedule

    companion object {
        fun from(habit: Habit) = HabitEdits(
            name = habit.name,
            description = habit.description,
            minimalDescription = habit.minimalDescription,
            iconKey = habit.iconKey,
            categoryId = habit.categoryId,
            schedule = habit.schedule,
        )
    }
}
