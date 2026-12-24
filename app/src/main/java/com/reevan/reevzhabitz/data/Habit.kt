package com.reevan.reevzhabitz.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * A habit. It is due from [startDate] on, by its [schedule]: each of its [days] of the week —
 * every day unless chosen otherwise under Advanced options — or, if it has [monthDays], those
 * days of the month instead. The schedule can change in Edit Habit; the days before a change keep
 * the schedule they had ([pastSchedules]), so its statistics never shift.
 *
 * [deletedOn] is the soft-delete marker: a habit removed with "keep stats" stays here, with its
 * completions, so Statistics can still show it. Removing without keeping stats deletes the row
 * instead, and its completions go with it (see [Completion]).
 */
@Entity(tableName = "habits", indices = [Index(value = ["uuid"], unique = true)])
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    /**
     * Key into the habit colour palette. A key, not ARGB, so each theme can pick a variant. A habit
     * is shown in its category's colour ([shownColorKey]); this is the colour it is shown in
     * without one — its category's when it was created (or when its category was deleted), or the
     * colour it was given before habits took their category's.
     */
    val colorKey: String,
    /** Key into the habit icon set. Never a resource id — those change between builds. */
    val iconKey: String,
    /** First day the habit shows on Home. */
    val startDate: LocalDate,
    /** Epoch millis. Orders "newest" / "oldest" and breaks ties between same-day habits. */
    val createdAt: Long,
    /** Day the habit was removed with its stats kept; null while the habit is active. */
    val deletedOn: LocalDate? = null,
    /**
     * The days of the week it is due on now; never empty. Ignored while it has [monthDays]
     * (every day, then). Stored as a mask (see [Weekdays]); the default "127" is every day, which
     * v1 habits got when the column was added.
     */
    @ColumnInfo(defaultValue = "127")
    val days: Set<DayOfWeek> = Weekdays.EveryDay,
    /**
     * Its place on Home, set in Habit Order: lower comes first. A new habit goes above every other
     * ([HabitDao.insertOnTop]); Habit Order's Save renumbers them 0, 1, 2… Only Home's order reads
     * it. Habits from before v3 were numbered in the order Home showed them then.
     */
    @ColumnInfo(defaultValue = "0")
    val homePosition: Int = 0,
    /**
     * Its minimal version: the least that still counts on a busy day, e.g. "2 pages" for "Read 10
     * pages". Home's long-press "Minimal completion" ticks a day off in it (see [Completion]).
     * Required for new habits; habits from before v4 have "" until it is added in Edit Habit, and
     * can't be done minimally until then.
     */
    @ColumnInfo(defaultValue = "")
    val minimalDescription: String = "",
    /**
     * The [Category] it is in, or null for none. Changed from either side: Edit Habit's Category
     * field, or a category's own page. A removed habit keeps its category, so that category's
     * statistics still count its history. Habits from before v5 have none.
     */
    val categoryId: Long? = null,
    /**
     * Its id on every device and in the cloud (v6), for cloud sync. Habits from before v6 were
     * given one by [MIGRATION_5_6].
     */
    @ColumnInfo(defaultValue = "")
    val uuid: String = newUuid(),
    /**
     * How many changes to it the cloud hasn't had yet; 0 once synced. A count rather than a flag,
     * so a change made while a sync is sending the row isn't marked synced with it. Every write
     * from the app's screens adds one (see [HabitDao]); changes pulled from the cloud don't.
     */
    @ColumnInfo(defaultValue = "0")
    val dirty: Int = 0,
    /**
     * The days of the month it is due on now, 1 to 31 (v7); empty — every habit from before v7 —
     * means it goes by its weekdays, [days]. Stored as a mask (see [MonthDays]).
     */
    @ColumnInfo(defaultValue = "0")
    val monthDays: Set<Int> = emptySet(),
    /**
     * The schedules it had before its current one, oldest first, each with the last day it was in
     * force (v7): Statistics shows every day by the schedule it had then. Empty while its
     * schedule has never changed. Stored as text (see [PastSchedule.encode]).
     */
    @ColumnInfo(defaultValue = "")
    val pastSchedules: List<PastSchedule> = emptyList(),
)
