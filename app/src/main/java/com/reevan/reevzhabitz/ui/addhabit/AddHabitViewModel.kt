package com.reevan.reevzhabitz.ui.addhabit

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.data.CategoryDao
import com.reevan.reevzhabitz.data.HabitDao
import com.reevan.reevzhabitz.data.HabitDatabase
import com.reevan.reevzhabitz.ui.common.SubmissionTracker
import com.reevan.reevzhabitz.ui.habitform.HabitDraft
import com.reevan.reevzhabitz.util.TodayClock
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Saves a new habit. Holds no form state: ViewModels here are activity-scoped, so form state kept
 * in one would reappear the next time Add Habit opens. The form lives in the screen instead, saved
 * with it, and is gone once the screen closes.
 */
class AddHabitViewModel(
    private val habitDao: HabitDao,
    categoryDao: CategoryDao,
    private val today: StateFlow<LocalDate>,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    /** The Category field's choices, A to Z. */
    val categories: StateFlow<List<Category>> =
        categoryDao.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    /** Create's submissions; the screen watches it to leave once its habit is saved. */
    val submissions = SubmissionTracker()

    fun create(token: String, draft: HabitDraft) {
        val habit = draft.toHabit(today = today.value, createdAt = now())
        viewModelScope.launch {
            habitDao.insertOnTop(habit)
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
                AddHabitViewModel(
                    habitDao = db.habitDao(),
                    categoryDao = db.categoryDao(),
                    today = TodayClock.instance.today,
                )
            }
        }
    }
}
