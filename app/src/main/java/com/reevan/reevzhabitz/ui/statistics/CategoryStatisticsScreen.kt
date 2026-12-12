package com.reevan.reevzhabitz.ui.statistics

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reevan.reevzhabitz.ui.theme.HabitzTheme
import com.reevan.reevzhabitz.ui.theme.readableOn
import kotlinx.coroutines.flow.map

/**
 * One category's statistics, laid out like a habit's: the strip with its habits' numbers added
 * up and its streaks of days with every habit done, then a month calendar where each day is green
 * when every habit due was done (a green ring if some only minimally), amber when some were, red
 * when none were, and grey when none was due. The rules live in [CategoryHistory].
 */
@Composable
fun CategoryStatisticsScreen(
    categoryId: Long,
    onGone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StatisticsViewModel = viewModel(factory = StatisticsViewModel.Factory),
) {
    val flow = remember(categoryId) { viewModel.categoryStats(categoryId).map(::Loaded) }
    val loaded by flow.collectAsStateWithLifecycle(initialValue = null)
    val state = (loaded ?: return).value
    if (state == null) {
        // Deleted while open; nothing left to show.
        LaunchedEffect(Unit) { onGone() }
        return
    }
    val history = state.history
    val summary = history.summary

    StatsPage(
        name = state.category.name,
        colorKey = state.category.colorKey,
        iconKey = state.category.iconKey,
        lines = listOf(
            StatLineItem("Habit-days done", "${summary.done}/${summary.due}"),
            StatLineItem("Habit-days done minimally", "${summary.minimal}"),
            StatLineItem("Current streak", days(summary.currentStreak)),
            StatLineItem("Longest streak", days(summary.longestStreak)),
        ),
        footnote = "A habit-day is one habit due on one day. Streaks count the days on which " +
            "every habit in it was done.",
        firstMonth = history.firstMonth,
        lastMonth = history.lastMonth,
        openingMonth = history.openingMonth,
        today = history.today,
        dayLook = { day -> categoryDayLook(history.dayOn(day)) },
        modifier = modifier,
    )
}

@Composable
private fun categoryDayLook(day: CategoryDay): DayLook {
    val colors = HabitzTheme.colors
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    return when (day.status) {
        CategoryDayStatus.ALL_DONE -> DayLook(colors.done, readableOn(colors.done), "all done")
        // Hollow, like a habit's minimal day: only its green ring is drawn.
        CategoryDayStatus.ALL_DONE_SOME_MINIMALLY -> DayLook(
            fill = Color.Transparent,
            number = MaterialTheme.colorScheme.onSurface,
            label = "all done, some minimally",
            ring = colors.done,
        )
        CategoryDayStatus.PARTLY_DONE ->
            DayLook(colors.partial, readableOn(colors.partial), "${day.done} of ${day.due} done")
        CategoryDayStatus.NONE_DONE ->
            DayLook(colors.missed, readableOn(colors.missed), "none of ${day.due} done")
        CategoryDayStatus.NOTHING_DUE -> DayLook(colors.future, grey, "nothing due")
        CategoryDayStatus.FUTURE -> DayLook(colors.future, grey, "upcoming")
    }
}
