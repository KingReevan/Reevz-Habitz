package com.reevan.reevzhabitz.data

import androidx.room.TypeConverter
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Dates are stored as epoch days: a plain calendar day with no time or zone, so "done on
 * 3 October" stays 3 October even if the phone later changes time zone.
 */
class Converters {

    @TypeConverter
    fun fromEpochDay(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun toEpochDay(date: LocalDate?): Long? = date?.toEpochDay()

    /** A habit's weekdays, stored as a mask (see [Weekdays]). */
    @TypeConverter
    fun fromWeekdayMask(mask: Int): Set<DayOfWeek> = Weekdays.fromMask(mask)

    @TypeConverter
    fun toWeekdayMask(days: Set<DayOfWeek>): Int = Weekdays.toMask(days)

    /** A habit's days of the month, stored as a mask (see [MonthDays]). */
    @TypeConverter
    fun fromMonthDayMask(mask: Int): Set<Int> = MonthDays.fromMask(mask)

    @TypeConverter
    fun toMonthDayMask(days: Set<Int>): Int = MonthDays.toMask(days)

    /** A habit's earlier schedules, stored as text (see [PastSchedule.encode]). */
    @TypeConverter
    fun fromPastSchedules(text: String): List<PastSchedule> = PastSchedule.decode(text)

    @TypeConverter
    fun toPastSchedules(past: List<PastSchedule>): String = PastSchedule.encode(past)
}
