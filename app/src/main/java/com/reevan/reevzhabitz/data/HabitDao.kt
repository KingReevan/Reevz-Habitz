package com.reevan.reevzhabitz.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.YearMonth

/**
 * Queries for specific screens are added in the phase that builds that screen.
 *
 * Cloud sync: every write a screen makes here counts one more change for the cloud (`dirty`), and
 * a habit deleted for good is remembered in `erased_rows` until the cloud has heard. Use these
 * methods, not [insert] / [updateRow], for anything a screen does.
 */
@Dao
interface HabitDao {

    /** Stores [habit] exactly as given, `dirty` included. For tests and the cloud sync's own writes. */
    @Insert
    suspend fun insert(habit: Habit): Long

    /** Add Habit's insert: the new habit goes above every other on Home. */
    @Transaction
    suspend fun insertOnTop(habit: Habit): Long =
        insert(habit.copy(homePosition = (topHomePosition() ?: 1) - 1, dirty = 1))

    /** The first place on Home among active habits; null with none. */
    @Query("SELECT MIN(homePosition) FROM habits WHERE deletedOn IS NULL")
    suspend fun topHomePosition(): Int?

    @Query(
        "UPDATE habits SET homePosition = :position, dirty = dirty + 1 " +
            "WHERE id = :id AND homePosition != :position",
    )
    suspend fun setHomePosition(id: Long, position: Int)

    /**
     * Habit Order's Save: [ids], top first, become places 0, 1, 2… on Home. Only the place
     * changes — never name, schedule or history.
     */
    @Transaction
    suspend fun setHomeOrder(ids: List<Long>) {
        ids.forEachIndexed { position, id -> setHomePosition(id, position) }
    }

    /**
     * Edit Habit's save: rewrites only what Edit can change — name, description, minimal version,
     * category, colour and icon — in place (SQL UPDATE), so the habit keeps its id, schedule,
     * place and every completion keyed to it: editing a habit never touches its statistics. Only
     * those fields, so a change pulled from the cloud while the editor was open (its place on
     * Home, or its removal on another device) is never undone by the save.
     *
     * Never change this to an insert with OnConflictStrategy.REPLACE: SQLite implements REPLACE as
     * delete-then-insert, and the delete would cascade and wipe the habit's whole history.
     */
    suspend fun update(habit: Habit) = updateDetails(
        id = habit.id,
        name = habit.name,
        description = habit.description,
        minimalDescription = habit.minimalDescription,
        categoryId = habit.categoryId,
        colorKey = habit.colorKey,
        iconKey = habit.iconKey,
    )

    @Query(
        "UPDATE habits SET name = :name, description = :description, " +
            "minimalDescription = :minimalDescription, categoryId = :categoryId, " +
            "colorKey = :colorKey, iconKey = :iconKey, dirty = dirty + 1 WHERE id = :id",
    )
    suspend fun updateDetails(
        id: Long,
        name: String,
        description: String,
        minimalDescription: String,
        categoryId: Long?,
        colorKey: String,
        iconKey: String,
    )

    /**
     * Edit Habit's Save when the days it is due on changed too: [update], then [changeSchedule],
     * in one transaction.
     */
    @Transaction
    suspend fun updateWithSchedule(habit: Habit, schedule: Schedule, today: LocalDate) {
        update(habit)
        changeSchedule(habit.id, schedule, today)
    }

    /**
     * Changes the days habit [id] is due on to [schedule], from [today] — or from tomorrow if it
     * is already ticked today, so that tick still counts. Every day before keeps the schedule it
     * had ([HabitSchedule.changedTo]), so its past statistics stay exactly as they were. Nothing
     * happens if [schedule] is what it has now.
     */
    @Transaction
    suspend fun changeSchedule(id: Long, schedule: Schedule, today: LocalDate) {
        val habit = getById(id) ?: return
        if (habit.schedule == schedule) return
        val from = HabitSchedule.changeStarts(today, tickedToday = isDoneOn(id, today))
        val changed = habit.withSchedule(habit.habitSchedule.changedTo(schedule, from, habit.startDate))
        setSchedule(id, changed.days, changed.monthDays, changed.pastSchedules)
    }

    @Query("SELECT EXISTS (SELECT 1 FROM completions WHERE habitId = :id AND date = :date)")
    suspend fun isDoneOn(id: Long, date: LocalDate): Boolean

    @Query(
        "UPDATE habits SET days = :days, monthDays = :monthDays, pastSchedules = :pastSchedules, " +
            "dirty = dirty + 1 WHERE id = :id",
    )
    suspend fun setSchedule(
        id: Long,
        days: Set<DayOfWeek>,
        monthDays: Set<Int>,
        pastSchedules: List<PastSchedule>,
    )

    /**
     * Rewrites the whole row in place, exactly as given (`dirty` included). For tests and the
     * cloud sync's own writes; a screen's edit is [update]. Never REPLACE (see [update]).
     */
    @Update
    suspend fun updateRow(habit: Habit)

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getById(id: Long): Habit?

    /**
     * Home's list: every active habit that has started by [date] and is due that day by the
     * schedule it has then ([isDueOn]: its weekdays or days of the month, or an earlier schedule
     * still in force that day), each with whether it was done that day (and whether minimally),
     * and how many minimal completions it has had in [date]'s month. Room re-emits whenever
     * `habits` or `completions` changes, so ticking updates Home at once.
     */
    fun observeDueOn(date: LocalDate): Flow<List<HabitOnDay>> {
        val month = YearMonth.from(date)
        return observeStartedOn(
            date = date,
            monthStart = month.atDay(1),
            monthEnd = month.atEndOfMonth(),
        ).map { habits -> habits.filter { it.habit.isDueOn(date) } }
    }

