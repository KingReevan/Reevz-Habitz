package com.reevan.reevzhabitz.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Categories and which habits are in them. Membership lives on the habit ([Habit.categoryId]);
 * every write here changes only that column of `habits`, never anything Statistics reads for a
 * habit.
 *
 * Cloud sync: every change counts one more for the cloud (`dirty`) on each row it really changes,
 * and a deleted category is remembered in `erased_rows` until the cloud has heard (see [HabitDao]).
 */
@Dao
interface CategoryDao {

    /** Every category, A to Z. */
    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE, id")
    fun observeAll(): Flow<List<Category>>

    @Query("SELECT * FROM categories WHERE id = :id")
    fun observeById(id: Long): Flow<Category?>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: Long): Category?

    /** The active habits in the category (not the removed ones, which keep it for Statistics). */
    @Query("SELECT id FROM habits WHERE categoryId = :id AND deletedOn IS NULL")
    suspend fun activeHabitIds(id: Long): List<Long>

    /** Stores [category] exactly as given, `dirty` included. For tests; screens use [create]. */
    @Insert
    suspend fun insert(category: Category): Long

    /** Its name, colour and icon, in place (SQL UPDATE); see [HabitDao.update] for why never REPLACE. */
    suspend fun update(category: Category) =
        updateDetails(category.id, category.name, category.colorKey, category.iconKey)

    @Query(
        "UPDATE categories SET name = :name, colorKey = :colorKey, iconKey = :iconKey, " +
            "dirty = dirty + 1 WHERE id = :id",
    )
    suspend fun updateDetails(id: Long, name: String, colorKey: String, iconKey: String)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteRow(id: Long)

    @Query("INSERT OR IGNORE INTO erased_rows (uuid, kind) SELECT uuid, 'category' FROM categories WHERE id = :id")
    suspend fun rememberErased(id: Long)

    /** Moves active [habitIds] into [categoryId], out of whichever category they were in. */
    @Query(
        "UPDATE habits SET categoryId = :categoryId, dirty = dirty + 1 " +
            "WHERE id IN (:habitIds) AND deletedOn IS NULL AND categoryId IS NOT :categoryId",
    )
    suspend fun moveIn(habitIds: List<Long>, categoryId: Long)

    /** Takes every active habit but [keep] out of [categoryId]. Removed habits stay in it. */
    @Query(
        "UPDATE habits SET categoryId = NULL, dirty = dirty + 1 " +
            "WHERE categoryId = :categoryId AND deletedOn IS NULL AND id NOT IN (:keep)",
    )
    suspend fun moveOutAllBut(categoryId: Long, keep: List<Long>)

    /** Takes every habit, removed ones too, out of [categoryId]. */
    @Query("UPDATE habits SET categoryId = NULL, dirty = dirty + 1 WHERE categoryId = :categoryId")
    suspend fun emptyOut(categoryId: Long)

    /** A new category holding [habitIds]. Returns its id. */
    @Transaction
    suspend fun create(category: Category, habitIds: List<Long>): Long {
        val id = insert(category.copy(dirty = 1))
        moveIn(habitIds, id)
        return id
    }

    /**
     * Stores [category]'s name, colour and icon, and makes [habitIds] its active habits: any of
     * them in another category move here; its active habits not among them leave it.
     */
    @Transaction
    suspend fun save(category: Category, habitIds: List<Long>) {
        update(category)
        moveOutAllBut(category.id, habitIds)
        moveIn(habitIds, category.id)
    }

    /** Deletes the category. Its habits stay, with no category; their history is untouched. */
    @Transaction
    suspend fun delete(id: Long) {
        emptyOut(id)
        rememberErased(id)
        deleteRow(id)
    }
}
