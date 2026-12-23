package com.reevan.reevzhabitz

import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.data.HabitSchedule
import com.reevan.reevzhabitz.data.MonthDays
import com.reevan.reevzhabitz.data.PastSchedule
import com.reevan.reevzhabitz.data.Schedule
import com.reevan.reevzhabitz.data.Weekdays
import com.reevan.reevzhabitz.data.habitSchedule
import com.reevan.reevzhabitz.data.isDueOn
import com.reevan.reevzhabitz.data.schedule
import com.reevan.reevzhabitz.data.withSchedule
import com.reevan.reevzhabitz.ui.habitform.scheduleChangeNote
import com.reevan.reevzhabitz.util.formatMonthDays
import com.reevan.reevzhabitz.util.ordinal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.LocalDate

/** The schedule rules (data/Schedule.kt): which days a habit is due on, then and now. */
class ScheduleTest {

    // December 2026: the 1st is a Tuesday, the 14th a Monday, the 23rd (today) a Wednesday.
    private fun d(day: Int, month: Int = 12, year: Int = 2026) = LocalDate.of(year, month, day)

    private val today = d(23)
    private val everyDay = Schedule.EveryDay
    private val mondaysAndThursdays = Schedule.Weekly(setOf(MONDAY, THURSDAY))
    private val tuesdays = Schedule.Weekly(setOf(TUESDAY))

    // ---- One schedule ----------------------------------------------------------------------

    @Test
    fun weekly_isDueOnItsWeekdaysOnly() {
        assertTrue(mondaysAndThursdays.isDue(d(14)))
        assertTrue(mondaysAndThursdays.isDue(d(17)))
        assertFalse(mondaysAndThursdays.isDue(d(15)))
        assertTrue(everyDay.isDue(d(15)))
    }

    @Test
    fun monthly_isDueOnItsDaysOfTheMonth_andAMonthWithoutOneSkipsIt() {
        val firstAndLast = Schedule.Monthly(setOf(1, 15, 31))
        assertTrue(firstAndLast.isDue(d(1)))
        assertTrue(firstAndLast.isDue(d(15)))
        assertTrue(firstAndLast.isDue(d(31)))
        assertFalse(firstAndLast.isDue(d(30)))
        // April has no 31st: that day is skipped, not moved to the 30th.
        assertFalse(firstAndLast.isDue(d(30, 4, 2027)))
        assertTrue(firstAndLast.isDue(d(15, 4, 2027)))
        // February: nothing past the 28th in 2027, the 29th in a leap year.
        val the29th = Schedule.Monthly(setOf(29))
        assertTrue((1..28).none { the29th.isDue(d(it, 2, 2027)) })
        assertTrue(the29th.isDue(d(29, 2, 2028)))
    }

    @Test
    fun aScheduleNeedsAtLeastOneDay() {
        assertTrue(everyDay.isValid)
        assertTrue(Schedule.Monthly(setOf(31)).isValid)
        assertFalse(Schedule.Weekly(emptySet()).isValid)
        assertFalse(Schedule.Monthly(emptySet()).isValid)
    }

    @Test
    fun monthDays_maskRoundTrips_allThirtyOneFitAnInt() {
        assertEquals(1, MonthDays.toMask(setOf(1)))
        assertEquals(1 shl 30, MonthDays.toMask(setOf(31)))
        assertEquals(Int.MAX_VALUE, MonthDays.toMask(MonthDays.All.toSet()))
        assertEquals(MonthDays.All.toSet(), MonthDays.fromMask(Int.MAX_VALUE))
        assertEquals(setOf(1, 15, 31), MonthDays.fromMask(MonthDays.toMask(setOf(1, 15, 31))))
        assertEquals(emptySet<Int>(), MonthDays.fromMask(0))
        // Days that don't exist are dropped.
        assertEquals(0, MonthDays.toMask(setOf(0, 32)))
    }

    // ---- Stored form -------------------------------------------------------------------------

    @Test
    fun pastSchedules_encodeReadably_andRoundTrip() {
        val past = listOf(
            PastSchedule(d(1), everyDay),
            PastSchedule(d(10), mondaysAndThursdays),
            PastSchedule(d(20), Schedule.Monthly(setOf(15, 1, 31))),
        )
        assertEquals("2026-12-01:w1234567;2026-12-10:w14;2026-12-20:m1,15,31", PastSchedule.encode(past))
        assertEquals(past, PastSchedule.decode(PastSchedule.encode(past)))
        assertEquals("", PastSchedule.encode(emptyList()))
        assertEquals(emptyList<PastSchedule>(), PastSchedule.decode(""))
    }

