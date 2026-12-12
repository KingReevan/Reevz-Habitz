package com.reevan.reevzhabitz.ui.statistics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.reevan.reevzhabitz.R
import com.reevan.reevzhabitz.ui.common.currentLocale
import com.reevan.reevzhabitz.ui.common.firstDayOfWeek
import com.reevan.reevzhabitz.ui.theme.HabitColors
import com.reevan.reevzhabitz.ui.theme.HabitIcons
import com.reevan.reevzhabitz.ui.theme.HabitzTheme
import com.reevan.reevzhabitz.ui.theme.current
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/*
 * The parts a habit's and a category's statistics pages share: the collapsible strip of numbers,
 * the month pager and the calendar of day circles.
 */

/** One line of a stats strip: "Current streak" … "5 days". */
internal data class StatLineItem(val label: String, val value: String)

/** How one day's circle looks: its fill, an optional ring of its own, its number's colour. */
internal data class DayLook(
    val fill: Color,
    val number: Color,
    val label: String,
    /** Drawn as a 3dp ring just inside the circle (done minimally); null for none. */
    val ring: Color? = null,
)

/**
 * A stats page: the strip, then the month on show with arrows to page between [firstMonth] and
 * [lastMonth], opening on [openingMonth]. [dayLook] draws each day; [today] gets a yellow ring.
 */
@Composable
internal fun StatsPage(
    name: String,
    colorKey: String,
    iconKey: String,
    lines: List<StatLineItem>,
    firstMonth: YearMonth,
    lastMonth: YearMonth,
    openingMonth: YearMonth,
    today: LocalDate,
    dayLook: @Composable (LocalDate) -> DayLook,
    modifier: Modifier = Modifier,
    footnote: String? = null,
) {
    // The month on show, as a count of months since year 0 so it fits in a Bundle. Unset until
    // first shown, then the opening month.
    var shownMonthIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val shownMonth = shownMonthIndex?.let(::monthFromIndex) ?: openingMonth
    val month = shownMonth.coerceIn(firstMonth, lastMonth)

    Column(modifier.fillMaxSize()) {
        StatsStrip(name = name, colorKey = colorKey, iconKey = iconKey, lines = lines, footnote = footnote)
        HorizontalDivider(color = HabitzTheme.colors.divider)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            MonthHeader(
                month = month,
                canGoBack = month > firstMonth,
                canGoForward = month < lastMonth,
                onBack = { shownMonthIndex = month.minusMonths(1).toIndex() },
                onForward = { shownMonthIndex = month.plusMonths(1).toIndex() },
            )
            MonthCalendar(month = month, today = today, dayLook = dayLook)
        }
    }
}

private fun YearMonth.toIndex(): Int = year * 12 + (monthValue - 1)

private fun monthFromIndex(index: Int): YearMonth = YearMonth.of(index / 12, index % 12 + 1)

private fun YearMonth.coerceIn(min: YearMonth, max: YearMonth): YearMonth = when {
    this < min -> min
    this > max -> max
    else -> this
}

/**
 * The thin strip under the header: the icon and name, and a chevron. Collapsed by default; tapping
 * it reveals the [lines], and the [footnote] under them.
 */
@Composable
private fun StatsStrip(
    name: String,
    colorKey: String,
    iconKey: String,
    lines: List<StatLineItem>,
    footnote: String?,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val color = HabitColors.forKey(colorKey).current
    val chevronTurn by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")

    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (expanded) "Hide stats" else "Show stats",
                ) { expanded = !expanded }
                .padding(horizontal = 16.dp),
        ) {
            Icon(
                painter = painterResource(HabitIcons.forKey(iconKey).drawable),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = name,
                color = color,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(R.drawable.ic_expand_more),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(chevronTurn),
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            ) {
                lines.forEach { StatLine(it.label, it.value) }
                if (footnote != null) {
                    Text(
                        text = footnote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** "1 day", "5 days". */
internal fun days(count: Int) = if (count == 1) "1 day" else "$count days"

@Composable
private fun StatLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** "October 2026" between previous / next arrows; an arrow is disabled at the edge of the range. */
@Composable
private fun MonthHeader(
    month: YearMonth,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        IconButton(onClick = onBack, enabled = canGoBack) {
            Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = "Previous month")
        }
        Text(
            text = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", currentLocale())),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onForward, enabled = canGoForward) {
            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = "Next month")
        }
    }
}

/** Weekday initials, then the month's days as circles, seven to a row. */
@Composable
private fun MonthCalendar(
    month: YearMonth,
    today: LocalDate,
    dayLook: @Composable (LocalDate) -> DayLook,
) {
    val locale = currentLocale()
    val weekStart = firstDayOfWeek()
    val cells = remember(month, weekStart) { monthGrid(month, weekStart) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { i ->
                Text(
                    text = weekStart.plus(i.toLong()).getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 6.dp),
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .padding(3.dp),
                    ) {
                        if (day != null) DayCircle(day, isToday = day == today, look = dayLook(day))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCircle(day: LocalDate, isToday: Boolean, look: DayLook) {
    val colors = HabitzTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .then(
                // Today: a yellow ring around the circle, with a gap so it reads as a ring.
                if (isToday) Modifier.border(3.dp, colors.todayRing, CircleShape).padding(5.dp)
                else Modifier.padding(2.dp),
            )
            .background(look.fill, CircleShape)
            .then(if (look.ring != null) Modifier.border(3.dp, look.ring, CircleShape) else Modifier)
            .semantics(mergeDescendants = true) {
                contentDescription =
                    "${day.dayOfMonth}, ${look.label}" + if (isToday) ", today" else ""
            },
    ) {
        Text(
            text = day.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = look.number,
        )
    }
}