    /**
     * [observeDueOn] before the schedule is applied: every active habit started by [date], with
     * its month as [monthStart]..[monthEnd].
     */
    @Query(
        """
        SELECT habits.*,
            EXISTS (
                SELECT 1 FROM completions
                WHERE completions.habitId = habits.id AND completions.date = :date
            ) AS done,
            EXISTS (
                SELECT 1 FROM completions
                WHERE completions.habitId = habits.id AND completions.date = :date
                    AND completions.minimal = 1
            ) AS minimal,
            (
                SELECT COUNT(*) FROM completions
                WHERE completions.habitId = habits.id AND completions.minimal = 1
                    AND completions.date BETWEEN :monthStart AND :monthEnd
            ) AS minimalUsed
        FROM habits
        WHERE deletedOn IS NULL AND startDate <= :date
        """,
    )
    fun observeStartedOn(
        date: LocalDate,
        monthStart: LocalDate,
        monthEnd: LocalDate,
    ): Flow<List<HabitOnDay>>

    /** Habits not removed, including ones whose start date is still in the future. */
    @Query("SELECT * FROM habits WHERE deletedOn IS NULL")
    fun observeActive(): Flow<List<Habit>>

    @Query("SELECT * FROM habits WHERE id = :id")
    fun observeById(id: Long): Flow<Habit?>

    /** Every habit in the category, removed ones (with their stats kept) included. */
    @Query("SELECT * FROM habits WHERE categoryId = :categoryId")
    fun observeInCategory(categoryId: Long): Flow<List<Habit>>

    /** Removed habits whose stats were kept — Statistics' "Deleted" section. */
    @Query("SELECT * FROM habits WHERE deletedOn IS NOT NULL")
    fun observeDeleted(): Flow<List<Habit>>

    /** How many removed habits still have their stats kept. */
    @Query("SELECT COUNT(*) FROM habits WHERE deletedOn IS NOT NULL")
    fun observeDeletedCount(): Flow<Int>

    /**
     * Removes habits that have started by [on] but keeps them, and their completions, for
     * Statistics.
     */
    @Query(
        "UPDATE habits SET deletedOn = :on, dirty = dirty + 1 " +
            "WHERE id IN (:ids) AND deletedOn IS NULL AND startDate <= :on",
    )
    suspend fun softDeleteStarted(ids: List<Long>, on: LocalDate)

    /** Deletes those of [ids] that haven't started by [on] — they have no history to keep. */
    @Transaction
    suspend fun hardDeleteNotStarted(ids: List<Long>, on: LocalDate) {
        rememberErasedNotStarted(ids, on)
        deleteNotStarted(ids, on)
    }

    @Query(
        "INSERT OR IGNORE INTO erased_rows (uuid, kind) " +
            "SELECT uuid, 'habit' FROM habits WHERE id IN (:ids) AND startDate > :on",
    )
    suspend fun rememberErasedNotStarted(ids: List<Long>, on: LocalDate)

    @Query("DELETE FROM habits WHERE id IN (:ids) AND startDate > :on")
    suspend fun deleteNotStarted(ids: List<Long>, on: LocalDate)

    /** Deletes habits for good. Their completions go with them (ON DELETE CASCADE). */
    @Transaction
    suspend fun hardDelete(ids: List<Long>) {
        rememberErased(ids)
        deleteRows(ids)
    }

    @Query("INSERT OR IGNORE INTO erased_rows (uuid, kind) SELECT uuid, 'habit' FROM habits WHERE id IN (:ids)")
    suspend fun rememberErased(ids: List<Long>)

    @Query("DELETE FROM habits WHERE id IN (:ids)")
    suspend fun deleteRows(ids: List<Long>)

    /**
     * Remove Habit's single entry point. With [keepStats] the habits are only marked removed as of
     * [today], so Statistics still shows them; without it they and their whole history are
     * deleted.
     *
     * A habit that hasn't started yet is deleted either way: it can't have been ticked, so there
     * is no history to keep, and Statistics never lists a habit that didn't start. Keeping it
     * would only leave a phantom "deleted habit with stats" for Settings to count.
     */
    @Transaction
    suspend fun remove(ids: List<Long>, keepStats: Boolean, today: LocalDate) {
        if (keepStats) {
            softDeleteStarted(ids, today)
            hardDeleteNotStarted(ids, today)
        } else {
            hardDelete(ids)
        }
    }

    /**
     * Settings' "Clear deleted stats": permanently deletes every removed habit and, by cascade,
     * all of its completions. Active habits are untouched. Returns how many habits were deleted.
     */
    @Transaction
    suspend fun purgeDeleted(): Int {
        rememberErasedRemoved()
        return deleteRemoved()
    }

    @Query(
        "INSERT OR IGNORE INTO erased_rows (uuid, kind) " +
            "SELECT uuid, 'habit' FROM habits WHERE deletedOn IS NOT NULL",
    )
    suspend fun rememberErasedRemoved()

    @Query("DELETE FROM habits WHERE deletedOn IS NOT NULL")
    suspend fun deleteRemoved(): Int
}
