package com.reevan.reevzhabitz

import com.reevan.reevzhabitz.data.HabitSchedule
import com.reevan.reevzhabitz.data.PastSchedule
import com.reevan.reevzhabitz.data.Schedule
import com.reevan.reevzhabitz.ui.statistics.DayStatus
import com.reevan.reevzhabitz.ui.statistics.HabitHistory
import com.reevan.reevzhabitz.ui.statistics.StatsSummary
import com.reevan.reevzhabitz.ui.statistics.monthGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class HabitHistoryTest {

    private val today = LocalDate.of(2026, 10, 15)
    private val start = LocalDate.of(2026, 10, 1)

    private fun d(day: Int, month: Int = 10) = LocalDate.of(2026, month, day)

    private fun history(
        done: List<LocalDate>,
        startDate: LocalDate = start,
        deletedOn: LocalDate? = null,
        createdOn: LocalDate = startDate.minusDays(1),
        now: LocalDate = today,
        days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
        minimal: List<LocalDate> = emptyList(),
        schedule: HabitSchedule = HabitSchedule(Schedule.Weekly(days)),
    ) = HabitHistory(startDate, createdOn, deletedOn, done, now, schedule, minimal)

    // October 2026 starts on a Thursday, so today (the 15th) is a Thursday.
    private val mondaysAndFridays = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)

    // ---- Calendar colours ----------------------------------------------------------------

    @Test
    fun status_followsTheSpecRules() {
        val h = history(done = listOf(d(10), d(15)))
        assertEquals(DayStatus.MISSED, h.statusOn(d(28, 9)))   // before start: red
        assertEquals(DayStatus.MISSED, h.statusOn(d(9)))       // due, not done: red
        assertEquals(DayStatus.DONE, h.statusOn(d(10)))        // done: green
        assertEquals(DayStatus.DONE, h.statusOn(d(15)))        // today, done: green
        assertEquals(DayStatus.FUTURE, h.statusOn(d(16)))      // future: grey
    }

    @Test
    fun status_todayUntickedIsRed() {
        assertEquals(DayStatus.MISSED, history(done = emptyList()).statusOn(today))
    }

    @Test
    fun status_deletedHabit_greyAfterDeletion_deletionDayGreyUnlessDone() {
        val deleted = d(12)
        val h = history(done = listOf(d(11)), deletedOn = deleted)
        assertEquals(DayStatus.DONE, h.statusOn(d(11)))
        assertEquals(DayStatus.AFTER_DELETION, h.statusOn(deleted))
        assertEquals(DayStatus.AFTER_DELETION, h.statusOn(d(13)))
        assertEquals(DayStatus.FUTURE, h.statusOn(d(20)))   // beyond today is still just future

        val tickedThenDeleted = history(done = listOf(d(12)), deletedOn = deleted)
        assertEquals(DayStatus.DONE, tickedThenDeleted.statusOn(deleted))
    }

    // ---- Numbers -------------------------------------------------------------------------

    @Test
    fun summary_countsOnlyFromTheStartDate() {
        // 1–14 Oct have settled: 14 due days. Today (15th) unticked doesn't count yet.
        val h = history(done = listOf(d(1), d(2), d(3), d(10)))
        assertEquals(4, h.summary.done)
        assertEquals(14, h.summary.due)
    }

    @Test
    fun summary_todayCountsOnceTicked() {
        val h = history(done = listOf(d(14), d(15)))
        assertEquals(StatsSummary(done = 2, due = 15, currentStreak = 2, longestStreak = 2), h.summary)
    }

    @Test
    fun currentStreak_survivesAnUntickedToday() {
        // Done 12th–14th; today (15th) not yet. The streak is still alive at 3.
        val h = history(done = listOf(d(12), d(13), d(14)))
        assertEquals(3, h.summary.currentStreak)
    }

    @Test
    fun currentStreak_breaksWhenYesterdayWasMissed() {
        // Done 10th–13th, missed the 14th: the streak is gone, though the run is still the longest.
        val h = history(done = listOf(d(10), d(11), d(12), d(13)))
        assertEquals(0, h.summary.currentStreak)
        assertEquals(4, h.summary.longestStreak)
    }

    @Test
    fun longestStreak_picksTheLongestRun() {
        val h = history(done = listOf(d(1), d(2), d(4), d(5), d(6), d(7), d(9), d(14), d(15)))
        assertEquals(4, h.summary.longestStreak)   // 4th–7th
        assertEquals(2, h.summary.currentStreak)   // 14th–15th
    }

    @Test
    fun perfectRecord() {
        val h = history(done = (1..15).map { d(it) })
        assertEquals(StatsSummary(done = 15, due = 15, currentStreak = 15, longestStreak = 15), h.summary)
    }

    @Test
    fun startsToday_untickedHasNothingToCountYet() {
        assertEquals(StatsSummary(0, 0, 0, 0), history(done = emptyList(), startDate = today).summary)
    }

    @Test
    fun startsToday_tickedIsOneForOne() {
        assertEquals(
            StatsSummary(done = 1, due = 1, currentStreak = 1, longestStreak = 1),
            history(done = listOf(today), startDate = today).summary,
        )
    }

    @Test
    fun notStartedYet_isAllZero() {
        assertEquals(StatsSummary(0, 0, 0, 0), history(done = emptyList(), startDate = d(20)).summary)
    }

    @Test
    fun deletedHabit_numbersFreezeAtDeletion() {
        // Due 1st–11th (11 days; the 12th is the deletion day, unticked → not counted).
        val h = history(done = listOf(d(9), d(10), d(11)), deletedOn = d(12))
        assertEquals(StatsSummary(done = 3, due = 11, currentStreak = 3, longestStreak = 3), h.summary)
    }

    @Test
    fun deletedHabit_deletionDayCountsIfTicked() {
        val h = history(done = listOf(d(11), d(12)), deletedOn = d(12))
        assertEquals(StatsSummary(done = 2, due = 12, currentStreak = 2, longestStreak = 2), h.summary)
    }

    @Test
    fun deletedBeforeItStarted_hasNoNumbers() {
        assertEquals(
            StatsSummary(0, 0, 0, 0),
            history(done = emptyList(), startDate = d(20), deletedOn = d(14)).summary,
        )
    }

    @Test
    fun streaksRunAcrossMonthAndYearEnds() {
        val h = HabitHistory(
            startDate = LocalDate.of(2026, 12, 30),
            createdOn = LocalDate.of(2026, 12, 29),
            deletedOn = null,
            doneDays = listOf(LocalDate.of(2026, 12, 30), LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1)),
            today = LocalDate.of(2027, 1, 2),
        )
        assertEquals(StatsSummary(done = 3, due = 3, currentStreak = 3, longestStreak = 3), h.summary)
    }

    @Test
    fun leapDay_isJustAnotherDay() {
        val h = HabitHistory(
            startDate = LocalDate.of(2028, 2, 28),
            createdOn = LocalDate.of(2028, 2, 28),
            deletedOn = null,
            doneDays = listOf(LocalDate.of(2028, 2, 28), LocalDate.of(2028, 2, 29), LocalDate.of(2028, 3, 1)),
            today = LocalDate.of(2028, 3, 2),
        )
        assertEquals(StatsSummary(done = 3, due = 3, currentStreak = 3, longestStreak = 3), h.summary)
    }

    // ---- Month paging --------------------------------------------------------------------

    @Test
    fun months_activeHabitPagesFromCreationToNowAndOpensOnNow() {
        val h = history(done = emptyList(), startDate = d(1), createdOn = d(28, 9))
        assertEquals(YearMonth.of(2026, 9), h.firstMonth)
        assertEquals(YearMonth.of(2026, 10), h.lastMonth)
        assertEquals(YearMonth.of(2026, 10), h.openingMonth)
    }

    @Test
    fun months_deletedHabitOpensOnTheDeletionMonth() {
        val h = HabitHistory(
            startDate = LocalDate.of(2026, 6, 1),
            createdOn = LocalDate.of(2026, 5, 30),
            deletedOn = LocalDate.of(2026, 8, 20),
            doneDays = emptyList(),
            today = today,
        )
        assertEquals(YearMonth.of(2026, 5), h.firstMonth)
        assertEquals(YearMonth.of(2026, 8), h.lastMonth)
        assertEquals(YearMonth.of(2026, 8), h.openingMonth)
    }

    // ---- Month grid ----------------------------------------------------------------------

    @Test
    fun monthGrid_october2026_startingSunday() {
        // 1 Oct 2026 is a Thursday: four blanks (Sun–Wed) first.
        val cells = monthGrid(YearMonth.of(2026, 10), DayOfWeek.SUNDAY)
        assertEquals(35, cells.size)
        (0..3).forEach { assertNull(cells[it]) }
        assertEquals(d(1), cells[4])
        assertEquals(d(31), cells[34])
    }

    @Test
    fun monthGrid_october2026_startingMonday() {
        val cells = monthGrid(YearMonth.of(2026, 10), DayOfWeek.MONDAY)
        assertEquals(35, cells.size)
        (0..2).forEach { assertNull(cells[it]) }
        assertEquals(d(1), cells[3])
        assertNull(cells[34])   // 31st is a Saturday; Sunday's cell is blank
    }

    @Test
    fun monthGrid_needsSixRowsSometimes_andIsAlwaysWholeWeeks() {
        // August 2026 starts on a Saturday: with Sunday first it spans six rows.
        assertEquals(42, monthGrid(YearMonth.of(2026, 8), DayOfWeek.SUNDAY).size)
        // February 2026 starts on a Sunday and has 28 days: exactly four rows.
        assertEquals(28, monthGrid(YearMonth.of(2026, 2), DayOfWeek.SUNDAY).size)
        (1..12).forEach { m ->
            DayOfWeek.entries.forEach { first ->
                val cells = monthGrid(YearMonth.of(2026, m), first)
                assertEquals(0, cells.size % 7)
                assertEquals(YearMonth.of(2026, m).lengthOfMonth(), cells.count { it != null })
                assertEquals(first, cells.first { it != null }!!.let { day ->
                    day.minusDays(cells.indexOf(day).toLong()).dayOfWeek
                })
            }
        }
    }

    // ---- A schedule changed in Edit Habit --------------------------------------------------

    @Test
    fun changedDays_theDaysBeforeKeepTheOldSchedule_soTheirNumbersStay() {
        // Every day up to the 9th, then Mondays and Fridays from the 10th.
        val schedule = HabitSchedule(
            Schedule.Weekly(mondaysAndFridays),
            listOf(PastSchedule(d(9), Schedule.EveryDay)),
        )
        val done = (1..9).filter { it != 4 }.map { d(it) } + d(12)
        val h = history(done = done, schedule = schedule)
        assertEquals(DayStatus.MISSED, h.statusOn(d(4)))           // a Sunday, due back then
        assertEquals(DayStatus.DONE, h.statusOn(d(6)))             // a Tuesday, due back then
        assertEquals(DayStatus.NOT_SCHEDULED, h.statusOn(d(11)))   // a Sunday, not any more
        assertEquals(DayStatus.NOT_SCHEDULED, h.statusOn(d(13)))   // a Tuesday, not any more
        assertEquals(DayStatus.NOT_SCHEDULED, h.statusOn(today))   // a Thursday
        // Due: the 1st to the 9th (nine days), then Monday the 12th. The run since the 5th carries
        // on through the change.
        assertEquals(StatsSummary(done = 9, due = 10, currentStreak = 6, longestStreak = 6), h.summary)
        // Exactly what it showed for those days before the change.
        val before = history(done = done.filter { it <= d(9) }, now = d(10))
        assertEquals(StatsSummary(done = 8, due = 9, currentStreak = 5, longestStreak = 5), before.summary)
        (1..9).forEach { assertEquals(before.statusOn(d(it)), h.statusOn(d(it))) }
    }

    // ---- Habits due on some days of the month ---------------------------------------------

    @Test
    fun monthDays_onlyThoseDaysAreDue_andTodayWaitsUntilItEnds() {
        val h = history(
            done = listOf(d(1, 9), d(1)),
            startDate = d(1, 9),
            schedule = HabitSchedule(Schedule.Monthly(setOf(1, 15))),
        )
        assertEquals(DayStatus.DONE, h.statusOn(d(1, 9)))
        assertEquals(DayStatus.MISSED, h.statusOn(d(15, 9)))
        assertEquals(DayStatus.NOT_SCHEDULED, h.statusOn(d(2)))
        assertEquals(DayStatus.MISSED, h.statusOn(today))          // the 15th, not ticked yet
        // Due: 1 and 15 September, 1 October; today not yet. The missed 15th broke the run.
        assertEquals(StatsSummary(done = 2, due = 3, currentStreak = 1, longestStreak = 1), h.summary)
    }

    @Test
    fun monthDays_aMonthWithoutTheDay_skipsIt() {
        // The 31st only: September has none, so nothing has been due yet.
        val h = history(
            done = emptyList(),
            startDate = d(1, 9),
            schedule = HabitSchedule(Schedule.Monthly(setOf(31))),
        )
        assertEquals(DayStatus.NOT_SCHEDULED, h.statusOn(d(30, 9)))
        assertEquals(StatsSummary(0, 0, 0, 0), h.summary)
        assertEquals(DayStatus.FUTURE, h.statusOn(d(31)))
    }

    // ---- Habits due on some weekdays only -------------------------------------------------

    @Test
    fun weekdays_offDaysAreGrey_dueDaysFollowTheUsualRules() {
        val h = history(done = listOf(d(2)), days = mondaysAndFridays)
        assertEquals(DayStatus.DONE, h.statusOn(d(2)))             // Friday, done
        assertEquals(DayStatus.NOT_SCHEDULED, h.statusOn(d(3)))    // Saturday
        assertEquals(DayStatus.MISSED, h.statusOn(d(5)))           // Monday, not done
        assertEquals(DayStatus.NOT_SCHEDULED, h.statusOn(today))   // a Thursday
        assertEquals(DayStatus.FUTURE, h.statusOn(d(16)))          // Friday to come: still future
        assertEquals(DayStatus.MISSED, h.statusOn(d(28, 9)))       // a Monday before the start
        assertEquals(DayStatus.NOT_SCHEDULED, h.statusOn(d(27, 9))) // a Sunday before the start
    }

    @Test
    fun weekdays_onlyDueDaysCount_andOffDaysNeverBreakTheStreak() {
        // Due so far: Fri 2, Mon 5, Fri 9, Mon 12. Every one done: an unbroken run of four.
        assertEquals(
            StatsSummary(done = 4, due = 4, currentStreak = 4, longestStreak = 4),
            history(done = listOf(d(2), d(5), d(9), d(12)), days = mondaysAndFridays).summary,
        )
        // Monday the 5th missed: it breaks the run, the off days around it don't.
        assertEquals(
            StatsSummary(done = 3, due = 4, currentStreak = 2, longestStreak = 2),
            history(done = listOf(d(2), d(9), d(12)), days = mondaysAndFridays).summary,
        )
    }

    @Test
    fun weekdays_todayDueAndUnticked_waitsUntilItEnds() {
        val thursdays = setOf(DayOfWeek.THURSDAY)
        // Thursdays the 1st and 8th done; today, the 15th, is due but not ticked yet.
        assertEquals(
            StatsSummary(done = 2, due = 2, currentStreak = 2, longestStreak = 2),
            history(done = listOf(d(1), d(8)), days = thursdays).summary,
        )
        assertEquals(
            StatsSummary(done = 3, due = 3, currentStreak = 3, longestStreak = 3),
            history(done = listOf(d(1), d(8), d(15)), days = thursdays).summary,
        )
    }

    @Test
    fun weekdays_deletedOnADueDay_thatDayCountsOnlyIfTicked() {
        val h = history(done = listOf(d(2), d(5), d(9)), deletedOn = d(12), days = mondaysAndFridays)
        assertEquals(DayStatus.AFTER_DELETION, h.statusOn(d(12)))
        assertEquals(DayStatus.AFTER_DELETION, h.statusOn(d(13)))
        assertEquals(StatsSummary(done = 3, due = 3, currentStreak = 3, longestStreak = 3), h.summary)
    }

    @Test
    fun weekdays_startedButNoDueDayYet_hasNothingToCount() {
        // Started on Saturday the 10th; its first Friday is still to come.
        val h = history(done = emptyList(), startDate = d(10), days = setOf(DayOfWeek.FRIDAY))
        assertEquals(StatsSummary(0, 0, 0, 0), h.summary)
    }

    // ---- Minimal completion --------------------------------------------------------------

    @Test
    fun minimal_isItsOwnColour_onAnyDayItLands() {
        val deleted = d(12)
        val h = history(done = listOf(d(10)), minimal = listOf(d(11), d(15)))
        assertEquals(DayStatus.DONE, h.statusOn(d(10)))
        assertEquals(DayStatus.MINIMAL, h.statusOn(d(11)))
        assertEquals(DayStatus.MINIMAL, h.statusOn(today))
        assertEquals(DayStatus.MISSED, h.statusOn(d(9)))
        // Done minimally on the day it was deleted: shown, like a full tick would be.
        val gone = history(done = emptyList(), minimal = listOf(deleted), deletedOn = deleted)
        assertEquals(DayStatus.MINIMAL, gone.statusOn(deleted))
    }

    @Test
    fun minimal_addsToTheStreak_butNotToDaysDone() {
        // Done 12 Oct, minimally 13 Oct, done 14 Oct: a three-day streak, 2 of 14 days done.
        val h = history(done = listOf(d(12), d(14)), minimal = listOf(d(13)))
        assertEquals(
            StatsSummary(done = 2, due = 14, currentStreak = 3, longestStreak = 3, minimal = 1),
            h.summary,
        )
    }

    @Test
    fun minimal_aloneKeepsAStreakGoing() {
        val h = history(done = emptyList(), minimal = listOf(d(13), d(14)))
        assertEquals(0, h.summary.done)
        assertEquals(2, h.summary.currentStreak)
        assertEquals(2, h.summary.minimal)
    }

    @Test
    fun minimal_today_countsAsTickedToday() {
        // An unticked today waits; one done minimally counts now, so the streak reaches it.
        val h = history(done = listOf(d(14)), minimal = listOf(today))
        assertEquals(
            StatsSummary(done = 1, due = 15, currentStreak = 2, longestStreak = 2, minimal = 1),
            h.summary,
        )
    }

    @Test
    fun minimal_onItsWeekdays_carriesTheStreakOverTheOffDays() {
        // Mondays and Fridays: missed Fri 2, done Mon 5 and Fri 9, minimally Mon 12 — a streak
        // of three, 2 of the 4 due days done.
        val h = history(
            done = listOf(d(5), d(9)),
            minimal = listOf(d(12)),
            days = mondaysAndFridays,
        )
        assertEquals(DayStatus.MINIMAL, h.statusOn(d(12)))
        assertEquals(
            StatsSummary(done = 2, due = 4, currentStreak = 3, longestStreak = 3, minimal = 1),
            h.summary,
        )
    }

    @Test
    fun minimal_aDayInBothSets_countsAsFull() {
        // Can't happen (one tick a day), but if it did the full tick wins.
        val h = history(done = listOf(d(14)), minimal = listOf(d(14)))
        assertEquals(DayStatus.DONE, h.statusOn(d(14)))
        assertEquals(0, h.summary.minimal)
        assertEquals(1, h.summary.done)
    }
}
