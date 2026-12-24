package com.reevan.reevzhabitz.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.reevan.reevzhabitz.data.shownColorKey
import com.reevan.reevzhabitz.R
import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.data.HabitOnDay
import com.reevan.reevzhabitz.data.MINIMAL_PER_MONTH
import com.reevan.reevzhabitz.ui.common.CategoryBadge
import com.reevan.reevzhabitz.ui.common.currentLocale
import com.reevan.reevzhabitz.ui.common.HabitCard
import com.reevan.reevzhabitz.ui.common.HabitCheckSection
import com.reevan.reevzhabitz.ui.common.HabitCardDivider
import com.reevan.reevzhabitz.ui.theme.HabitColors
import com.reevan.reevzhabitz.ui.theme.HabitIcons
import com.reevan.reevzhabitz.ui.theme.HabitzTheme
import com.reevan.reevzhabitz.ui.theme.current
import com.reevan.reevzhabitz.ui.theme.readableOn
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

/**
 * Today's habits as a gapless stack of cards. To-do habits sit on top; ticking one crosses it out
 * and it slides down to join the done ones. Unticking asks first, since it is the less likely and
 * more costly tap. Ticking the last one plays a star, and a green card stays pinned at the bottom
 * for as long as every habit is done.
 *
 * Holding a habit opens a menu headed by its category, if it has one, with one item, "Minimal
 * completion": it ticks the habit off in its minimal version (a dash in the box instead of a
 * tick), up to [MINIMAL_PER_MONTH] times a month.
 *
 * [state] is null until the first read, and nothing is drawn until then.
 */
