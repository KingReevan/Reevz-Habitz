package com.reevan.reevzhabitz.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A group of habits, e.g. "Cardio" or "General Knowledge", shown like a habit card: a coloured
 * edge with a white icon and the name in that colour.
 *
 * A habit is in at most one category ([Habit.categoryId]) and may be in none; a category may be
 * empty. Names are unique, ignoring case (checked by the Categories form, not the database).
 *
 * There is deliberately no foreign key from `habits.categoryId` to here. Adding one would make
 * Room rebuild the `habits` table in the migration, and `completions` cascades from `habits`, so a
 * rebuild puts the whole history at risk. Instead [CategoryDao.delete] clears its habits'
 * `categoryId` itself, and a `categoryId` that matches no category reads as "no category".
 */
@Entity(tableName = "categories", indices = [Index(value = ["uuid"], unique = true)])
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Key into the habit colour palette, like [Habit.colorKey]. */
    val colorKey: String,
    /** Key into the habit icon set, like [Habit.iconKey]. */
    val iconKey: String,
    /** Its id on every device and in the cloud (v6); see [Habit.uuid]. */
    @ColumnInfo(defaultValue = "")
    val uuid: String = newUuid(),
    /** Changes the cloud hasn't had yet; see [Habit.dirty]. */
    @ColumnInfo(defaultValue = "0")
    val dirty: Int = 0,
)
