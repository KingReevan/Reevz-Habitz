package com.reevan.reevzhabitz.ui.habitform

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.reevan.reevzhabitz.R
import com.reevan.reevzhabitz.data.HabitSchedule
import com.reevan.reevzhabitz.data.MonthDays
import com.reevan.reevzhabitz.data.Schedule
import com.reevan.reevzhabitz.data.Weekdays
import com.reevan.reevzhabitz.ui.common.currentLocale
import com.reevan.reevzhabitz.ui.common.firstDayOfWeek
import com.reevan.reevzhabitz.util.formatMonthDays
import com.reevan.reevzhabitz.util.formatWeekdays
import com.reevan.reevzhabitz.util.ordinal
import com.reevan.reevzhabitz.util.weekStartingOn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle

/** What the Advanced options button reads as to TalkBack, and how tests find it. */
const val ADVANCED_OPTIONS = "Advanced options"

/** The two kinds of schedule, as the page's toggle names them. */
const val DAYS_OF_THE_WEEK = "Days of the week"
const val DAYS_OF_THE_MONTH = "Days of the month"

/**
 * What Advanced options holds while open: the days picked in each picker, and which one counts
 * ([byMonth]). Both are kept, so flipping the toggle back finds the days as they were.
 */
data class ScheduleChoice(
    val byMonth: Boolean,
    val weekdays: Set<DayOfWeek>,
    val monthDays: Set<Int>,
) {
    /** The schedule this choice makes. */
    val schedule: Schedule
        get() = if (byMonth) Schedule.Monthly(monthDays) else Schedule.Weekly(weekdays)

    companion object {
        /** [schedule] in the pickers; the other picker starts as it would for a new habit. */
        fun of(schedule: Schedule) = when (schedule) {
            is Schedule.Weekly -> ScheduleChoice(byMonth = false, weekdays = schedule.days, monthDays = emptySet())
            is Schedule.Monthly ->
                ScheduleChoice(byMonth = true, weekdays = Weekdays.EveryDay, monthDays = schedule.days)
        }

        /** Every day of the week: a new habit's default. */
        val Default = of(Schedule.EveryDay)

        /** Saves a choice across rotation and process death, as masks. */
        val Saver: Saver<ScheduleChoice, Any> = listSaver(
            save = { listOf(if (it.byMonth) 1 else 0, Weekdays.toMask(it.weekdays), MonthDays.toMask(it.monthDays)) },
            restore = { ScheduleChoice(it[0] == 1, Weekdays.fromMask(it[1]), MonthDays.fromMask(it[2])) },
        )
    }
}

/**
 * A habit's Advanced options page (`… > Add Habit > Advanced`, `… > Edit > Advanced`): settings
 * most habits never need, kept off the form so it stays short. For now, the days the habit is due
 * on — some days of the week, or some days of the month; later per-habit options belong here too.
 *
 * It edits its form's own state, so going back finds the form exactly as it was left. [footnote]
 * says how a change applies, for a habit that already exists (Edit Habit).
 */
