package com.reevan.reevzhabitz.ui.statistics

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.reevan.reevzhabitz.data.AppSettingsDao
import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.data.CategoryDao
import com.reevan.reevzhabitz.data.Completion
import com.reevan.reevzhabitz.data.CompletionDao
import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.data.HabitDao
import com.reevan.reevzhabitz.data.HabitDatabase
import com.reevan.reevzhabitz.data.HomeSort
import com.reevan.reevzhabitz.data.habitSchedule
import com.reevan.reevzhabitz.data.shownColorKey
import com.reevan.reevzhabitz.ui.common.sortedFor
import com.reevan.reevzhabitz.util.TodayClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class StatisticsListState(
    /** Habits that have started, in Home's sort. */
    val active: List<Habit>,
    /** Removed habits with stats kept that had started before removal, in Home's sort. */
    val deleted: List<Habit>,
    /** Categories with at least one habit that has history, A to Z. */
    val categories: List<CategoryStatsItem> = emptyList(),
    /** Whether any category exists at all, with history or not. */
    val hasCategories: Boolean = categories.isNotEmpty(),
    /** Every category by id, for the habits' colours. */
    val categoryById: Map<Long, Category> = emptyMap(),
) {
    /** The colour [habit] is shown in: its category's. */
    fun colorKeyOf(habit: Habit): String = habit.shownColorKey(categoryById)
}

/** A category on the Statistics list, with how many habits with history its stats cover. */
data class CategoryStatsItem(val category: Category, val habitCount: Int)

data class HabitStatsState(
    val habit: Habit,
    val history: HabitHistory,
    /** The colour it is shown in: its category's. */
    val colorKey: String = habit.colorKey,
)

data class CategoryStatsState(
    val category: Category,
    val history: CategoryHistory,
)

/** Whether [habit] has any history yet: it has started (before its removal, if removed). */
private fun hasHistory(habit: Habit, today: LocalDate): Boolean =
    !habit.startDate.isAfter(habit.deletedOn ?: today)

/** [habit]'s history from its [ticks], as of [today]. */
private fun historyOf(habit: Habit, ticks: List<Completion>, today: LocalDate): HabitHistory {
    val (minimalTicks, fullTicks) = ticks.partition { it.minimal }
    return HabitHistory(
        startDate = habit.startDate,
        createdOn = Instant.ofEpochMilli(habit.createdAt)
            .atZone(ZoneId.systemDefault())
            .toLocalDate(),
        deletedOn = habit.deletedOn,
        doneDays = fullTicks.map { it.date },
        today = today,
        schedule = habit.habitSchedule,
        minimalDays = minimalTicks.map { it.date },
    )
}

/**
 * Statistics' list and each habit's history. Holds no per-visit state — the month on show lives
 * in the screen — so one activity-scoped instance serves every habit.
 */
class StatisticsViewModel(
    private val habitDao: HabitDao,
    private val completionDao: CompletionDao,
    private val categoryDao: CategoryDao,
    settingsDao: AppSettingsDao,
    private val today: StateFlow<LocalDate>,
) : ViewModel() {

    /**
     * Habits not yet started are left out: they have nothing to show. So are deleted habits that
     * were removed before they ever started, and categories none of whose habits has started.
     */
    val list: StateFlow<StatisticsListState?> =
        combine(
            combine(habitDao.observeActive(), habitDao.observeDeleted(), ::Pair),
            categoryDao.observeAll(),
            settingsDao.observe().map { it?.homeSort ?: HomeSort.ALPHABETICAL },
            today,
        ) { (active, deleted), categories, sort, day ->
            val withHistory = (active + deleted).filter { hasHistory(it, day) }
            val counts = withHistory.groupingBy { it.categoryId }.eachCount()
            StatisticsListState(
                active = active.filter { hasHistory(it, day) }.sortedFor(sort),
                deleted = deleted.filter { hasHistory(it, day) }.sortedFor(sort),
                categories = categories.mapNotNull { category ->
                    counts[category.id]?.let { CategoryStatsItem(category, it) }
                },
                hasCategories = categories.isNotEmpty(),
                categoryById = categories.associateBy { it.id },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** One habit with its full history, updating live. Emits null if the habit is gone. */
    fun habitStats(habitId: Long): Flow<HabitStatsState?> =
        combine(
            habitDao.observeById(habitId),
            completionDao.observeFor(habitId),
            categoryDao.observeAll(),
            today,
        ) { habit, ticks, categories, day ->
            habit?.let {
                HabitStatsState(
                    habit = it,
                    history = historyOf(it, ticks, day),
                    colorKey = it.shownColorKey(categories.associateBy { category -> category.id }),
                )
            }
        }

    /**
     * One category with the history of every habit in it now (removed ones included), updating
     * live. Emits null if the category is gone.
     */
    fun categoryStats(categoryId: Long): Flow<CategoryStatsState?> =
        combine(
            categoryDao.observeById(categoryId),
            habitDao.observeInCategory(categoryId),
            completionDao.observeForCategory(categoryId),
            today,
        ) { category, habits, ticks, day ->
            category?.let {
                val ticksByHabit = ticks.groupBy { tick -> tick.habitId }
                val histories = habits
                    .filter { habit -> hasHistory(habit, day) }
                    .map { habit -> historyOf(habit, ticksByHabit[habit.id].orEmpty(), day) }
                CategoryStatsState(it, CategoryHistory(histories, day))
            }
        }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application =
                    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                val db = HabitDatabase.getInstance(application)
                StatisticsViewModel(
                    habitDao = db.habitDao(),
                    completionDao = db.completionDao(),
                    categoryDao = db.categoryDao(),
                    settingsDao = db.appSettingsDao(),
                    today = TodayClock.instance.today,
                )
            }
        }
    }
}
