package com.reevan.reevzhabitz

import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.data.HabitOnDay
import com.reevan.reevzhabitz.data.MINIMAL_PER_MONTH
import com.reevan.reevzhabitz.ui.home.MinimalOption
import com.reevan.reevzhabitz.ui.home.minimalOption
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Home's long-press "Minimal completion": when it can be used, and what it says when not. */
class MinimalOptionTest {

    private val today = LocalDate.of(2026, 10, 15)

    private fun item(
        used: Int = 0,
        done: Boolean = false,
        minimal: Boolean = false,
        minimalVersion: String = "Two pages.",
    ) = HabitOnDay(
        habit = Habit(
            name = "Read",
            description = "Ten pages.",
            colorKey = "teal",
            iconKey = "book",
            startDate = today,
            createdAt = 0,
            minimalDescription = minimalVersion,
        ),
        done = done,
        minimal = minimal,
        minimalUsed = used,
    )

    @Test
    fun fourAMonth() {
        assertEquals(4, MINIMAL_PER_MONTH)
        assertEquals(MinimalOption.Available(left = 4), minimalOption(item(), today))
        assertEquals(MinimalOption.Available(left = 1), minimalOption(item(used = 3), today))
    }

    @Test
    fun allUsed_saysWhenTheNextOnesCome() {
        assertEquals(
            MinimalOption.NoneLeft(freshOn = LocalDate.of(2026, 11, 1)),
            minimalOption(item(used = 4), today),
        )
        // December's come back on New Year's Day.
        assertEquals(
            MinimalOption.NoneLeft(freshOn = LocalDate.of(2027, 1, 1)),
            minimalOption(item(used = 4), LocalDate.of(2026, 12, 31)),
        )
    }

    @Test
    fun alreadyTickedToday_saysHow() {
        assertEquals(MinimalOption.DoneToday, minimalOption(item(done = true), today))
        assertEquals(
            MinimalOption.DoneMinimallyToday,
            minimalOption(item(done = true, minimal = true, used = 4), today),
        )
    }

    @Test
    fun aHabitWithNoMinimalVersion_hasNoneToOffer() {
        assertEquals(MinimalOption.NoMinimalVersion, minimalOption(item(minimalVersion = ""), today))
        assertEquals(MinimalOption.NoMinimalVersion, minimalOption(item(minimalVersion = "  "), today))
        // Being done says so first: there is nothing to add for today either way.
        assertEquals(
            MinimalOption.DoneToday,
            minimalOption(item(minimalVersion = "", done = true), today),
        )
    }
}