    @Test
    fun pastSchedules_decodeSkipsWhatDoesntParse_andSortsByDay() {
        assertEquals(
            listOf(PastSchedule(d(1), tuesdays), PastSchedule(d(5), Schedule.Monthly(setOf(2)))),
            PastSchedule.decode("2026-12-05:m2,40; junk;2026-13-01:w1;2026-12-03:w;2026-12-04:x1;2026-12-01:w29"),
        )
    }

    // ---- Over time ---------------------------------------------------------------------------

    @Test
    fun eachDayGoesByTheScheduleInForceThen() {
        val schedule = HabitSchedule(
            current = Schedule.Monthly(setOf(23)),
            past = listOf(PastSchedule(d(10), everyDay), PastSchedule(d(20), mondaysAndThursdays)),
        )
        assertEquals(everyDay, schedule.on(d(1, 1)))
        assertEquals(everyDay, schedule.on(d(10)))
        assertEquals(mondaysAndThursdays, schedule.on(d(11)))
        assertEquals(mondaysAndThursdays, schedule.on(d(20)))
        assertEquals(Schedule.Monthly(setOf(23)), schedule.on(d(21)))
        assertTrue(schedule.isDue(d(9)))    // a Wednesday, while every day
        assertFalse(schedule.isDue(d(16)))  // a Wednesday, while Mondays and Thursdays
        assertTrue(schedule.isDue(d(17)))   // a Thursday then
        assertTrue(schedule.isDue(d(23)))   // the 23rd, now
        assertFalse(schedule.isDue(d(24)))
    }

    @Test
    fun aChange_keepsEveryEarlierDayOnTheOldSchedule() {
        val changed = HabitSchedule(everyDay).changedTo(mondaysAndThursdays, from = today, startDate = d(1))
        assertEquals(HabitSchedule(mondaysAndThursdays, listOf(PastSchedule(d(22), everyDay))), changed)
        assertTrue(changed.isDue(d(22)))
        assertFalse(changed.isDue(today))
    }

    @Test
    fun aChange_toAHabitNotStartedYet_justReplacesItsSchedule() {
        val notStarted = HabitSchedule(everyDay)
        assertEquals(HabitSchedule(tuesdays), notStarted.changedTo(tuesdays, from = today, startDate = d(24)))
        // Starting today, with the change counting from today: nothing before counted either.
        assertEquals(HabitSchedule(tuesdays), notStarted.changedTo(tuesdays, from = today, startDate = today))
    }

    @Test
    fun changes_overSeveralDays_eachKeepTheirStretch() {
        val first = HabitSchedule(everyDay).changedTo(mondaysAndThursdays, from = d(10), startDate = d(1))
        val second = first.changedTo(Schedule.Monthly(setOf(1, 15)), from = d(20), startDate = d(1))
        assertEquals(
            HabitSchedule(
                Schedule.Monthly(setOf(1, 15)),
                listOf(PastSchedule(d(9), everyDay), PastSchedule(d(19), mondaysAndThursdays)),
            ),
            second,
        )
    }

    @Test
    fun changingTwiceTheSameDay_leavesOnlyTheLast() {
        val once = HabitSchedule(everyDay).changedTo(mondaysAndThursdays, from = today, startDate = d(1))
        val twice = once.changedTo(tuesdays, from = today, startDate = d(1))
        assertEquals(HabitSchedule(tuesdays, listOf(PastSchedule(d(22), everyDay))), twice)
    }

    @Test
    fun changingBackTheSameDay_leavesNoTrace() {
        val once = HabitSchedule(everyDay).changedTo(mondaysAndThursdays, from = today, startDate = d(1))
        assertEquals(HabitSchedule(everyDay), once.changedTo(everyDay, from = today, startDate = d(1)))
    }

