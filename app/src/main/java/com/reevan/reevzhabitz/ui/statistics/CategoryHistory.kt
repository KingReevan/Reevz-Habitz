package com.reevan.reevzhabitz.ui.statistics

import java.time.LocalDate
import java.time.YearMonth

/** How a day's circle is drawn in a category's calendar. */
enum class CategoryDayStatus {
    /** Every habit due that day was done in full. Green. */
    ALL_DONE,

    /** Every habit due that day was done, at least one only minimally. A green ring. */
    ALL_DONE_SOME_MINIMALLY,

    /** Some of the habits due that day were done, not all. Amber. */
    PARTLY_DONE,

    /** None of the habits due that day was done. Red. */
    NONE_DONE,

    /** None of its habits was due: not one of their weekdays, or before any started. Grey. */
    NOTHING_DUE,

    /** Still to come. Grey. */
    FUTURE,
}

/** One day in a category: [done] (fully or minimally) of the [due] habits, and its colour. */
data class CategoryDay(val status: CategoryDayStatus, val done: Int, val due: Int)

/**
 * A category's history, built from its habits' own [HabitHistory]s — the habits in it now, with
 * their whole history, removed ones included (the owner's choice: a habit that moves takes its
 * past with it). Pure, so the rules can be tested exhaustively.
 *
 * - A habit counts in the category on the days it is due by its own rules, from its start date
 *   (unlike a habit's own calendar, days before it started aren't red here: they count for
 *   nothing). After a habit's removal it counts for nothing; its removal day only if ticked.
 * - The habit-days numbers ([StatsSummary.done] of [StatsSummary.due], [StatsSummary.minimal])
 *   are its habits' own numbers added up.
 * - The streaks count days on which every habit due was done (minimal completions count as
 *   done, as they do in a habit's streak). A day with nothing due neither adds to a streak nor
 *   breaks it. Today counts once everything due is done; until then it doesn't break the streak.
 */
class CategoryHistory(
    private val habits: List<HabitHistory>,
    val today: LocalDate,
) {
    fun dayOn(day: LocalDate): CategoryDay {
        var due = 0
        var done = 0
        var minimal = 0
        for (habit in habits) {
            if (day.isBefore(habit.startDate)) continue
            when (habit.statusOn(day)) {
                DayStatus.DONE -> {
                    due++
                    done++
                }
                DayStatus.MINIMAL -> {
                    due++
                    done++
                    minimal++
                }
                DayStatus.MISSED -> due++
                DayStatus.FUTURE, DayStatus.NOT_SCHEDULED, DayStatus.AFTER_DELETION -> Unit
            }
        }
        val status = when {
            day.isAfter(today) -> CategoryDayStatus.FUTURE
            due == 0 -> CategoryDayStatus.NOTHING_DUE
            done == due && minimal > 0 -> CategoryDayStatus.ALL_DONE_SOME_MINIMALLY
            done == due -> CategoryDayStatus.ALL_DONE
            done == 0 -> CategoryDayStatus.NONE_DONE
            else -> CategoryDayStatus.PARTLY_DONE
        }
        return CategoryDay(status, done, due)
    }

    val summary: StatsSummary by lazy { computeSummary() }

    private fun computeSummary(): StatsSummary {
        val first = habits.minOfOrNull { it.startDate }
        var run = 0
        var longest = 0
        var day = first ?: today
        while (first != null && !day.isAfter(today)) {
            val status = dayOn(day).status
            val allDone = status == CategoryDayStatus.ALL_DONE ||
                status == CategoryDayStatus.ALL_DONE_SOME_MINIMALLY
            when {
                allDone -> {
                    run++
                    if (run > longest) longest = run
                }
                // Nothing due, or today with something still to do: neither adds nor breaks.
                status == CategoryDayStatus.NOTHING_DUE || day == today -> Unit
                else -> run = 0
            }
            day = day.plusDays(1)
        }
        return StatsSummary(
            done = habits.sumOf { it.summary.done },
            due = habits.sumOf { it.summary.due },
            currentStreak = run,
            longestStreak = longest,
            minimal = habits.sumOf { it.summary.minimal },
        )
    }

    /** The earliest month the calendar pages back to: its earliest habit's first month. */
    val firstMonth: YearMonth = habits.minOfOrNull { it.firstMonth } ?: YearMonth.from(today)

    /** The latest: now, or the last removal month if every habit in it has been removed. */
    val lastMonth: YearMonth =
        (habits.maxOfOrNull { it.lastMonth } ?: YearMonth.from(today)).coerceAtLeast(firstMonth)

    /** The month the calendar opens on. */
    val openingMonth: YearMonth get() = lastMonth
}
