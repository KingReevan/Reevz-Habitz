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
 * One habit's statistics: a thin collapsible strip with its numbers, then a month calendar with
 * every day as a circle — green done, a green ring done minimally, red missed, grey future (or
 * after deletion, or not one of its weekdays), and a yellow ring on today. Opens on the current
 * month, or the deletion month for a deleted habit; pages one month at a time with the year always
 * shown.
 */
@Composable
fun HabitStatisticsScreen(
    habitId: Long,
    onGone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StatisticsViewModel = viewModel(factory = StatisticsViewModel.Factory),
) {
    // Wrapped so "still loading" (null) is distinct from "loaded, and the habit is gone".
    val flow = remember(habitId) { viewModel.habitStats(habitId).map(::Loaded) }
    val loaded by flow.collectAsStateWithLifecycle(initialValue = null)
    val state = (loaded ?: return).value
    if (state == null) {
        // Cleared from Settings while open; nothing left to show.
        LaunchedEffect(Unit) { onGone() }
        return
    }
    val history = state.history
    val summary = history.summary

    StatsPage(
        name = state.habit.name,
        colorKey = state.habit.colorKey,
        iconKey = state.habit.iconKey,
        lines = listOf(
            StatLineItem("Days done", "${summary.done}/${summary.due}"),
            StatLineItem("Done minimally", days(summary.minimal)),
            StatLineItem("Current streak", days(summary.currentStreak)),
            StatLineItem("Longest streak", days(summary.longestStreak)),
        ),
        firstMonth = history.firstMonth,
        lastMonth = history.lastMonth,
        openingMonth = history.openingMonth,
        today = history.today,
        dayLook = { day -> habitDayLook(history.statusOn(day)) },
        modifier = modifier,
    )
}

/** A loaded value, so "still loading" (a null [Loaded]) is distinct from a loaded null. */
internal class Loaded<T>(val value: T)

@Composable
private fun habitDayLook(status: DayStatus): DayLook {
    val colors = HabitzTheme.colors
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    return when (status) {
        DayStatus.DONE -> DayLook(colors.done, readableOn(colors.done), "done")
        // Hollow: only its green ring is drawn.
        DayStatus.MINIMAL -> DayLook(
            fill = Color.Transparent,
            number = MaterialTheme.colorScheme.onSurface,
            label = "done minimally",
            ring = colors.done,
        )
        DayStatus.MISSED -> DayLook(colors.missed, readableOn(colors.missed), "missed")
        DayStatus.FUTURE -> DayLook(colors.future, grey, "upcoming")
        DayStatus.NOT_SCHEDULED -> DayLook(colors.future, grey, "not one of its days")
        DayStatus.AFTER_DELETION -> DayLook(colors.future, grey, "after deletion")
    }
}
