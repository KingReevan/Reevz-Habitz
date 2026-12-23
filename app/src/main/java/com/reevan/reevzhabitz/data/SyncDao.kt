package com.reevan.reevzhabitz.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.reevan.reevzhabitz.sync.CloudCategory
import com.reevan.reevzhabitz.sync.CloudCompletion
import com.reevan.reevzhabitz.sync.CloudHabit
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Cloud sync's side of the database (see sync/CloudSync): what is waiting to go up, marking it
 * sent, and applying what comes down. Nothing here counts as a change for the cloud: rows written
 * from a pull keep `dirty` as it was (0).
 */
@Dao
interface SyncDao {

    /** How many changes are waiting to go up — rows with `dirty` > 0 and deletions not yet sent. */
    @Query(
        "SELECT (SELECT COUNT(*) FROM categories WHERE dirty > 0) + " +
            "(SELECT COUNT(*) FROM habits WHERE dirty > 0) + " +
            "(SELECT COUNT(*) FROM completions WHERE dirty > 0) + " +
            "(SELECT COUNT(*) FROM erased_rows) + " +
            "(SELECT COUNT(*) FROM erased_completions)",
    )
    fun observeUnsynced(): Flow<Int>

    // ---- Up -----------------------------------------------------------------------------------

    @Query("SELECT * FROM categories WHERE dirty > 0")
    suspend fun unsyncedCategories(): List<Category>

    @Query(
        "SELECT habits.*, categories.uuid AS categoryUuid FROM habits " +
            "LEFT JOIN categories ON categories.id = habits.categoryId WHERE habits.dirty > 0",
    )
    suspend fun unsyncedHabits(): List<HabitToSync>

    @Query(
        "SELECT completions.*, habits.uuid AS habitUuid FROM completions " +
            "INNER JOIN habits ON habits.id = completions.habitId WHERE completions.dirty > 0",
    )
    suspend fun unsyncedCompletions(): List<CompletionToSync>

    @Query(
        "SELECT erased_completions.habitId AS habitId, habits.uuid AS habitUuid, " +
            "erased_completions.date AS date FROM erased_completions " +
            "INNER JOIN habits ON habits.id = erased_completions.habitId",
    )
    suspend fun unsyncedUnticks(): List<ErasedCompletionToSync>

    /** Habits or categories ([kind], see [ErasedRow]) deleted here that the cloud hasn't heard of. */
    @Query("SELECT uuid FROM erased_rows WHERE kind = :kind")
    suspend fun erased(kind: String): List<String>

    /** Category [id] is in the cloud as it was after [sent] changes: synced, unless it has changed since. */
    @Query("UPDATE categories SET dirty = 0 WHERE id = :id AND dirty = :sent")
    suspend fun markCategorySynced(id: Long, sent: Int)

    @Query("UPDATE habits SET dirty = 0 WHERE id = :id AND dirty = :sent")
    suspend fun markHabitSynced(id: Long, sent: Int)

    @Query("UPDATE completions SET dirty = 0 WHERE habitId = :habitId AND date = :date AND dirty = :sent")
    suspend fun markCompletionSynced(habitId: Long, date: LocalDate, sent: Int)

    @Query("DELETE FROM erased_completions WHERE habitId = :habitId AND date = :date")
    suspend fun forgetUntick(habitId: Long, date: LocalDate)

    @Query("DELETE FROM erased_rows WHERE uuid IN (:uuids)")
    suspend fun forgetErased(uuids: List<String>)

    /** On signing in, everything on this phone goes up to the account. */
    @Transaction
    suspend fun markAllUnsynced() {
        markCategoriesUnsynced()
        markHabitsUnsynced()
        markCompletionsUnsynced()
    }

    @Query("UPDATE categories SET dirty = dirty + 1")
    suspend fun markCategoriesUnsynced()

    @Query("UPDATE habits SET dirty = dirty + 1")
    suspend fun markHabitsUnsynced()

    @Query("UPDATE completions SET dirty = dirty + 1")
    suspend fun markCompletionsUnsynced()

    // ---- Down ---------------------------------------------------------------------------------

    @Query("SELECT * FROM categories WHERE uuid = :uuid")
    suspend fun categoryByUuid(uuid: String): Category?

    @Query("SELECT * FROM habits WHERE uuid = :uuid")
    suspend fun habitByUuid(uuid: String): Habit?

    /** Known here: on the phone, or deleted here (so nothing more about it is wanted). */
    @Query(
        "SELECT EXISTS (SELECT 1 FROM categories WHERE uuid = :uuid) " +
            "OR EXISTS (SELECT 1 FROM erased_rows WHERE uuid = :uuid)",
    )
    suspend fun knowsCategory(uuid: String): Boolean

