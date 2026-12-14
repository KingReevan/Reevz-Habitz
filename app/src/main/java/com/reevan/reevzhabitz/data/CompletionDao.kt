package com.reevan.reevzhabitz.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth

@Dao
interface CompletionDao {

    /**
     * Ticking an already-ticked habit is a no-op, not an error: the tick already there — full or
     * minimal — stays as it is. Returns -1 when it was already ticked. A new tick goes up to the
     * cloud at the next sync (`dirty`), and an untick of the same day waiting to go up is dropped.
     */
    @Transaction
    suspend fun markDone(completion: Completion): Long {
        val inserted = insertIfNew(completion.copy(dirty = 1))
        if (inserted != -1L) forgetUntick(completion.habitId, completion.date)
        return inserted
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(completion: Completion): Long

    @Query("DELETE FROM erased_completions WHERE habitId = :habitId AND date = :date")
    suspend fun forgetUntick(habitId: Long, date: LocalDate)

    /**
     * Unticks a day, full or minimal. A minimal one goes back into that month's allowance. The
     * untick is remembered until the cloud has heard (`erased_completions`).
     */
    @Transaction
    suspend fun markNotDone(habitId: Long, date: LocalDate) {
        if (deleteTick(habitId, date) > 0) rememberUntick(ErasedCompletion(habitId, date))
    }

    @Query("DELETE FROM completions WHERE habitId = :habitId AND date = :date")
    suspend fun deleteTick(habitId: Long, date: LocalDate): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun rememberUntick(untick: ErasedCompletion)

    /**
     * Home's "Minimal completion": ticks [habitId] as done minimally on [date], if it has one of
     * its [MINIMAL_PER_MONTH] left in that month. Returns whether it ticked: not when none are
     * left, nor when the day is already ticked (that tick stays as it is).
     */
    @Transaction
    suspend fun markMinimal(habitId: Long, date: LocalDate): Boolean {
        val month = YearMonth.from(date)
        val used = countMinimal(habitId, month.atDay(1), month.atEndOfMonth())
        if (used >= MINIMAL_PER_MONTH) return false
        return markDone(Completion(habitId, date, minimal = true)) != -1L
    }

    /** How many of [habitId]'s days from [from] to [to], both included, were done minimally. */
    @Query(
        "SELECT COUNT(*) FROM completions " +
            "WHERE habitId = :habitId AND minimal = 1 AND date BETWEEN :from AND :to",
    )
    suspend fun countMinimal(habitId: Long, from: LocalDate, to: LocalDate): Int

    /** Every day [habitId] was done, fully or minimally. */
    @Query("SELECT date FROM completions WHERE habitId = :habitId")
    fun observeDatesFor(habitId: Long): Flow<List<LocalDate>>

    /** Every tick of [habitId], each saying whether it was minimal — its history, for Statistics. */
    @Query("SELECT * FROM completions WHERE habitId = :habitId")
    fun observeFor(habitId: Long): Flow<List<Completion>>

    /** Every tick of every habit in the category, removed habits included. */
    @Query(
        "SELECT completions.* FROM completions " +
            "INNER JOIN habits ON habits.id = completions.habitId " +
            "WHERE habits.categoryId = :categoryId",
    )
    fun observeForCategory(categoryId: Long): Flow<List<Completion>>
}