    @Test
    fun aChangeFromTomorrow_thenOneFromToday_cutsTheEarlierStretchShort() {
        // Ticked today: the first change counts from tomorrow; unticked again, the next from today.
        val fromTomorrow = HabitSchedule(everyDay).changedTo(mondaysAndThursdays, from = d(24), startDate = d(1))
        assertEquals(HabitSchedule(mondaysAndThursdays, listOf(PastSchedule(today, everyDay))), fromTomorrow)
        val fromToday = fromTomorrow.changedTo(tuesdays, from = today, startDate = d(1))
        assertEquals(HabitSchedule(tuesdays, listOf(PastSchedule(d(22), everyDay))), fromToday)
    }

    @Test
    fun goingBackToAnEarlierSchedule_laterOn_isAStretchOfItsOwn() {
        val schedule = HabitSchedule(everyDay)
            .changedTo(mondaysAndThursdays, from = d(10), startDate = d(1))
            .changedTo(everyDay, from = d(20), startDate = d(1))
        assertEquals(
            HabitSchedule(everyDay, listOf(PastSchedule(d(9), everyDay), PastSchedule(d(19), mondaysAndThursdays))),
            schedule,
        )
        assertTrue(schedule.isDue(d(2)))
        assertFalse(schedule.isDue(d(16)))
        assertTrue(schedule.isDue(d(21)))
    }

    @Test
    fun aChangeCountsFromToday_orTomorrowIfAlreadyTicked() {
        assertEquals(today, HabitSchedule.changeStarts(today, tickedToday = false))
        assertEquals(d(24), HabitSchedule.changeStarts(today, tickedToday = true))
    }

    // ---- On a habit --------------------------------------------------------------------------

    private val habit = Habit(
        name = "Pushups",
        description = "Three sets.",
        colorKey = "red",
        iconKey = "dumbbell",
        startDate = d(1),
        createdAt = 0L,
    )

    @Test
    fun aHabit_goesByItsMonthDaysIfItHasAny_elseItsWeekdays() {
        assertEquals(everyDay, habit.schedule)
        assertEquals(mondaysAndThursdays, habit.copy(days = setOf(MONDAY, THURSDAY)).schedule)
        assertEquals(Schedule.Monthly(setOf(5)), habit.copy(days = setOf(FRIDAY), monthDays = setOf(5)).schedule)
    }

    @Test
    fun aHabit_storesItsScheduleInItsColumns() {
        val history = HabitSchedule(Schedule.Monthly(setOf(1, 15)), listOf(PastSchedule(d(22), mondaysAndThursdays)))
        val monthly = habit.withSchedule(history)
        assertEquals(Weekdays.EveryDay, monthly.days)
        assertEquals(setOf(1, 15), monthly.monthDays)
        assertEquals(history, monthly.habitSchedule)
        val weekly = monthly.withSchedule(HabitSchedule(tuesdays))
        assertEquals(setOf(TUESDAY), weekly.days)
        assertEquals(emptySet<Int>(), weekly.monthDays)
        assertEquals(emptyList<PastSchedule>(), weekly.pastSchedules)
        assertTrue(monthly.isDueOn(d(17)))   // a Thursday, before the change
        assertFalse(monthly.isDueOn(d(24)))
    }

    // ---- In words ----------------------------------------------------------------------------

    @Test
    fun monthDays_inWords() {
        assertEquals("1st, 2nd, 3rd, 4th, 11th, 12th, 13th, 21st, 22nd, 23rd, 31st", formatMonthDays(setOf(31, 1, 2, 3, 4, 11, 12, 13, 21, 22, 23)))
        assertEquals("Every day", formatMonthDays(MonthDays.All.toSet()))
        assertEquals("No days", formatMonthDays(emptySet()))
        assertEquals("15th", ordinal(15))
    }

    @Test
    fun editsFootnote_saysFromWhenAChangeCounts() {
        assertEquals(
            "A change of days counts from today on. The days before keep the days they had, so its " +
                "statistics don't shift.",
            scheduleChangeNote(startDate = d(1), today = today, doneToday = false),
        )
        assertEquals(
            "It's done today, so a change of days counts from tomorrow on. The days before keep the " +
                "days they had, so its statistics don't shift.",
            scheduleChangeNote(startDate = d(1), today = today, doneToday = true),
        )
        // Not started by then: no past to keep, so nothing to say.
        assertNull(scheduleChangeNote(startDate = today, today = today, doneToday = false))
        assertNull(scheduleChangeNote(startDate = d(28), today = today, doneToday = true))
    }
}
