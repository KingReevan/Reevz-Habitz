package com.reevan.reevzhabitz.data

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Which days a habit is due on: some days of the week ([Weekly]) or some days of the month
 * ([Monthly]) — one or the other, by the owner's choice (2026-12-23). Picked in Add Habit's
 * Advanced options and changeable in Edit Habit's; a change counts from then on, and the days
 * before keep the schedule they had (see [HabitSchedule]).
 */
sealed interface Schedule {
    /** Whether a habit on this schedule is due on [day]. */
    fun isDue(day: LocalDate): Boolean

    /** At least one day chosen: a habit needs one. */
    val isValid: Boolean

    /** Due on these days of the week, every week. */
    data class Weekly(val days: Set<DayOfWeek>) : Schedule {
        override fun isDue(day: LocalDate) = day.dayOfWeek in days
        override val isValid get() = days.isNotEmpty()
    }

    /**
     * Due on these days of the month, 1 to 31. A month without one of them (the 31st in April)
     * skips it: the habit isn't due on any other day instead (the owner's choice).
     */
    data class Monthly(val days: Set<Int>) : Schedule {
        override fun isDue(day: LocalDate) = day.dayOfMonth in days
        override val isValid get() = days.isNotEmpty()
    }

    companion object {
        /** The default: every day of the week. */
        val EveryDay: Schedule = Weekly(Weekdays.EveryDay)
    }
}

/**
 * The days of the month a [Schedule.Monthly] habit is due on, stored in `habits.monthDays` as a
 * mask: the 1st is bit 0 (1) … the 31st bit 30. 0 means none — the habit goes by its weekdays.
 */
object MonthDays {
    val All: IntRange = 1..31

    fun bit(day: Int): Int = 1 shl (day - 1)

    fun toMask(days: Set<Int>): Int = days.filter { it in All }.fold(0) { mask, day -> mask or bit(day) }

    fun fromMask(mask: Int): Set<Int> = All.filter { mask and bit(it) != 0 }.toSet()
}

/** A schedule a habit had before its current one, in force up to and including [until]. */
data class PastSchedule(val until: LocalDate, val schedule: Schedule) {
    companion object {
        /**
         * [past] as stored in `habits.pastSchedules` and in the cloud's `past_schedules`, oldest
         * first: `until:kind+days` joined by `;` — `w` and the ISO weekday numbers (1 = Monday),
         * or `m` and the days of the month — e.g. `2026-12-22:w1234567;2027-02-01:m1,15`. Empty
         * for a habit whose schedule never changed.
         */
        fun encode(past: List<PastSchedule>): String = past.joinToString(";") { (until, schedule) ->
            val days = when (schedule) {
                is Schedule.Weekly -> "w" + schedule.days.map { it.value }.sorted().joinToString("")
                is Schedule.Monthly -> "m" + schedule.days.sorted().joinToString(",")
            }
            "$until:$days"
        }

        /**
         * Reads [encode]'s form back. Lenient: an entry that doesn't parse, or has no days, is
         * skipped rather than failing the habit — a statistic is better slightly off than gone.
         */
        fun decode(text: String): List<PastSchedule> = text.split(';').mapNotNull { entry ->
            val (date, days) = entry.trim().split(':', limit = 2).takeIf { it.size == 2 }
                ?: return@mapNotNull null
            val until = runCatching { LocalDate.parse(date) }.getOrNull() ?: return@mapNotNull null
            val schedule = when (days.firstOrNull()) {
                'w' -> Schedule.Weekly(
                    days.drop(1).mapNotNull { it.digitToIntOrNull()?.takeIf { d -> d in 1..7 } }
                        .map(DayOfWeek::of).toSet(),
                )
                'm' -> Schedule.Monthly(
                    days.drop(1).split(',').mapNotNull { it.toIntOrNull()?.takeIf { d -> d in MonthDays.All } }
                        .toSet(),
                )
                else -> null
            }
            schedule?.takeIf { it.isValid }?.let { PastSchedule(until, it) }
        }.sortedBy { it.until }
    }
}

/**
 * A habit's schedules over time: [past] ones, oldest first, each in force up to its
 * [PastSchedule.until], then [current] from the day after the last of them (from the start, if
 * none). Pure, so the rules can be tested exhaustively.
 */
data class HabitSchedule(
    val current: Schedule,
    val past: List<PastSchedule> = emptyList(),
) {
    /** The schedule in force on [day]. */
    fun on(day: LocalDate): Schedule = past.firstOrNull { !day.isAfter(it.until) }?.schedule ?: current

    /** Whether the habit is due on [day], by the schedule it had then. */
    fun isDue(day: LocalDate): Boolean = on(day).isDue(day)

    /**
     * The schedules after changing to [next] from day [from] on, for a habit starting on
     * [startDate]. Every day before [from] keeps the schedule it had, so a habit's past
     * statistics never shift. A habit that hasn't started by then has no past to keep: [next] is
     * simply its schedule from the start. Changing back the same day leaves no trace, and
     * neighbouring schedules that are the same merge into one.
     */
    fun changedTo(next: Schedule, from: LocalDate, startDate: LocalDate): HabitSchedule {
        if (!startDate.isBefore(from)) return HabitSchedule(next)
        val lastKept = from.minusDays(1)
        val kept = ArrayList<PastSchedule>()
        var begins: LocalDate? = null // null: from the start
        for ((until, schedule) in past.map { it.until to it.schedule } + (null to current)) {
            if (begins != null && begins.isAfter(lastKept)) break
            val end = if (until == null || until.isAfter(lastKept)) lastKept else until
            if (kept.lastOrNull()?.schedule == schedule) kept[kept.lastIndex] = PastSchedule(end, schedule)
            else kept += PastSchedule(end, schedule)
            if (end == lastKept) break
            begins = until?.plusDays(1)
        }
        if (kept.lastOrNull()?.schedule == next) kept.removeAt(kept.lastIndex)
        return HabitSchedule(next, kept)
    }

    companion object {
        val EveryDay = HabitSchedule(Schedule.EveryDay)

        /**
         * The day a schedule change made on [today] takes effect: today — so a habit taken off
         * today leaves Home at once and today can't count as missed — or, if it is already ticked
         * today, tomorrow, so that tick still counts (the owner's choice).
         */
        fun changeStarts(today: LocalDate, tickedToday: Boolean): LocalDate =
            if (tickedToday) today.plusDays(1) else today
    }
}

/** [Habit]'s schedule now: its month days if it has any, else its weekdays. */
val Habit.schedule: Schedule
    get() = if (monthDays.isEmpty()) Schedule.Weekly(days) else Schedule.Monthly(monthDays)

/** [Habit]'s schedules over time, its earlier ones included. */
val Habit.habitSchedule: HabitSchedule get() = HabitSchedule(schedule, pastSchedules)

/** Whether [Habit] is due on [day], by the schedule it had then. */
fun Habit.isDueOn(day: LocalDate): Boolean = habitSchedule.isDue(day)

/** [Habit] with [schedule]'s current and past schedules in its columns. */
fun Habit.withSchedule(schedule: HabitSchedule): Habit = when (val current = schedule.current) {
    is Schedule.Weekly -> copy(days = current.days, monthDays = emptySet(), pastSchedules = schedule.past)
    // Its weekdays don't count while it goes by days of the month; every day is a defined value.
    is Schedule.Monthly ->
        copy(days = Weekdays.EveryDay, monthDays = current.days, pastSchedules = schedule.past)
}
