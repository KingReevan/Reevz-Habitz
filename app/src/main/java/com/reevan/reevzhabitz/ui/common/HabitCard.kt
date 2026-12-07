package com.reevan.reevzhabitz.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.reevan.reevzhabitz.data.ThemeMode
import com.reevan.reevzhabitz.ui.theme.HabitColor
import com.reevan.reevzhabitz.ui.theme.HabitColors
import com.reevan.reevzhabitz.ui.theme.HabitIcon
import com.reevan.reevzhabitz.ui.theme.HabitIcons
import com.reevan.reevzhabitz.ui.theme.HabitzTheme
import com.reevan.reevzhabitz.ui.theme.ReevzHabitzTheme
import com.reevan.reevzhabitz.ui.theme.current

private val EdgeWidth = 52.dp
private val EdgeIconSize = 26.dp
private val MinCardHeight = 56.dp
private val CheckSectionWidth = 64.dp
private const val CheckboxScale = 1.4f

/**
 * One habit as a full-width card, shared by Home, Remove Habit, Edit Habit and Statistics.
 *
 * A coloured left edge carries the habit's icon in pure white; the name follows in the same colour
 * and wraps rather than running under [trailing] (on Home and Remove, a [HabitCheckSection]).
 * [description] is shown only where a screen asks for it (Remove, Edit, Statistics). [done] marks
 * a habit ticked off on Home: the name is
 * struck through and the edge and name fade to the theme's grey, so finished habits recede. Cards
 * are stacked with no gaps — put a [HabitCardDivider] between them.
 *
 * [onLongPress] (Home's minimal-completion menu) gets where the finger was, in the card's own
 * coordinates. It covers the edge and the text but not [trailing], so holding the tick box only
 * ever ticks. TalkBack offers it as a long-press action named [longPressLabel].
 */
@Composable
fun HabitCard(
    name: String,
    color: HabitColor,
    icon: HabitIcon,
    modifier: Modifier = Modifier,
    description: String? = null,
    done: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongPress: ((Offset) -> Unit)? = null,
    longPressLabel: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    // Read at press time, so a recomposition mid-press doesn't restart the gesture.
    val longPress by rememberUpdatedState(onLongPress)
    val body = if (onLongPress == null) {
        Modifier
    } else {
        Modifier
            .pointerInput(Unit) { detectTapGestures(onLongPress = { longPress?.invoke(it) }) }
            .semantics {
                onLongClick(label = longPressLabel) {
                    longPress?.invoke(Offset.Zero)
                    true
                }
            }
    }
    // Fades rather than snaps when a habit is ticked or unticked.
    val habitColor by animateColorAsState(
        targetValue = if (done) HabitzTheme.colors.doneHabit else color.current,
        label = "habitColor",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            // Lets the edge stretch to the card's full height when a long name wraps.
            .height(IntrinsicSize.Min)
            .heightIn(min = MinCardHeight)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        // The edge and the text: everything but the trailing slot.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .then(body),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(EdgeWidth)
                    .fillMaxHeight()
                    .background(habitColor),
            ) {
                Icon(
                    painter = painterResource(icon.drawable),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(EdgeIconSize),
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp)
                    .padding(vertical = 12.dp),
            ) {
                Text(
                    text = name,
                    color = habitColor,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                )
                if (!description.isNullOrBlank()) {
                    Text(
                        text = description,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        trailing?.invoke()
    }
}

/**
 * A [HabitCard]'s tick target, for its trailing slot: a full-height section at the card's right
 * end, set apart by its own shade and a divider, so the whole block — not just the small box —
 * ticks. TalkBack reads it as "[label], checkbox, checked". [checkedColor] fills a ticked box.
 *
 * [partial] (Home: done only minimally) shows a ticked box with a dash instead of a tick, read out
 * as "done minimally".
 */
@Composable
fun HabitCheckSection(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    checkedColor: Color,
    partial: Boolean = false,
) {
    val state = when {
        !checked -> ToggleableState.Off
        partial -> ToggleableState.Indeterminate
        else -> ToggleableState.On
    }
    Row(Modifier.fillMaxHeight()) {
        VerticalDivider(color = HabitzTheme.colors.divider)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(CheckSectionWidth)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .triStateToggleable(
                    state = state,
                    role = Role.Checkbox,
                    onClick = { onCheckedChange(!checked) },
                )
                .semantics {
                    contentDescription = label
                    if (state == ToggleableState.Indeterminate) stateDescription = "done minimally"
                },
        ) {
            // The section takes the tap; the box only draws.
            TriStateCheckbox(
                state = state,
                onClick = null,
                colors = CheckboxDefaults.colors(
                    checkedColor = checkedColor,
                    checkmarkColor = Color.White,
                    uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier.scale(CheckboxScale),
            )
        }
    }
}

/** The thin grey line between stacked habit cards. */
@Composable
fun HabitCardDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, color = HabitzTheme.colors.divider)
}

@Composable
private fun SampleStack() {
    Surface {
        Column {
            HabitCard(
                name = "Drink Water",
                color = HabitColors.forKey("sky"),
                icon = HabitIcons.forKey("water"),
                trailing = { SampleCheck(checked = false) },
            )
            HabitCardDivider()
            HabitCard(
                name = "Read Twenty Pages Of A Book Before Going To Sleep Every Night",
                color = HabitColors.forKey("violet"),
                icon = HabitIcons.forKey("book"),
                description = "Fiction or non-fiction, anything but the phone.",
                trailing = { SampleCheck(checked = false) },
            )
            HabitCardDivider()
            HabitCard(
                name = "Gym",
                color = HabitColors.forKey("coral"),
                icon = HabitIcons.forKey("dumbbell"),
                done = true,
                trailing = { SampleCheck(checked = true) },
            )
            HabitCardDivider()
        }
    }
}

@Composable
private fun SampleCheck(checked: Boolean) {
    HabitCheckSection(
        checked = checked,
        onCheckedChange = {},
        label = "Sample",
        checkedColor = HabitzTheme.colors.doneHabit,
    )
}

@Preview(name = "Light")
@Composable
private fun HabitCardLightPreview() {
    ReevzHabitzTheme(ThemeMode.LIGHT) { SampleStack() }
}

@Preview(name = "Dark")
@Composable
private fun HabitCardDarkPreview() {
    ReevzHabitzTheme(ThemeMode.DARK) { SampleStack() }
}

@Preview(name = "VS Code Dark")
@Composable
private fun HabitCardVsCodePreview() {
    ReevzHabitzTheme(ThemeMode.VSCODE_DARK) { SampleStack() }
}

@Preview(name = "Tokyo Night")
@Composable
private fun HabitCardTokyoPreview() {
    ReevzHabitzTheme(ThemeMode.TOKYO_NIGHT) { SampleStack() }
}
