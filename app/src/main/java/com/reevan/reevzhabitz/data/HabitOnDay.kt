package com.reevan.reevzhabitz.data

import androidx.room.Embedded

/** A habit together with how it stands on the day it was queried for. */
data class HabitOnDay(
    @Embedded val habit: Habit,
    /** Done that day, fully or minimally. */
    val done: Boolean,
    /** Done that day in its minimal version only. */
    val minimal: Boolean = false,
    /** How many minimal completions it has had in that day's month, out of [MINIMAL_PER_MONTH]. */
    val minimalUsed: Int = 0,
)
