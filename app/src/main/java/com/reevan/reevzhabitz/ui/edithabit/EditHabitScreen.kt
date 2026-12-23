package com.reevan.reevzhabitz.ui.edithabit

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.data.schedule
import com.reevan.reevzhabitz.ui.common.rememberSubmission
import com.reevan.reevzhabitz.ui.habitform.AdvancedOptionsButton
import com.reevan.reevzhabitz.ui.habitform.AdvancedOptionsPage
import com.reevan.reevzhabitz.ui.habitform.HabitDetailsFields
import com.reevan.reevzhabitz.ui.habitform.HabitEdits
import com.reevan.reevzhabitz.ui.habitform.HabitFormScaffold
import com.reevan.reevzhabitz.ui.habitform.ScheduleChoice
import com.reevan.reevzhabitz.ui.habitform.scheduleChangeNote
import com.reevan.reevzhabitz.ui.navigation.Destination
import com.reevan.reevzhabitz.ui.navigation.InterceptLeaving
import com.reevan.reevzhabitz.ui.navigation.LeaveGuard
import java.time.LocalDate

/**
 * The editor for one habit: name, description, minimal version, category, colour and icon, then
 * Save — which stores the changes and returns to the list via [onDone]. The icon at the bottom
 * left opens its Advanced options page ([onOpenOptions]; the days it is due on), which is this
 * same screen with [showingOptions] set, so the edits live on while it is open. A change of days
 * counts from today on (or tomorrow, if it's done today); the days before keep theirs.
 *
 * Leaving by any route — system back, the header arrow, or a breadcrumb — goes at once when
 * nothing has changed. With unsaved changes it is held up by [leaveGuard] to ask "Discard
 * changes?", and Discard then goes wherever the user was heading, through [onLeave].
 */
@Composable
fun EditHabitScreen(
    habitId: Long,
    today: LocalDate,
    showingOptions: Boolean,
    onOpenOptions: () -> Unit,
    leaveGuard: LeaveGuard,
    onLeave: (target: List<Destination>) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EditHabitViewModel = viewModel(factory = EditHabitViewModel.Factory),
) {
    // The stored habit, re-read on every entry (and after a rotation) as the baseline for "changed".
    var original by remember { mutableStateOf<Habit?>(null) }

    // The edits. Saved so a rotation keeps them; filled from the stored habit once only.
    val name = rememberTextFieldState()
    var description by rememberSaveable { mutableStateOf("") }
    var minimalDescription by rememberSaveable { mutableStateOf("") }
    var colorKey by rememberSaveable { mutableStateOf("") }
    var iconKey by rememberSaveable { mutableStateOf("") }
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var scheduleChoice by rememberSaveable(stateSaver = ScheduleChoice.Saver) {
        mutableStateOf(ScheduleChoice.Default)
    }
    var filled by rememberSaveable { mutableStateOf(false) }
    // Held here, not in the form, so coming back from Advanced options keeps the scroll position.
    val formScroll = rememberScrollState()
    // Whether it is ticked today: then a change of days counts from tomorrow (the page says so).
    var doneToday by remember { mutableStateOf(false) }

    // Where the user tried to go with unsaved changes, while "Discard changes?" is up. Saved as
    // routes, so after a rotation Discard still lands on the screen they chose.
    var pendingLeave by rememberSaveable { mutableStateOf<List<String>?>(null) }
    val saving = rememberSubmission(viewModel.submissions, onFinished = onDone)

    LaunchedEffect(habitId) {
        val habit = viewModel.load(habitId)
        if (habit == null) {
            // Removed while we were away; there is nothing to edit.
            onDone()
            return@LaunchedEffect
        }
        if (!filled) {
            name.setTextAndPlaceCursorAtEnd(habit.name)
            description = habit.description
            minimalDescription = habit.minimalDescription
            colorKey = habit.colorKey
            iconKey = habit.iconKey
            categoryId = habit.categoryId
            scheduleChoice = ScheduleChoice.of(habit.schedule)
            filled = true
        }
        original = habit
    }
    LaunchedEffect(habitId, today) { doneToday = viewModel.isDoneOn(habitId, today) }

    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val stored = original ?: return
    val choices = categories ?: return
    val edits = HabitEdits(
        name = name.text.toString(),
        description = description,
        minimalDescription = minimalDescription,
        colorKey = colorKey,
        iconKey = iconKey,
        categoryId = categoryId,
        schedule = scheduleChoice.schedule,
    )
    val changed = edits.changes(stored)

    // Coming back from its own Advanced options page doesn't leave the editor.
    leaveGuard.InterceptLeaving(
        enabled = changed && !saving.inProgress,
        letsThrough = { target -> target.lastOrNull() == Destination.EditHabit(habitId) },
    ) { target ->
        pendingLeave = target.map { it.route }
    }

    if (showingOptions) {
        AdvancedOptionsPage(
            choice = scheduleChoice,
            onChoiceChange = { scheduleChoice = it },
            footnote = scheduleChangeNote(stored.startDate, today, doneToday),
            modifier = modifier,
        )
    } else HabitFormScaffold(
        actionLabel = "Save",
        actionEnabled = changed && edits.isComplete && !saving.inProgress,
        onAction = { saving.start()?.let { viewModel.save(it, stored, edits, today) } },
        modifier = modifier,
        scrollState = formScroll,
        barStart = { AdvancedOptionsButton(schedule = edits.schedule, onClick = onOpenOptions) },
    ) {
        HabitDetailsFields(
            name = name,
            description = description,
            onDescriptionChange = { description = it },
            minimalDescription = minimalDescription,
            onMinimalDescriptionChange = { minimalDescription = it },
            colorKey = colorKey,
            onColorChange = { colorKey = it },
            iconKey = iconKey,
            onIconChange = { iconKey = it },
            categories = choices,
            categoryId = categoryId,
            onCategoryChange = { categoryId = it },
        )
    }

    val leaving = pendingLeave
    if (leaving != null) {
        AlertDialog(
            onDismissRequest = { pendingLeave = null },
            title = { Text("Discard changes?") },
            text = { Text("Your changes to “${stored.name}” will be lost.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingLeave = null
                        onLeave(leaving.map(Destination::fromRoute))
                    },
                ) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { pendingLeave = null }) { Text("Keep editing") }
            },
        )
    }
}
