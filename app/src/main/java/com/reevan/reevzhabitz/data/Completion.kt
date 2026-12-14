package com.reevan.reevzhabitz.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import java.time.LocalDate

/** How many minimal completions each habit gets per calendar month; the 1st brings a fresh set. */
const val MINIMAL_PER_MONTH = 4

/**
 * "This habit was done on this day." The absence of a row means not done.
 *
 * [minimal] marks a day done only in the habit's minimal version (Home's long-press "Minimal
 * completion"): it is crossed off on Home like any tick and keeps the streak going, but Statistics
 * doesn't count it as a full completion. Ticks from before v4 are all full.
 *
 * There is no daily reset: a new day simply has no rows yet, so every habit starts it unticked.
 * Rows cascade away with their habit when it is hard-deleted.
 */
@Entity(
    tableName = "completions",
    primaryKeys = ["habitId", "date"],
    foreignKeys = [
        ForeignKey(
            entity = Habit::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class Completion(
    val habitId: Long,
    val date: LocalDate,
    @ColumnInfo(defaultValue = "0")
    val minimal: Boolean = false,
    /** Changes the cloud hasn't had yet; see [Habit.dirty]. In the cloud it is keyed by its habit's uuid and date. */
    @ColumnInfo(defaultValue = "0")
    val dirty: Int = 0,
)
