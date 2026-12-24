package com.reevan.reevzhabitz.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A group of habits, e.g. "Cardio" or "General Knowledge", shown like a habit card: a coloured
 * edge with a white icon and the name in that colour.
 *
 * Every habit is in exactly one category ([Habit.categoryId]) and **takes its colour**
 * ([shownColorKey]), so the colour tells the category; no two categories share a colour, and
 * names are unique, ignoring case (both checked by the Categories form, not the database). A
 * category may be empty, and only an empty one can be deleted. Habits from before this rule may
 * have none until their next edit, and removed habits may too.
 *
 * There is deliberately no foreign key from `habits.categoryId` to here. Adding one would make
 * Room rebuild the `habits` table in the migration, and `completions` cascades from `habits`, so a
 * rebuild puts the whole history at risk. Instead [CategoryDao.delete] clears its (removed)
 * habits' `categoryId` itself, and a `categoryId` that matches no category reads as "no category".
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

/**
 * The colour [this] habit is shown in, everywhere: its [category]'s (the one with its
 * [Habit.categoryId]), so changing a category's colour recolours its habits. With no category —
 * a removed habit whose category was deleted, or one from before every habit had one — its own
 * [Habit.colorKey], which is its category's colour from when it last had one.
 */
fun Habit.shownColorKey(category: Category?): String =
    category?.takeIf { it.id == categoryId }?.colorKey ?: colorKey

/** [shownColorKey], looking its category up in [categories] (by id). */
fun Habit.shownColorKey(categories: Map<Long, Category>): String =
    shownColorKey(categoryId?.let(categories::get))
