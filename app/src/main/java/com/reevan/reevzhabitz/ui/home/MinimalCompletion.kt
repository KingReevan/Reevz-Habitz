package com.reevan.reevzhabitz.ui.home

import com.reevan.reevzhabitz.data.HabitOnDay
import com.reevan.reevzhabitz.data.MINIMAL_PER_MONTH
import java.time.LocalDate

/** The one item in Home's long-press menu. */
const val MINIMAL_COMPLETION = "Minimal completion"

/** What Home's long-press "Minimal completion" can do for a habit today. */
sealed interface MinimalOption {

    /** It can be done minimally now; [left] of this month's [MINIMAL_PER_MONTH], this one included. */
    data class Available(val left: Int) : MinimalOption

    /** Already ticked today in full. */
    data object DoneToday : MinimalOption

    /** Already done minimally today. */
    data object DoneMinimallyToday : MinimalOption

    /** A habit from before minimal completion, with no minimal version yet (added in Edit Habit). */
    data object NoMinimalVersion : MinimalOption

    /** This month's are all used; the next ones come on [freshOn], the 1st of next month. */
    data class NoneLeft(val freshOn: LocalDate) : MinimalOption
}

/** The rule behind Home's long-press menu for [item] on [today]. */
fun minimalOption(item: HabitOnDay, today: LocalDate): MinimalOption = when {
    item.minimal -> MinimalOption.DoneMinimallyToday
    item.done -> MinimalOption.DoneToday
    item.habit.minimalDescription.isBlank() -> MinimalOption.NoMinimalVersion
    item.minimalUsed >= MINIMAL_PER_MONTH ->
        MinimalOption.NoneLeft(freshOn = today.withDayOfMonth(1).plusMonths(1))
    else -> MinimalOption.Available(left = MINIMAL_PER_MONTH - item.minimalUsed)
}
