package com.reevan.reevzhabitz.ui.habitform

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.reevan.reevzhabitz.data.Category
import com.reevan.reevzhabitz.ui.theme.HabitColor
import com.reevan.reevzhabitz.ui.theme.HabitColors
import com.reevan.reevzhabitz.ui.theme.HabitIcons

/**
 * The layout Add Habit and the Edit Habit editor share: a scrolling form above a fixed bar with
 * the one action at the bottom right — in thumb reach, and riding up above the keyboard.
 *
 * [barStart] goes at the bar's left end (Add Habit's Advanced options button). Pass a
 * [scrollState] remembered above this to keep the form's scroll position while it is off screen.
 */
@Composable
fun HabitFormScaffold(
    actionLabel: String,
    actionEnabled: Boolean,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    barStart: @Composable () -> Unit = {},
    form: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().imePadding()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(16.dp),
            content = form,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            // Takes the room the action leaves, so a long label there shortens instead of
            // pushing the action off the bar.
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { barStart() }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onAction,
                enabled = actionEnabled,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(actionLabel)
            }
        }
    }
}

/**
 * Name, description, minimal version, category and icon — the fields Add and Edit have in common.
 * No colour: a habit takes its category's, so the icon tiles preview on that colour once a
 * category is picked.
 *
 * [afterDescription] is a slot between the text fields and the category, for fields a screen adds
 * of its own (Add Habit's Start From). It sits above the icon grid because the grid is tall:
 * anything below it is a long scroll away. So does the category, for the same reason.
 */
@Composable
fun HabitDetailsFields(
    name: TextFieldState,
    description: String,
    onDescriptionChange: (String) -> Unit,
    minimalDescription: String,
    onMinimalDescriptionChange: (String) -> Unit,
    iconKey: String?,
    onIconChange: (String) -> Unit,
    categories: List<Category>,
    categoryId: Long?,
    onCategoryChange: (Long) -> Unit,
    afterDescription: @Composable () -> Unit = {},
) {
    HabitNameField(state = name)
    HabitDescriptionField(value = description, onValueChange = onDescriptionChange)
    HabitMinimalField(value = minimalDescription, onValueChange = onMinimalDescriptionChange)
    afterDescription()
    HabitCategoryField(categories = categories, selectedId = categoryId, onSelect = onCategoryChange)
    val category = categories.firstOrNull { it.id == categoryId }
    IconField(
        iconKey = iconKey,
        color = category?.colorKey?.let(HabitColors::forKey),
        onIconChange = onIconChange,
    )
}

/**
 * A category's colour swatches and icon tiles, each under its heading. [takenColors] are the
 * colours other categories use (colour → its name): greyed out, since no two categories share
 * one.
 */
@Composable
fun ColorAndIconFields(
    colorKey: String?,
    onColorChange: (String) -> Unit,
    iconKey: String?,
    onIconChange: (String) -> Unit,
    takenColors: Map<String, String> = emptyMap(),
) {
    val color = colorKey?.let(HabitColors::forKey)

    Column {
        FormSectionTitle(
            title = "Colour",
            detail = color?.label ?: "Pick one",
            detailIsPrompt = color == null,
        )
        Text(
            text = "Its habits take this colour. Greyed-out colours belong to other categories.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HabitColorPicker(selectedKey = colorKey, onSelect = onColorChange, taken = takenColors)
    }

    IconField(iconKey = iconKey, color = color, onIconChange = onIconChange)
}

/** The icon tiles under their heading, previewing white on [color] once there is one. */
@Composable
fun IconField(
    iconKey: String?,
    color: HabitColor?,
    onIconChange: (String) -> Unit,
) {
    Column {
        FormSectionTitle(
            title = "Icon",
            detail = iconKey?.let { HabitIcons.forKey(it).label } ?: "Pick one",
            detailIsPrompt = iconKey == null,
        )
        HabitIconPicker(selectedKey = iconKey, color = color, onSelect = onIconChange)
    }
}