@Composable
fun HomeScreen(
    state: HomeUiState?,
    onMarkDone: (habitId: Long) -> Unit,
    onMarkMinimal: (habitId: Long) -> Unit,
    onMarkNotDone: (habitId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Before the early returns, so they keep their place in the composition.
    val completion = remember { DayCompletionWatcher() }
    // Bumped each time the user's tick finishes the day; each bump plays the star once.
    var stars by remember { mutableIntStateOf(0) }
    LaunchedEffect(state?.habits) {
        if (state != null && completion.completedByTick(state.habits)) stars++
    }

    if (state == null) return
    if (state.habits.isEmpty()) {
        EmptyHome(modifier)
        return
    }

    var confirmingUndo by rememberSaveable { mutableStateOf<Long?>(null) }
    // The habit whose long-press menu is open.
    var menuFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val allDone = isDayComplete(state.habits)
    // The pinned card's height, so the list can scroll its last habit clear of it.
    var cardHeight by remember { mutableIntStateOf(0) }
    val listEnd = if (allDone) with(LocalDensity.current) { cardHeight.toDp() } else 0.dp

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = listEnd),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(state.habits, key = { it.habit.id }) { item ->
                // Divider inside the item, so it travels with its card when the card moves.
                Column(Modifier.animateItem()) {
                    HabitRow(
                        item = item,
                        category = state.categoryOf(item),
                        option = minimalOption(item, state.today),
                        menuOpen = menuFor == item.habit.id,
                        onCheck = {
                            if (item.done) {
                                confirmingUndo = item.habit.id
                            } else {
                                completion.ticked(item.habit.id)
                                onMarkDone(item.habit.id)
                            }
                        },
                        onOpenMenu = { menuFor = item.habit.id },
                        onCloseMenu = { menuFor = null },
                        onMinimal = {
                            menuFor = null
                            completion.ticked(item.habit.id)
                            onMarkMinimal(item.habit.id)
                        },
                    )
                    HabitCardDivider()
                }
            }
        }

        AnimatedVisibility(
            visible = allDone,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { cardHeight = it.height },
        ) {
            AllDoneCard()
        }

        CelebrationStar(trigger = stars, modifier = Modifier.align(Alignment.Center))
    }

    // Only while that habit is still done: if it stops being done with the prompt open — at
    // midnight the new day starts unticked — the prompt has nothing left to ask, so it closes.
    val undoing = confirmingUndo?.let { id ->
        state.habits.firstOrNull { it.habit.id == id && it.done }
    }
    if (undoing != null) {
        AlertDialog(
            onDismissRequest = { confirmingUndo = null },
            title = { Text("Mark as not done?") },
            text = {
                val givesBack = if (undoing.minimal) {
                    ", and its minimal completion back to this month's"
                } else {
                    ""
                }
                Text("“${undoing.habit.name}” will go back to not done for today$givesBack.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onMarkNotDone(undoing.habit.id)
                        confirmingUndo = null
                    },
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingUndo = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun HabitRow(
    item: HabitOnDay,
    category: Category?,
    option: MinimalOption,
    menuOpen: Boolean,
    onCheck: () -> Unit,
    onOpenMenu: () -> Unit,
    onCloseMenu: () -> Unit,
    onMinimal: () -> Unit,
) {
    val color = HabitColors.forKey(item.habit.shownColorKey(category))
    val haptics = LocalHapticFeedback.current
    // Where the finger was, so the menu opens beside it rather than at the card's left edge.
    var pressX by remember { mutableFloatStateOf(0f) }
    Box {
        HabitCard(
            name = item.habit.name,
            color = color,
            icon = HabitIcons.forKey(item.habit.iconKey),
            done = item.done,
            onLongPress = { at ->
                pressX = at.x
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onOpenMenu()
            },
            longPressLabel = MINIMAL_COMPLETION,
            trailing = {
                // Only the check section ticks; tapping the card body does nothing.
                HabitCheckSection(
                    checked = item.done,
                    onCheckedChange = {
                        // A firm "done" buzz when a habit is ticked. Unticking only opens the prompt.
                        if (!item.done) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        onCheck()
                    },
                    label = item.habit.name,
                    // Only ever checked when done, so a checked box is always the done grey.
                    checkedColor = HabitzTheme.colors.doneHabit,
                    partial = item.minimal,
                )
            },
        )
        MinimalMenu(
            expanded = menuOpen,
            category = category,
            option = option,
            minimalVersion = item.habit.minimalDescription,
            offset = DpOffset(with(LocalDensity.current) { pressX.toDp() }, 0.dp),
            onDismiss = onCloseMenu,
            onMinimal = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onMinimal()
            },
        )
    }
}

/**
 * The long-press menu: the habit's [category] at the top if it has one, then "Minimal completion"
 * with the habit's minimal version under it, then a line saying how many are left this month — or,
 * when it can't be used, why not.
 */
@Composable
private fun MinimalMenu(
    expanded: Boolean,
    category: Category?,
    option: MinimalOption,
    minimalVersion: String,
    offset: DpOffset,
    onDismiss: () -> Unit,
    onMinimal: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, offset = offset) {
        if (category != null) {
            CategoryHeading(category)
            HorizontalDivider(color = HabitzTheme.colors.divider)
        }
        DropdownMenuItem(
            text = {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(MINIMAL_COMPLETION, style = MaterialTheme.typography.titleSmall)
                    if (minimalVersion.isNotBlank()) {
                        Text(minimalVersion, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            onClick = onMinimal,
            enabled = option is MinimalOption.Available,
        )
        Text(
            text = minimalStatus(option),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
        )
    }
}

/** The hold menu's heading: the habit's category, as its badge and its name in its colour. */
@Composable
private fun CategoryHeading(category: Category) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)
            .semantics(mergeDescendants = true) {
                heading()
                contentDescription = "Category: ${category.name}"
            },
    ) {
        CategoryBadge(category)
        Text(
            text = category.name,
            style = MaterialTheme.typography.titleSmall,
            color = HabitColors.forKey(category.colorKey).current,
        )
    }
}

@Composable
private fun minimalStatus(option: MinimalOption): String = when (option) {
    is MinimalOption.Available -> "${option.left} of $MINIMAL_PER_MONTH left this month"
    MinimalOption.DoneToday -> "Already done today"
    MinimalOption.DoneMinimallyToday -> "Done minimally today"
    MinimalOption.NoMinimalVersion -> "Add a minimal version in Edit Habit first"
    is MinimalOption.NoneLeft -> {
        val date = option.freshOn.format(DateTimeFormatter.ofPattern("d MMMM", currentLocale()))
        "All $MINIMAL_PER_MONTH used this month. More on $date."
    }
}

/**
 * Pinned to the bottom of Home while every habit today is done. TalkBack reads it out when it
 * appears.
 */
@Composable
private fun AllDoneCard() {
    val green = HabitzTheme.colors.done
    Surface(
        color = green,
        contentColor = readableOn(green),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .testTag("allDoneCard"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.habit_star),
                contentDescription = null,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = "Everything is complete. Fantastic!",
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

/**
 * The big gold star for finishing the day: it pops in, overshooting a little, then fades out,
 * about a second and a half in all, with a firm buzz on top of the tick's own. Plays once each
 * time [trigger] goes up; 0 means it hasn't been earned yet. It never takes touches.
 */
@Composable
private fun CelebrationStar(trigger: Int, modifier: Modifier = Modifier) {
    val scale = remember { Animatable(0f) }
    val alpha = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scale.snapTo(0.3f)
        alpha.snapTo(1f)
        coroutineScope {
            launch {
                scale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow),
                )
            }
            launch {
                delay(900)
                alpha.animateTo(0f, animationSpec = tween(durationMillis = 600))
            }
        }
    }
    if (alpha.value > 0f) {
        Icon(
            painter = painterResource(R.drawable.habit_star),
            contentDescription = null,
            tint = HabitzTheme.colors.star,
            modifier = modifier
                .size(160.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    this.alpha = alpha.value
                }
                .testTag("celebrationStar"),
        )
    }
}

@Composable
private fun EmptyHome(modifier: Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
    ) {
        Text(
            text = "No habits for today.\nAdd one from the menu.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
