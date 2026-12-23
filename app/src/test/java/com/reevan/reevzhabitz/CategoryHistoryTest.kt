package com.reevan.reevzhabitz

import com.reevan.reevzhabitz.data.HabitSchedule
import com.reevan.reevzhabitz.data.Schedule
import com.reevan.reevzhabitz.ui.statistics.CategoryDay
import com.reevan.reevzhabitz.ui.statistics.CategoryDayStatus
import com.reevan.reevzhabitz.ui.statistics.CategoryHistory
import com.reevan.reevzhabitz.ui.statistics.HabitHistory
import com.reevan.reevzhabitz.ui.statistics.StatsSummary
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class CategoryHistoryTest {

    // October 2026 starts on a Thursday: the 5th and 12th are Mondays, the 15th (today) a Thursday.
    private val today = LocalDate.of(2026, 10, 15)

    private fun d(day: Int, month: Int = 10) = LocalDate.of(2026, month, day)

    private fun range(from: Int, to: Int) = (from..to).map { d(it) }

    private fun habit(
        done: List<LocalDate> = emptyList(),
        start: LocalDate = d(1),
        minimal: List<LocalDate> = emptyList(),
        deletedOn: LocalDate? = null,
        days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
        createdOn: LocalDate = start.minusDays(1),
    ) = HabitHistory(start, createdOn, deletedOn, done, today, HabitSchedule(Schedule.Weekly(days)), minimal)

    private fun category(vararg habits: HabitHistory) = CategoryHistory(habits.toList(), today)

    private val mondaysAndFridays = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)

    // ---- Calendar ------------------------------------------------------------------------------

    @Test
    fun day_isGreenRingAmberRedOrGrey_byHowManyOfThoseDueWereDone() {
        val read = habit(done = listOf(d(2), d(3)), minimal = listOf(d(5)))
        val walk = habit(done = listOf(d(3), d(4), d(5)))
        val c = category(read, walk)

        assertEquals(CategoryDay(CategoryDayStatus.PARTLY_DONE, 1, 2), c.dayOn(d(2)))
        assertEquals(CategoryDay(CategoryDayStatus.ALL_DONE, 2, 2), c.dayOn(d(3)))
        assertEquals(CategoryDay(CategoryDayStatus.PARTLY_DONE, 1, 2), c.dayOn(d(4)))
        assertEquals(CategoryDay(CategoryDayStatus.ALL_DONE_SOME_MINIMALLY, 2, 2), c.dayOn(d(5)))
        assertEquals(CategoryDay(CategoryDayStatus.NONE_DONE, 0, 2), c.dayOn(d(6)))
        assertEquals(CategoryDayStatus.FUTURE, c.dayOn(d(16)).status)
    }

    @Test
    fun day_countsOnlyTheHabitsDueThatDay_andIsGreyWhenNoneIs() {
        val daily = habit(done = listOf(d(5), d(13)))
        val monFri = habit(start = d(10), days = mondaysAndFridays, done = listOf(d(12)))
        val c = category(daily, monFri)

        // Before the second habit started, only the first was due.
        assertEquals(CategoryDay(CategoryDayStatus.ALL_DONE, 1, 1), c.dayOn(d(5)))
        // A Monday after: both.
        assertEquals(CategoryDay(CategoryDayStatus.PARTLY_DONE, 1, 2), c.dayOn(d(12)))
        // A Tuesday: only the daily one.
        assertEquals(CategoryDay(CategoryDayStatus.ALL_DONE, 1, 1), c.dayOn(d(13)))
        // Before either started: nothing due, so grey, not red as in a habit's own calendar.
        assertEquals(CategoryDay(CategoryDayStatus.NOTHING_DUE, 0, 0), c.dayOn(d(30, 9)))
        // Not one of its weekdays, and it is the only habit.
        assertEquals(CategoryDayStatus.NOTHING_DUE, category(monFri).dayOn(d(13)).status)
    }

    @Test
    fun day_aRemovedHabitCountsUntilItsRemoval_itsRemovalDayOnlyIfTicked() {
        val kept = habit(done = range(1, 14))
        val goneUnticked = habit(done = range(1, 7), deletedOn = d(8))
        val goneTicked = habit(done = range(1, 8), deletedOn = d(8))

        assertEquals(CategoryDay(CategoryDayStatus.ALL_DONE, 2, 2), c(kept, goneUnticked).dayOn(d(7)))
        assertEquals(CategoryDay(CategoryDayStatus.ALL_DONE, 1, 1), c(kept, goneUnticked).dayOn(d(8)))
        assertEquals(CategoryDay(CategoryDayStatus.ALL_DONE, 2, 2), c(kept, goneTicked).dayOn(d(8)))
        assertEquals(CategoryDay(CategoryDayStatus.ALL_DONE, 1, 1), c(kept, goneTicked).dayOn(d(9)))
    }

    private fun c(vararg habits: HabitHistory) = category(*habits)

    @Test
    fun today_showsHowFarItHasGot() {
        val a = habit(done = listOf(today))
        val b = habit()
        assertEquals(CategoryDayStatus.PARTLY_DONE, category(a, b).dayOn(today).status)
        assertEquals(CategoryDayStatus.NONE_DONE, category(b).dayOn(today).status)
        assertEquals(CategoryDayStatus.ALL_DONE, category(a).dayOn(today).status)
    }

    // ---- Numbers -------------------------------------------------------------------------------

    @Test
    fun habitDays_areItsHabitsOwnNumbersAddedUp() {
        val read = habit(done = range(1, 10), minimal = listOf(d(11), d(12)))
        val walk = habit(start = d(5), done = range(5, 7), days = mondaysAndFridays)
        val gone = habit(done = range(1, 3), deletedOn = d(4))
        val summary = category(read, walk, gone).summary

        val parts = listOf(read, walk, gone).map { it.summary }
        assertEquals(parts.sumOf { it.done }, summary.done)
        assertEquals(parts.sumOf { it.due }, summary.due)
        assertEquals(parts.sumOf { it.minimal }, summary.minimal)
        // Read: 10 of 14 settled days; Walk: Mon 5 and Fri 9, Mon 12 due, 5 done; Gone: 3 of 3.
        assertEquals(14, summary.done)
        assertEquals(14 + 3 + 3, summary.due)
        assertEquals(2, summary.minimal)
    }

    @Test
    fun streak_countsDaysWithEveryHabitDone_minimalOnesIncluded() {
        val a = habit(done = range(1, 14))
        val b = habit(done = range(1, 14) - d(7), minimal = listOf(d(7)))
        val summary = category(a, b).summary
        // Today isn't done yet, which doesn't break it.
        assertEquals(14, summary.currentStreak)
        assertEquals(14, summary.longestStreak)

        val bothToday = category(habit(done = range(1, 15)), habit(done = range(1, 15))).summary
        assertEquals(15, bothToday.currentStreak)
    }

    @Test
    fun streak_breaksOnAPartlyDoneDay_butNotWhileTodayIsPartlyDone() {
        val a = habit(done = range(1, 15))
        val b = habit(done = range(1, 5) + range(7, 14))
        val summary = category(a, b).summary
        assertEquals(8, summary.currentStreak)   // the 7th to the 14th; today is still open
        assertEquals(8, summary.longestStreak)

        val brokenFirst = category(habit(done = range(1, 14)), habit(done = range(1, 9) + range(11, 14)))
        assertEquals(StatsSummary(27, 28, 4, 9, 0), brokenFirst.summary)
    }

    @Test
    fun streak_daysWithNothingDue_neitherAddNorBreak() {
        // Due Mondays and Fridays: the 2nd, 5th, 9th and 12th so far, all done.
        val monFri = habit(days = mondaysAndFridays, done = listOf(d(2), d(5), d(9), d(12)))
        assertEquals(4, category(monFri).summary.currentStreak)
    }

    @Test
    fun streak_aRemovedHabitStopsCountingWhenRemoved() {
        val kept = habit(done = range(1, 14))
        val gone = habit(done = range(1, 4), deletedOn = d(5))
        assertEquals(14, category(kept, gone).summary.currentStreak)
    }

    @Test
    fun emptyCategory_hasNothingToShow() {
        val empty = CategoryHistory(emptyList(), today)
        assertEquals(StatsSummary(0, 0, 0, 0, 0), empty.summary)
        assertEquals(CategoryDayStatus.NOTHING_DUE, empty.dayOn(d(3)).status)
        assertEquals(YearMonth.of(2026, 10), empty.firstMonth)
        assertEquals(YearMonth.of(2026, 10), empty.lastMonth)
    }

    // ---- Paging --------------------------------------------------------------------------------

    @Test
    fun months_runFromItsEarliestHabit_toNow_orToItsLastRemoval() {
        val old = habit(start = d(1, 9), createdOn = d(31, 8))
        val new = habit(start = d(10))
        val c = category(old, new)
        assertEquals(YearMonth.of(2026, 8), c.firstMonth)
        assertEquals(YearMonth.of(2026, 10), c.lastMonth)
        assertEquals(YearMonth.of(2026, 10), c.openingMonth)

        val allGone = category(
            habit(start = d(1, 8), deletedOn = d(20, 8)),
            habit(start = d(1, 8), deletedOn = d(3, 9)),
        )
        assertEquals(YearMonth.of(2026, 9), allGone.lastMonth)
    }
}
