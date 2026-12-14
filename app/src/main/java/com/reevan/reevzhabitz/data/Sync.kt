package com.reevan.reevzhabitz.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.util.UUID

/*
 * What the phone keeps for cloud sync (v6), beside the habits themselves. See sync/CloudSync.
 */

/** A new sync id: a random UUID, the same on every device and in the cloud. */
fun newUuid(): String = UUID.randomUUID().toString()

/**
 * A habit or category deleted for good on this phone, which the cloud hasn't heard of yet. The
 * row itself is gone (and its ticks with it, for a habit), so no screen ever needs to skip it;
 * this only remembers its [uuid] until a sync has told the cloud, then it is forgotten too.
 * Kept while signed out as well, so signing in again can't bring a deleted habit back.
 */
@Entity(tableName = "erased_rows")
data class ErasedRow(
    @PrimaryKey val uuid: String,
    /** [KIND_HABIT] or [KIND_CATEGORY]. */
    val kind: String,
) {
    companion object {
        const val KIND_HABIT = "habit"
        const val KIND_CATEGORY = "category"
    }
}

/**
 * A day unticked on this phone, which the cloud hasn't heard of yet (see [ErasedRow]). Ticking
 * the day again forgets it; so does deleting the habit (cascade), whose own deletion then says
 * enough.
 */
@Entity(
    tableName = "erased_completions",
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
data class ErasedCompletion(
    val habitId: Long,
    val date: LocalDate,
)

/** A habit to send to the cloud, with its category's uuid (the cloud's reference to it). */
data class HabitToSync(
    @Embedded val habit: Habit,
    val categoryUuid: String?,
)

/** A tick to send to the cloud, with its habit's uuid (the cloud's key for it, with the date). */
data class CompletionToSync(
    @Embedded val completion: Completion,
    val habitUuid: String,
)

/** An untick to send to the cloud. */
data class ErasedCompletionToSync(
    val habitId: Long,
    val habitUuid: String,
    val date: LocalDate,
)
