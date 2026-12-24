package com.reevan.reevzhabitz.ui.categories

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.reevan.reevzhabitz.data.AppSettingsDao
import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.data.CategoryDao
import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.data.HabitDao
import com.reevan.reevzhabitz.data.HabitDatabase
import com.reevan.reevzhabitz.ui.common.SubmissionTracker
import com.reevan.reevzhabitz.ui.common.activeHabitsInListOrder
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A category on the Categories list, with how many active habits are in it. */
data class CategoryListItem(val category: Category, val habitCount: Int)

/** A category as stored, with the ids of its active habits: a page's baseline for "changed". */
data class StoredCategory(val category: Category, val habitIds: Set<Long>)

/**
 * Categories' list, and creating, saving and deleting them. Holds no form state: the form lives in
 * the screen (see AddHabitViewModel for why).
 */
class CategoriesViewModel(
    private val categoryDao: CategoryDao,
    habitDao: HabitDao,
    settingsDao: AppSettingsDao,
) : ViewModel() {

    /** Every category, A to Z. Null until loaded. */
    val categories: StateFlow<List<Category>?> =
        categoryDao.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** Every active habit, not started ones included, in the lists' sort. Null until loaded. */
    val habits: StateFlow<List<Habit>?> =
        activeHabitsInListOrder(habitDao, settingsDao)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** The Categories list. Null until loaded. */
    val list: StateFlow<List<CategoryListItem>?> =
        combine(categoryDao.observeAll(), habitDao.observeActive()) { categories, habits ->
            val counts = habits.groupingBy { it.categoryId }.eachCount()
            categories.map { CategoryListItem(it, counts[it.id] ?: 0) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** The category as stored now, or null if it has gone. */
    suspend fun load(id: Long): StoredCategory? =
        categoryDao.getById(id)?.let { StoredCategory(it, categoryDao.activeHabitIds(id).toSet()) }

    /** Create's, Save's and Delete's submissions; each screen leaves once its own is done. */
    val submissions = SubmissionTracker()

    fun create(token: String, draft: CategoryDraft) {
        val category = draft.toCategory()
        viewModelScope.launch {
            categoryDao.create(category, draft.habitIds.toList())
            submissions.complete(token)
        }
    }

    /** Saves [draft] over category [id], whose active habits were [originalHabits]. */
    fun save(token: String, id: Long, draft: CategoryDraft, originalHabits: Set<Long>) {
        val category = draft.toCategory(id)
        viewModelScope.launch {
            categoryDao.save(category, draft.habitIds.toList(), draft.movesOut(originalHabits))
            submissions.complete(token)
        }
    }

    /** Deletes category [id] — if it is still empty (CategoryDao.delete). */
    fun delete(token: String, id: Long) {
        viewModelScope.launch {
            categoryDao.delete(id)
            submissions.complete(token)
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application =
                    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                val db = HabitDatabase.getInstance(application)
                CategoriesViewModel(
                    categoryDao = db.categoryDao(),
                    habitDao = db.habitDao(),
                    settingsDao = db.appSettingsDao(),
                )
            }
        }
    }
}
