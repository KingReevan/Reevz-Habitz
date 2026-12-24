package com.reevan.reevzhabitz.ui.habitform

import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.data.HabitSchedule
import com.reevan.reevzhabitz.data.Schedule
import com.reevan.reevzhabitz.data.withSchedule
import com.reevan.reevzhabitz.util.capitalizeWords
import java.time.LocalDate

/**
 * What the Add Habit form has collected so far. Nullable fields are ones the user hasn't picked.
 *
 * Every field is required — the [minimalDescription] (the habit's minimal version) and the
 * [category] too — and nothing is preselected: the user picks category and icon themselves. The
 * habit has no colour of its own to pick: it takes its category's. Start date is the exception:
 * it defaults to tomorrow, as the spec asks. So is the [schedule] from Advanced options: every
 * day, unless the user picks some weekdays or days of the month; at least one day is needed.
 */
data class HabitDraft(
    val name: String,
    val description: String,
    val minimalDescription: String,
    val iconKey: String?,
    val startDate: LocalDate,
    val schedule: Schedule = Schedule.EveryDay,
    /** Its category, as it is now; null until one is picked (or if it was deleted meanwhile). */
    val category: Category? = null,
) {
    val isComplete: Boolean
        get() = name.isNotBlank() && description.isNotBlank() &&
            minimalDescription.isNotBlank() && category != null && iconKey != null &&
            schedule.isValid

    /**
     * The habit to store. The name is trimmed and gets the same word capitalisation the name field
     * displays (the field only displays it; see HabitNameField). The descriptions are trimmed. A
     * start date that has slipped into the past — the form was left open across midnight — moves
     * up to [today], since a habit can't start before it was created. Its own colour is its
     * category's, the one it shows if it ever has no category.
     */
    fun toHabit(today: LocalDate, createdAt: Long): Habit {
        require(isComplete) { "Draft is incomplete" }
        val category = category!!
        return Habit(
            name = capitalizeWords(name.trim()),
            description = description.trim(),
            minimalDescription = minimalDescription.trim(),
            colorKey = category.colorKey,
            iconKey = iconKey!!,
            startDate = maxOf(startDate, today),
            createdAt = createdAt,
            categoryId = category.id,
        ).withSchedule(HabitSchedule(schedule))
    }
}

/** Start From's default: habits begin tomorrow unless the user picks otherwise. */
fun defaultStartDate(today: LocalDate): LocalDate = today.plusDays(1)

/**
 * The start date the form shows and saves: the user's pick ([pickedEpochDay]) if they made one,
 * otherwise the default for the current [today]. So an untouched form left open past midnight
 * still starts the habit tomorrow, as the spec asks, rather than on the new today.
 */
fun startDateFor(pickedEpochDay: Long?, today: LocalDate): LocalDate =
    pickedEpochDay?.let(LocalDate::ofEpochDay) ?: defaultStartDate(today)

/** Start From allows today or later, never a past day. */
fun isSelectableStartDate(date: LocalDate, today: LocalDate): Boolean = !date.isBefore(today)
