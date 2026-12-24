package com.reevan.reevzhabitz.ui.statistics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.ui.categories.habitCount
import com.reevan.reevzhabitz.ui.common.HabitCard
import com.reevan.reevzhabitz.ui.common.HabitCardDivider
import com.reevan.reevzhabitz.ui.common.SameHeightCards
import com.reevan.reevzhabitz.ui.common.sameHeightCard
import com.reevan.reevzhabitz.ui.theme.HabitColors
import com.reevan.reevzhabitz.ui.theme.HabitIcons

/** The toggle's two sides. */
const val HABIT_STATS = "Habits"
const val CATEGORY_STATS = "Categories"

/**
 * Statistics: a Habits / Categories toggle at the top, then the cards for one or the other —
 * never both, so the list stays uncluttered. Every card is as tall as the tallest, so a one-line
 * description and a two-line one look alike.
 *
 * - Habits (the default): habits with descriptions, active ones first, then a separate Deleted
 *   section. Tapping one opens its calendar via [onOpen].
 * - Categories: each category with any history, and how many habits its stats cover. Tapping one
 *   opens its calendar via [onOpenCategory].
 *
 * Which side shows is [showCategories]; the toggle asks for the other through [onShowCategories].
 * The shell keeps it on the back stack, so it is still there coming back from a calendar, and
 * every visit from the Menu starts on Habits.
 */
@Composable
fun StatisticsListScreen(
    showCategories: Boolean,
    onShowCategories: (Boolean) -> Unit,
    onOpen: (habitId: Long) -> Unit,
    onOpenCategory: (categoryId: Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StatisticsViewModel = viewModel(factory = StatisticsViewModel.Factory),
) {
    val list by viewModel.list.collectAsStateWithLifecycle()
    val state = list ?: return

    Column(modifier.fillMaxSize()) {
        StatsToggle(showCategories = showCategories, onShowCategories = onShowCategories)
        HabitCardDivider()
        val content = Modifier.weight(1f).fillMaxWidth()
        // Keyed, so each side has its own scroll position and starts at the top.
        key(showCategories) {
            when {
                showCategories && state.categories.isEmpty() -> EmptyMessage(
                    text = if (state.hasCategories) {
                        "No category stats yet.\nA category appears here once one of its " +
                            "habits has started."
                    } else {
                        "No categories yet.\nMake them in Menu > Categories."
                    },
                    modifier = content,
                )
                showCategories -> SameHeightCards(content.verticalScroll(rememberScrollState())) {
                    state.categories.forEach { item ->
                        key(item.category.id) {
                            HabitCard(
                                name = item.category.name,
                                color = HabitColors.forKey(item.category.colorKey),
                                icon = HabitIcons.forKey(item.category.iconKey),
                                description = habitCount(item.habitCount),
                                onClick = { onOpenCategory(item.category.id) },
                                modifier = Modifier.sameHeightCard(),
                            )
                            HabitCardDivider()
                        }
                    }
                }
                state.active.isEmpty() && state.deleted.isEmpty() -> EmptyMessage(
                    text = "No stats yet.\nHabits appear here once they start.",
                    modifier = content,
                )
                else -> SameHeightCards(content.verticalScroll(rememberScrollState())) {
                    state.active.forEach { habit ->
                        key(habit.id) { StatsHabitCard(habit, state.colorKeyOf(habit), onOpen) }
                    }
                    if (state.deleted.isNotEmpty()) {
                        SectionHeading("Deleted")
                        state.deleted.forEach { habit ->
                            key(habit.id) { StatsHabitCard(habit, state.colorKeyOf(habit), onOpen) }
                        }
                    }
                }
            }
        }
    }
}

/** Habits | Categories, as one segmented button across the top. */
@Composable
private fun StatsToggle(showCategories: Boolean, onShowCategories: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        val sides = listOf(false to HABIT_STATS, true to CATEGORY_STATS)
        sides.forEachIndexed { index, (side, label) ->
            SegmentedButton(
                selected = showCategories == side,
                onClick = { if (showCategories != side) onShowCategories(side) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
            ) {
                Text(label)
            }
        }
    }
}

@Composable
private fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.padding(32.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** A section's title over its cards, with the line that tops the first card. */
@Composable
private fun SectionHeading(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)
            .semantics { heading() },
    )
    HabitCardDivider()
}

@Composable
private fun StatsHabitCard(habit: Habit, colorKey: String, onOpen: (Long) -> Unit) {
    HabitCard(
        name = habit.name,
        color = HabitColors.forKey(colorKey),
        icon = HabitIcons.forKey(habit.iconKey),
        description = habit.description,
        onClick = { onOpen(habit.id) },
        modifier = Modifier.sameHeightCard(),
    )
    HabitCardDivider()
}
