package com.reevan.reevzhabitz.ui.categories

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reevan.reevzhabitz.data.shownColorKey
import com.reevan.reevzhabitz.R
import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.data.Habit
import com.reevan.reevzhabitz.ui.common.CategoryBadge
import com.reevan.reevzhabitz.ui.common.HabitCard
import com.reevan.reevzhabitz.ui.common.HabitCardDivider
import com.reevan.reevzhabitz.ui.common.HabitCheckSection
import com.reevan.reevzhabitz.ui.common.rememberSubmission
import com.reevan.reevzhabitz.ui.habitform.ColorAndIconFields
import com.reevan.reevzhabitz.ui.habitform.FormSectionTitle
import com.reevan.reevzhabitz.ui.habitform.HabitFormScaffold
import com.reevan.reevzhabitz.ui.habitform.HabitNameField
import com.reevan.reevzhabitz.ui.navigation.Destination
import com.reevan.reevzhabitz.ui.navigation.InterceptLeaving
import com.reevan.reevzhabitz.ui.navigation.LeaveGuard
import com.reevan.reevzhabitz.ui.theme.HabitColors
import com.reevan.reevzhabitz.ui.theme.HabitIcons
import com.reevan.reevzhabitz.ui.theme.current

/** The Categories form's name label. */
const val CATEGORY_NAME = "Category name"

/**
 * Categories > New: name, the habits in it, colour and icon, then Create — which saves it and
 * returns to the Categories list via [onCreated].
 */
@Composable
fun NewCategoryScreen(
    onCreated: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoriesViewModel = viewModel(factory = CategoriesViewModel.Factory),
) {
    val creating = rememberSubmission(viewModel.submissions, onFinished = onCreated)
    val name = rememberTextFieldState()
    var colorKey by rememberSaveable { mutableStateOf<String?>(null) }
    var iconKey by rememberSaveable { mutableStateOf<String?>(null) }
    // A List rather than a Set: rememberSaveable can put a List of Longs in a Bundle.
    var habitIds by rememberSaveable { mutableStateOf(emptyList<Long>()) }

    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val others = categories ?: return
    val allHabits = habits ?: return

    val draft = CategoryDraft(
        name = name.text.toString(),
        colorKey = colorKey,
        iconKey = iconKey,
        // Ignore any ticked habit removed meanwhile.
        habitIds = habitIds.filter { id -> allHabits.any { it.id == id } }.toSet(),
    )
    HabitFormScaffold(
        actionLabel = "Create",
        actionEnabled = draft.isComplete(others) && !creating.inProgress,
        onAction = { creating.start()?.let { viewModel.create(it, draft) } },
        modifier = modifier,
    ) {
        CategoryFields(
            name = name,
            nameTaken = draft.nameTaken(others),
            habits = allHabits,
            chosen = draft.habitIds,
            moves = emptyMap(),
            onToggle = { id -> habitIds = if (id in habitIds) habitIds - id else habitIds + id },
            categories = others,
            self = null,
            colorKey = colorKey,
            onColorChange = { colorKey = it },
            iconKey = iconKey,
            onIconChange = { iconKey = it },
        )
    }
}

/**
 * A category's page (Categories > Edit): the same form as New, filled in, with Save at the bottom
 * right and Delete at the bottom left. Save stores the changes and Delete (after asking) removes
 * the category, both returning to the list via [onDone]. Every habit is in a category, so
 * unticking one of its own habits asks which category it moves to, and only an empty category can
 * be deleted: with habits still in it, Delete says to move them first.
 *
 * Leaving with unsaved changes asks "Discard changes?" first, by any route, as the Edit Habit
 * editor does (see there).
 */