    @Query(
        "SELECT EXISTS (SELECT 1 FROM habits WHERE uuid = :uuid) " +
            "OR EXISTS (SELECT 1 FROM erased_rows WHERE uuid = :uuid)",
    )
    suspend fun knowsHabit(uuid: String): Boolean

    @Query("SELECT EXISTS (SELECT 1 FROM erased_rows WHERE uuid = :uuid)")
    suspend fun isErased(uuid: String): Boolean

    @Query("SELECT * FROM completions WHERE habitId = :habitId AND date = :date")
    suspend fun completion(habitId: Long, date: LocalDate): Completion?

    @Query("SELECT EXISTS (SELECT 1 FROM erased_completions WHERE habitId = :habitId AND date = :date)")
    suspend fun isUnticked(habitId: Long, date: LocalDate): Boolean

    @Insert
    suspend fun insertCategory(category: Category): Long

    @Update
    suspend fun updateCategory(category: Category)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategory(id: Long)

    /** Its habits stay, in no category: the device that deleted it sends them so too. */
    @Query("UPDATE habits SET categoryId = NULL WHERE categoryId = :id")
    suspend fun clearCategory(id: Long)

    @Insert
    suspend fun insertHabit(habit: Habit): Long

    /** In place; never REPLACE (see [HabitDao.update]). */
    @Update
    suspend fun updateHabit(habit: Habit)

    /** Deletes a habit for good; its ticks go with it (cascade). */
    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun deleteHabit(id: Long)

    @Upsert
    suspend fun upsertCompletion(completion: Completion)

    @Query("DELETE FROM completions WHERE habitId = :habitId AND date = :date")
    suspend fun deleteCompletion(habitId: Long, date: LocalDate)

    /*
     * Applying what came down. A row with changes here that haven't gone up yet — or deleted here,
     * the cloud not told yet — is left as it is: that change goes up next and, being the latest,
     * wins. Writes happen only where something really changed.
     */

    @Transaction
    suspend fun applyCategories(rows: List<CloudCategory>) {
        for (remote in rows) {
            if (isErased(remote.id)) continue
            val local = categoryByUuid(remote.id)
            if (local != null && local.dirty > 0) continue
            when {
                remote.deleted -> if (local != null) {
                    clearCategory(local.id)
                    deleteCategory(local.id)
                }
                local == null -> insertCategory(
                    Category(name = remote.name, colorKey = remote.colorKey, iconKey = remote.iconKey, uuid = remote.id),
                )
                else -> {
                    val next = local.copy(name = remote.name, colorKey = remote.colorKey, iconKey = remote.iconKey)
                    if (next != local) updateCategory(next)
                }
            }
        }
    }

    /** A category this phone doesn't have (never had, or deleted) leaves the habit in none. */
    @Transaction
    suspend fun applyHabits(rows: List<CloudHabit>) {
        for (remote in rows) {
            if (isErased(remote.id)) continue
            val local = habitByUuid(remote.id)
            if (local != null && local.dirty > 0) continue
            if (remote.deleted) {
                if (local != null) deleteHabit(local.id)
                continue
            }
            val categoryId = remote.categoryId?.let { categoryByUuid(it)?.id }
            val base = local ?: Habit(
                name = remote.name,
                description = remote.description,
                colorKey = remote.colorKey,
                iconKey = remote.iconKey,
                startDate = remote.startDate,
                createdAt = remote.createdAt,
                uuid = remote.id,
            )
            val next = base.copy(
                name = remote.name,
                description = remote.description,
                minimalDescription = remote.minimalDescription,
                colorKey = remote.colorKey,
                iconKey = remote.iconKey,
                startDate = remote.startDate,
                createdAt = remote.createdAt,
                deletedOn = remote.deletedOn,
                days = Weekdays.fromMask(remote.days),
                monthDays = MonthDays.fromMask(remote.monthDays),
                pastSchedules = PastSchedule.decode(remote.pastSchedules),
                homePosition = remote.homePosition,
                categoryId = categoryId,
            )
            if (local == null) insertHabit(next) else if (next != local) updateHabit(next)
        }
    }

    /** A tick of a habit this phone doesn't have (deleted here) is dropped. */
    @Transaction
    suspend fun applyCompletions(rows: List<CloudCompletion>) {
        for (remote in rows) {
            val habit = habitByUuid(remote.habitId) ?: continue
            if (isUnticked(habit.id, remote.day)) continue
            val local = completion(habit.id, remote.day)
            if (local != null && local.dirty > 0) continue
            when {
                remote.deleted -> if (local != null) deleteCompletion(habit.id, remote.day)
                local == null || local.minimal != remote.minimal ->
                    upsertCompletion(Completion(habit.id, remote.day, minimal = remote.minimal))
            }
        }
    }
}
