package com.reevan.reevzhabitz

import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.data.PastSchedule
import com.reevan.reevzhabitz.data.Schedule
import com.reevan.reevzhabitz.data.schedule
import com.reevan.reevzhabitz.ui.habitform.HabitDraft
import com.reevan.reevzhabitz.ui.habitform.defaultStartDate
import com.reevan.reevzhabitz.ui.habitform.isSelectableStartDate
import com.reevan.reevzhabitz.ui.habitform.startDateFor
import com.reevan.reevzhabitz.util.datePickerMillisToLocalDate
import com.reevan.reevzhabitz.util.formatLongDate
import com.reevan.reevzhabitz.util.toDatePickerMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import java.util.TimeZone

class HabitDraftTest {

    private val today = LocalDate.of(2026, 10, 3)

    private val health = Category(id = 4, name = "Health", colorKey = "sky", iconKey = "heart")

    private val complete = HabitDraft(
        name = "  Drink Water ",
        description = " Eight glasses. ",
        minimalDescription = " Two glasses. ",
        iconKey = "water",
        startDate = today.plusDays(1),
        category = health,
    )

    @Test
    fun complete_needsEveryField() {
        assertTrue(complete.isComplete)
        assertFalse(complete.copy(description = "").isComplete)
        assertFalse(complete.copy(description = "  ").isComplete)
        assertFalse(complete.copy(minimalDescription = "").isComplete)
        assertFalse(complete.copy(minimalDescription = " \n ").isComplete)
        assertFalse(complete.copy(name = "   ").isComplete)
        assertFalse(complete.copy(category = null).isComplete)
        assertFalse(complete.copy(iconKey = null).isComplete)
        assertFalse(complete.copy(schedule = Schedule.Weekly(emptySet())).isComplete)
        assertFalse(complete.copy(schedule = Schedule.Monthly(emptySet())).isComplete)
    }

    @Test
    fun days_defaultToEveryDay_andAPickedSetIsKept() {
        assertEquals(DayOfWeek.entries.toSet(), complete.toHabit(today, 0).days)
        assertEquals(emptySet<Int>(), complete.toHabit(today, 0).monthDays)
        val picked = setOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY)
        assertEquals(picked, complete.copy(schedule = Schedule.Weekly(picked)).toHabit(today, 0).days)
    }

    @Test
    fun daysOfTheMonth_areKept_andItsWeekdaysAreEveryDay() {
        val habit = complete.copy(schedule = Schedule.Monthly(setOf(1, 15, 31))).toHabit(today, 0)
        assertEquals(setOf(1, 15, 31), habit.monthDays)
        assertEquals(DayOfWeek.entries.toSet(), habit.days)
        assertEquals(Schedule.Monthly(setOf(1, 15, 31)), habit.schedule)
        assertEquals(emptyList<PastSchedule>(), habit.pastSchedules)
    }

    @Test
    fun toHabit_trimsTextAndKeepsTheChoices() {
        val habit = complete.toHabit(today, createdAt = 1234L)
        assertEquals("Drink Water", habit.name)
        assertEquals("Eight glasses.", habit.description)
        assertEquals("Two glasses.", habit.minimalDescription)
        assertEquals("water", habit.iconKey)
        assertEquals(today.plusDays(1), habit.startDate)
        assertEquals(1234L, habit.createdAt)
        assertEquals(0L, habit.id)
        assertNull(habit.deletedOn)
    }

    @Test
    fun category_isRequired_andTheHabitTakesItsColour() {
        assertFalse(complete.copy(category = null).isComplete)
        val habit = complete.toHabit(today, 0)
        assertEquals(4L, habit.categoryId)
        // Its own colour is its category's: the one it shows if it ever has no category.
        assertEquals("sky", habit.colorKey)
        val fitness = Category(id = 7, name = "Fitness", colorKey = "coral", iconKey = "dumbbell")
        val moved = complete.copy(category = fitness).toHabit(today, 0)
        assertEquals(7L, moved.categoryId)
        assertEquals("coral", moved.colorKey)
    }

    @Test
    fun toHabit_capitalisesTheNameAsTheFieldDisplaysIt() {
        // The name field capitalises on screen only, so raw typing reaches the draft lowercase.
        val habit = complete.copy(name = " go for a 5km run ").toHabit(today, 0)
        assertEquals("Go For A 5km Run", habit.name)
    }

    @Test
    fun toHabit_startDateLeftInThePastMovesUpToToday() {
        // Form opened yesterday with "today" picked, Create pressed after midnight.
        val habit = complete.copy(startDate = today.minusDays(1)).toHabit(today, 0)
        assertEquals(today, habit.startDate)
    }

    @Test
    fun toHabit_refusesAnIncompleteDraft() {
        assertThrows(IllegalArgumentException::class.java) {
            complete.copy(iconKey = null).toHabit(today, 0)
        }
    }

    @Test
    fun startDate_defaultsToTomorrow_andAllowsTodayButNotThePast() {
        assertEquals(LocalDate.of(2026, 10, 4), defaultStartDate(today))
        assertTrue(isSelectableStartDate(today, today))
        assertTrue(isSelectableStartDate(today.plusYears(1), today))
        assertFalse(isSelectableStartDate(today.minusDays(1), today))
    }

    @Test
    fun startDate_untouchedFollowsTomorrowAcrossMidnight_pickedStaysPut() {
        // Form opened on the 3rd; the user leaves Start From alone and creates after midnight.
        assertEquals(LocalDate.of(2026, 10, 4), startDateFor(null, today))
        assertEquals(LocalDate.of(2026, 10, 5), startDateFor(null, today.plusDays(1)))
        // A date the user picked is theirs, whatever the clock does.
        val picked = LocalDate.of(2026, 10, 9).toEpochDay()
        assertEquals(LocalDate.of(2026, 10, 9), startDateFor(picked, today.plusDays(1)))
    }

    @Test
    fun startDate_defaultCrossesMonthAndYearEnds() {
        assertEquals(LocalDate.of(2026, 11, 1), defaultStartDate(LocalDate.of(2026, 10, 31)))
        assertEquals(LocalDate.of(2027, 1, 1), defaultStartDate(LocalDate.of(2026, 12, 31)))
    }

    @Test
    fun datePickerMillis_roundTripTheSameDayInAnyPhoneZone() {
        val original = TimeZone.getDefault()
        try {
            listOf("Asia/Kolkata", "America/Los_Angeles", "Pacific/Kiritimati", "Pacific/Pago_Pago")
                .forEach { zone ->
                    TimeZone.setDefault(TimeZone.getTimeZone(zone))
                    listOf(today, LocalDate.of(2028, 2, 29), LocalDate.of(2026, 12, 31)).forEach {
                        assertEquals("$it in $zone", it, datePickerMillisToLocalDate(it.toDatePickerMillis()))
                    }
                }
        } finally {
            TimeZone.setDefault(original)
        }
    }

    @Test
    fun longDate_spellsOutTheDay() {
        assertEquals("Sunday, 04 October 2026", formatLongDate(today.plusDays(1), Locale.ENGLISH))
    }
}