@Composable
fun AdvancedOptionsPage(
    choice: ScheduleChoice,
    onChoiceChange: (ScheduleChoice) -> Unit,
    modifier: Modifier = Modifier,
    footnote: String? = null,
) {
    val weekStart = firstDayOfWeek()
    val schedule = choice.schedule
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FormSectionTitle(title = "Repeat on", detail = formatSchedule(schedule, weekStart))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf(false to DAYS_OF_THE_WEEK, true to DAYS_OF_THE_MONTH).forEachIndexed { index, (byMonth, label) ->
                    SegmentedButton(
                        selected = choice.byMonth == byMonth,
                        onClick = { onChoiceChange(choice.copy(byMonth = byMonth)) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (choice.byMonth) {
                MonthDayPicker(days = choice.monthDays, onDaysChange = { onChoiceChange(choice.copy(monthDays = it)) })
            } else {
                WeekdayPicker(
                    days = choice.weekdays,
                    weekStart = weekStart,
                    onDaysChange = { onChoiceChange(choice.copy(weekdays = it)) },
                )
            }
            Note(text = scheduleHelp(schedule), isError = !schedule.isValid)
            if (footnote != null) Note(text = footnote)
        }
    }
}

/** The line under the pickers: what the chosen days mean, or what is missing. */
private fun scheduleHelp(schedule: Schedule): String = when (schedule) {
    is Schedule.Weekly -> when (schedule.days.size) {
        0 -> "Pick at least one day."
        7 -> "Shows on Home every day. Untick the days to skip."
        else -> "Shows on Home only on these days. Other days don't count in its statistics."
    }
    is Schedule.Monthly -> {
        val short = schedule.days.filter { it > 28 }.sorted().map(::ordinal)
        when {
            schedule.days.isEmpty() -> "Pick at least one day."
            short.isEmpty() ->
                "Shows on Home only on these days of the month. Other days don't count in its statistics."
            else -> "Shows on Home only on these days of the month. Other days don't count in its " +
                "statistics. In a month without the ${short.joinToString(" or ")}, " +
                (if (short.size == 1) "that day is" else "those days are") + " skipped."
        }
    }
}

@Composable
private fun Note(text: String, isError: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * The week as seven round toggles, in the phone's week order (as in the Statistics calendar). A
 * chosen day is filled; TalkBack reads each by its full name.
 */
@Composable
private fun WeekdayPicker(
    days: Set<DayOfWeek>,
    weekStart: DayOfWeek,
    onDaysChange: (Set<DayOfWeek>) -> Unit,
) {
    val locale = currentLocale()
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        weekStartingOn(weekStart).forEach { day ->
            DayCircle(
                label = day.getDisplayName(TextStyle.NARROW, locale),
                description = day.getDisplayName(TextStyle.FULL, locale),
                chosen = day in days,
                onChosenChange = { onDaysChange(if (it) days + day else days - day) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * The days of the month, 1 to 31, as round toggles seven to a row, like a calendar without
 * weekdays. TalkBack reads each as its ordinal, e.g. "15th".
 */
@Composable
private fun MonthDayPicker(days: Set<Int>, onDaysChange: (Set<Int>) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MonthDays.All.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    DayCircle(
                        label = day.toString(),
                        description = ordinal(day),
                        chosen = day in days,
                        onChosenChange = { onDaysChange(if (it) days + day else days - day) },
                        modifier = Modifier.weight(1f),
                    )
                }
                // The last row keeps the same circle size.
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** One round day toggle: filled when [chosen]. */
@Composable
private fun DayCircle(
    label: String,
    description: String,
    chosen: Boolean,
    onChosenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .then(
                if (chosen) {
                    Modifier.background(colors.primary)
                } else {
                    Modifier.border(1.dp, colors.outline, CircleShape)
                },
            )
            .toggleable(value = chosen, role = Role.Checkbox, onValueChange = onChosenChange)
            .semantics { contentDescription = description },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (chosen) colors.onPrimary else colors.onSurface,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/**
 * Edit Habit's footnote on its Advanced options page: from when a change of days counts — today,
 * or tomorrow if the habit is already done today ([HabitSchedule.changeStarts]). Null for a habit
 * that won't have started by then: it has no past for the change to keep.
 */
fun scheduleChangeNote(startDate: LocalDate, today: LocalDate, doneToday: Boolean): String? {
    val from = HabitSchedule.changeStarts(today, doneToday)
    if (!startDate.isBefore(from)) return null
    val keeps = "The days before keep the days they had, so its statistics don't shift."
    return if (doneToday) {
        "It's done today, so a change of days counts from tomorrow on. $keeps"
    } else {
        "A change of days counts from today on. $keeps"
    }
}

/** [schedule] in words: "Every day", "Mon, Fri", or for days of the month "Monthly: 1st, 15th". */
@Composable
fun formatSchedule(schedule: Schedule, weekStart: DayOfWeek = firstDayOfWeek()): String = when (schedule) {
    is Schedule.Weekly -> formatWeekdays(schedule.days, weekStart, currentLocale())
    is Schedule.Monthly -> "Monthly: " + formatMonthDays(schedule.days)
}

/**
 * The small button at the left of a habit form's bottom bar that opens [AdvancedOptionsPage].
 * Just an icon while the habit is due every day; otherwise it also shows its days, e.g.
 * "Mon, Fri" or "Monthly: 1st, 15th", so a custom schedule is never hidden.
 */
@Composable
fun AdvancedOptionsButton(schedule: Schedule, onClick: () -> Unit) {
    val summary = if (schedule == Schedule.EveryDay) null else formatSchedule(schedule)
    val color = when {
        !schedule.isValid -> MaterialTheme.colorScheme.error
        summary != null -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    TextButton(
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors(contentColor = color),
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Icon(painterResource(R.drawable.ic_tune), contentDescription = ADVANCED_OPTIONS)
        if (summary != null) {
            Spacer(Modifier.width(8.dp))
            Text(summary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