@Composable
fun EditCategoryScreen(
    categoryId: Long,
    leaveGuard: LeaveGuard,
    onLeave: (target: List<Destination>) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoriesViewModel = viewModel(factory = CategoriesViewModel.Factory),
) {
    val saving = rememberSubmission(viewModel.submissions, onFinished = onDone)
    val deleting = rememberSubmission(viewModel.submissions, onFinished = onDone)
    // The stored category, re-read on every entry, as the baseline for "changed".
    var original by remember { mutableStateOf<StoredCategory?>(null) }

    val name = rememberTextFieldState()
    var colorKey by rememberSaveable { mutableStateOf<String?>(null) }
    var iconKey by rememberSaveable { mutableStateOf<String?>(null) }
    var habitIds by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    // Its own habits unticked, each with the category it moves to: habit, category, habit, ...
    // (a flat list of Longs, which rememberSaveable can put in a Bundle).
    var moveList by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    // The habit whose new category is being asked for.
    var askingMove by rememberSaveable { mutableStateOf<Long?>(null) }
    var filled by rememberSaveable { mutableStateOf(false) }
    var pendingLeave by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(categoryId) {
        val stored = viewModel.load(categoryId)
        if (stored == null) {
            // Deleted while we were away; there is nothing to edit.
            onDone()
            return@LaunchedEffect
        }
        if (!filled) {
            name.setTextAndPlaceCursorAtEnd(stored.category.name)
            colorKey = stored.category.colorKey
            iconKey = stored.category.iconKey
            habitIds = stored.habitIds.toList()
            filled = true
        }
        original = stored
    }

    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val stored = original ?: return
    val all = categories ?: return
    val allHabits = habits ?: return

    val exists = { id: Long -> allHabits.any { it.id == id } }
    val moves = moveList.chunked(2).associate { (habit, to) -> habit to to }
    val draft = CategoryDraft(
        name = name.text.toString(),
        colorKey = colorKey,
        iconKey = iconKey,
        habitIds = habitIds.filter(exists).toSet(),
        moves = moves.filterKeys(exists),
    )
    // Its own active habits, as stored (less any removed meanwhile).
    val own = stored.habitIds.filter(exists).toSet()
    val busy = saving.inProgress || deleting.inProgress
    val changed = draft.changes(stored.category, own)

    leaveGuard.InterceptLeaving(enabled = changed && !busy) { target ->
        pendingLeave = target.map { it.route }
    }

    HabitFormScaffold(
        actionLabel = "Save",
        actionEnabled = changed && draft.isComplete(all, self = categoryId, originalHabits = own) && !busy,
        onAction = { saving.start()?.let { viewModel.save(it, categoryId, draft, own) } },
        modifier = modifier,
        barStart = {
            TextButton(
                onClick = { confirmingDelete = true },
                enabled = !busy,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Delete")
            }
        },
    ) {
        CategoryFields(
            name = name,
            nameTaken = draft.nameTaken(all, self = categoryId),
            habits = allHabits,
            chosen = draft.habitIds,
            moves = draft.moves,
            onToggle = { id ->
                when {
                    // One of its own: it can't be left with no category, so ask where it goes.
                    id in habitIds && id in own -> askingMove = id
                    // Ticked here from another category: unticking leaves it where it was.
                    id in habitIds -> habitIds = habitIds - id
                    // Ticked (back): it stays, or comes, here.
                    else -> {
                        habitIds = habitIds + id
                        moveList = moveList.chunked(2).filter { it[0] != id }.flatten()
                    }
                }
            },
            categories = all,
            self = categoryId,
            colorKey = colorKey,
            onColorChange = { colorKey = it },
            iconKey = iconKey,
            onIconChange = { iconKey = it },
        )
    }

    val moving = askingMove?.let { id -> allHabits.firstOrNull { it.id == id } }
    if (moving != null) {
        MoveHabitDialog(
            habit = moving,
            categories = all.filter { it.id != categoryId },
            onMove = { to ->
                habitIds = habitIds - moving.id
                moveList = moveList.chunked(2).filter { it[0] != moving.id }.flatten() + listOf(moving.id, to)
                askingMove = null
            },
            onDismiss = { askingMove = null },
        )
    }

    if (confirmingDelete && own.isNotEmpty()) {
        val count = own.size
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text("Move its habits first") },
            text = {
                Text(
                    "“${stored.category.name}” still has ${habitCount(count)}. Every habit is in " +
                        "a category, so move ${if (count == 1) "it" else "them"} to another one " +
                        "first: untick ${if (count == 1) "it" else "them"} here and Save, or " +
                        "change the Category in Edit Habit.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text("OK") }
            },
        )
    } else if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text("Delete “${stored.category.name}”?") },
            text = { Text("It has no habits in it.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting.start()?.let { token ->
                            confirmingDelete = false
                            viewModel.delete(token, categoryId)
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text("Cancel") }
            },
        )
    }

    val leaving = pendingLeave
    if (leaving != null) {
        AlertDialog(
            onDismissRequest = { pendingLeave = null },
            title = { Text("Discard changes?") },
            text = { Text("Your changes to “${stored.category.name}” will be lost.") },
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

/**
 * The category form: name, then the habits in it (above the tall colour and icon grids, so they
 * are never a long scroll away), then colour and icon. [self] is the category being edited, null
 * for a new one; [categories] are all of them, to name a habit's current one and grey out the
 * colours others use. [moves] are its own habits unticked, each with the category it moves to.
 */
@Composable
private fun CategoryFields(
    name: TextFieldState,
    nameTaken: Boolean,
    habits: List<Habit>,
    chosen: Set<Long>,
    moves: Map<Long, Long>,
    onToggle: (Long) -> Unit,
    categories: List<Category>,
    self: Long?,
    colorKey: String?,
    onColorChange: (String) -> Unit,
    iconKey: String?,
    onIconChange: (String) -> Unit,
) {
    HabitNameField(
        state = name,
        label = CATEGORY_NAME,
        error = if (nameTaken) "There is already a category with this name." else null,
    )

    Column {
        FormSectionTitle(
            title = "Habits",
            detail = if (chosen.isEmpty()) "None yet" else habitCount(chosen.size),
            detailIsPrompt = chosen.isEmpty(),
        )
        Text(
            text = when {
                habits.isEmpty() -> "No habits yet. A category can stay empty until there are some."
                self == null ->
                    "Tick the habits that belong here. A habit is in one category at a time, so " +
                        "ticking one from another category moves it here."
                else ->
                    "Tick the habits that belong here. A habit is in one category at a time, so " +
                        "ticking one from another category moves it here, and unticking one " +
                        "asks where it goes."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (habits.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            val byId = categories.associateBy { it.id }
            Surface(
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column {
                    habits.forEachIndexed { index, habit ->
                        key(habit.id) {
                            if (index > 0) HabitCardDivider()
                            val elsewhere = habit.categoryId
                                ?.takeIf { it != self }
                                ?.let(byId::get)
                            val movingTo = moves[habit.id]
                                ?.takeIf { habit.id !in chosen }
                                ?.let(byId::get)
                            ChoosableHabitCard(
                                habit = habit,
                                colorKey = habit.shownColorKey(byId),
                                note = when {
                                    movingTo != null -> "Moves to ${movingTo.name}"
                                    elsewhere != null -> "In ${elsewhere.name}"
                                    else -> null
                                },
                                chosen = habit.id in chosen,
                                onToggle = { onToggle(habit.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    ColorAndIconFields(
        colorKey = colorKey,
        onColorChange = onColorChange,
        iconKey = iconKey,
        onIconChange = onIconChange,
        takenColors = CategoryDraft.takenColors(categories, self),
    )
}

/**
 * A habit with a tick box, as on Remove Habit, in its category's colour ([colorKey]); [note] says
 * which other category it is in, or moves to.
 */
@Composable
private fun ChoosableHabitCard(
    habit: Habit,
    colorKey: String,
    note: String?,
    chosen: Boolean,
    onToggle: () -> Unit,
) {
    val color = HabitColors.forKey(colorKey)
    HabitCard(
        name = habit.name,
        color = color,
        icon = HabitIcons.forKey(habit.iconKey),
        description = note,
        trailing = {
            HabitCheckSection(
                checked = chosen,
                onCheckedChange = { onToggle() },
                label = habit.name,
                checkedColor = color.current,
            )
        },
    )
}

/**
 * Asks which of [categories] (every other one, A to Z) [habit] moves to, unticked from its own:
 * every habit is in a category. With no other category, says so.
 */
@Composable
private fun MoveHabitDialog(
    habit: Habit,
    categories: List<Category>,
    onMove: (categoryId: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move “${habit.name}” to…") },
        text = {
            if (categories.isEmpty()) {
                Text(
                    "There's no other category to move it to. Every habit is in a category, so " +
                        "make another one first.",
                )
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    categories.forEach { category ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onMove(category.id) },
                        ) {
                            CategoryBadge(category)
                            Text(
                                text = category.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = HabitColors.forKey(category.colorKey).current,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(if (categories.isEmpty()) "OK" else "Cancel") }
        },
    )
}
