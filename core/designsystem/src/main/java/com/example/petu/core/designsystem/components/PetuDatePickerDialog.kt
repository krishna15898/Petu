package com.example.petu.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle

private const val DEFAULT_MIN_YEAR = 1900
private const val DEFAULT_MAX_YEAR = 2100

private val DateSaver = Saver<LocalDate, Long>(
    save = { it.toEpochDay() },
    restore = { LocalDate.ofEpochDay(it) },
)
private val MonthSaver = Saver<YearMonth, String>(
    save = { it.toString() },
    restore = { YearMonth.parse(it) },
)

/**
 * Compact, reusable date picker used by every mini-app.
 *
 * Month and year are independent scrollable controls so jumping across long date
 * ranges does not require stepping through months or entering a separate year mode.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PetuDatePickerDialog(
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
    title: String = "Select date",
    minDate: LocalDate? = null,
    maxDate: LocalDate? = null,
    yearRange: IntRange = DEFAULT_MIN_YEAR..DEFAULT_MAX_YEAR,
    highlightedDates: Set<LocalDate> = emptySet(),
) {
    val locale = LocalConfiguration.current.locales[0]
    require(minDate == null || maxDate == null || !minDate.isAfter(maxDate))

    val effectiveStartYear = maxOf(yearRange.first, minDate?.year ?: yearRange.first)
    val effectiveEndYear = minOf(yearRange.last, maxDate?.year ?: yearRange.last)
    require(effectiveStartYear <= effectiveEndYear) { "Date bounds fall outside the supported year range." }
    val effectiveYearRange = effectiveStartYear..effectiveEndYear

    val boundedInitial = initialDate
        .let { date -> if (minDate != null && date.isBefore(minDate)) minDate else date }
        .let { date -> if (maxDate != null && date.isAfter(maxDate)) maxDate else date }

    // Live bounds update policy, not the user's unconfirmed date or browsed month.
    var selectedDate by rememberSaveable(initialDate, stateSaver = DateSaver) { mutableStateOf(boundedInitial) }
    var displayedMonth by rememberSaveable(initialDate, stateSaver = MonthSaver) {
        mutableStateOf(YearMonth.from(boundedInitial))
    }
    var monthExpanded by remember { mutableStateOf(false) }
    var yearExpanded by remember { mutableStateOf(false) }

    val minimumMonth = minDate?.let(YearMonth::from) ?: YearMonth.of(effectiveYearRange.first, 1)
    val maximumMonth = maxDate?.let(YearMonth::from) ?: YearMonth.of(effectiveYearRange.last, 12)
    val selectionInBounds = selectedDate.year in effectiveYearRange &&
        (minDate == null || !selectedDate.isBefore(minDate)) &&
        (maxDate == null || !selectedDate.isAfter(maxDate))

    fun showMonth(candidate: YearMonth) {
        displayedMonth = when {
            candidate.isBefore(minimumMonth) -> minimumMonth
            candidate.isAfter(maximumMonth) -> maximumMonth
            else -> candidate
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 420.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = Color.White,
            tonalElevation = 0.dp,
            shadowElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )

                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(Modifier.align(Alignment.CenterVertically)) {
                        PetuActionButton(onClick = { monthExpanded = true }) {
                            Text(
                                displayedMonth.month.getDisplayName(TextStyle.FULL, locale),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Icon(
                                Icons.Filled.ArrowDropDown,
                                contentDescription = "Choose month",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        MonthDropdown(
                            expanded = monthExpanded,
                            year = displayedMonth.year,
                            selectedMonth = displayedMonth.month,
                            minMonth = minimumMonth,
                            maxMonth = maximumMonth,
                            onDismiss = { monthExpanded = false },
                            onSelected = { month ->
                                monthExpanded = false
                                showMonth(YearMonth.of(displayedMonth.year, month.value))
                            },
                        )
                    }

                    Box(Modifier.align(Alignment.CenterVertically)) {
                        PetuActionButton(onClick = { yearExpanded = true }) {
                            Text(
                                displayedMonth.year.toString(),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Icon(
                                Icons.Filled.ArrowDropDown,
                                contentDescription = "Choose year",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        YearDropdown(
                            expanded = yearExpanded,
                            years = effectiveYearRange,
                            selectedYear = displayedMonth.year,
                            onDismiss = { yearExpanded = false },
                            onSelected = { year ->
                                yearExpanded = false
                                showMonth(YearMonth.of(year, displayedMonth.monthValue))
                            },
                        )
                    }

                    // Keep navigation together; wrap it below selectors when space is tight.
                    Row(Modifier.align(Alignment.CenterVertically)) {
                        IconButton(
                            onClick = { showMonth(displayedMonth.minusMonths(1)) },
                            enabled = displayedMonth.isAfter(minimumMonth),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous month",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(
                            onClick = { showMonth(displayedMonth.plusMonths(1)) },
                            enabled = displayedMonth.isBefore(maximumMonth),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next month",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                CalendarMonth(
                    month = displayedMonth,
                    selectedDate = selectedDate,
                    minDate = minDate,
                    maxDate = maxDate,
                    highlightedDates = highlightedDates,
                    onSelected = { selectedDate = it },
                )

                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PetuActionButton(onClick = onDismiss) { Text("Cancel") }
                    PetuActionButton(onClick = { onDateSelected(selectedDate) }, enabled = selectionInBounds, style = PetuActionStyle.Primary) { Text("OK") }
                }
            }
        }
    }
}

@Composable
private fun MonthDropdown(
    expanded: Boolean,
    year: Int,
    selectedMonth: Month,
    minMonth: YearMonth,
    maxMonth: YearMonth,
    onDismiss: () -> Unit,
    onSelected: (Month) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.width(180.dp).heightIn(max = 320.dp),
        containerColor = Color.White,
        tonalElevation = 0.dp,
    ) {
        Month.values().forEach { month ->
            val candidate = YearMonth.of(year, month.value)
            val enabled = !candidate.isBefore(minMonth) && !candidate.isAfter(maxMonth)
            DropdownMenuItem(
                text = {
                    Text(
                        month.getDisplayName(TextStyle.FULL, locale),
                        fontWeight = if (month == selectedMonth) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                onClick = { onSelected(month) },
                enabled = enabled,
            )
        }
    }
}

@Composable
private fun YearDropdown(
    expanded: Boolean,
    years: IntRange,
    selectedYear: Int,
    onDismiss: () -> Unit,
    onSelected: (Int) -> Unit,
) {
    val yearValues = remember(years.first, years.last) { years.toList() }
    val density = LocalDensity.current
    val selectedIndex = (selectedYear - years.first).coerceIn(0, (yearValues.size - 1).coerceAtLeast(0))
    val initialScroll = with(density) {
        ((selectedIndex - 2).coerceAtLeast(0) * 48.dp.toPx()).toInt()
    }
    val scrollState = rememberScrollState(initial = initialScroll)

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.width(120.dp).heightIn(max = 320.dp),
        scrollState = scrollState,
        containerColor = Color.White,
        tonalElevation = 0.dp,
    ) {
        yearValues.forEach { year ->
            DropdownMenuItem(
                text = {
                    Text(
                        year.toString(),
                        fontWeight = if (year == selectedYear) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                onClick = { onSelected(year) },
            )
        }
    }
}

@Composable
private fun CalendarMonth(
    month: YearMonth,
    selectedDate: LocalDate,
    minDate: LocalDate?,
    maxDate: LocalDate?,
    highlightedDates: Set<LocalDate>,
    onSelected: (LocalDate) -> Unit,
) {
    val weekdayLabels = remember {
        listOf("S", "M", "T", "W", "T", "F", "S")
    }
    val firstDay = month.atDay(1)
    val leadingEmpty = firstDay.dayOfWeek.value % 7
    val daysInMonth = month.lengthOfMonth()
    val today = LocalDate.now()

    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            weekdayLabels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                )
            }
        }

        repeat(6) { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                repeat(7) { column ->
                    val cellIndex = week * 7 + column
                    val day = cellIndex - leadingEmpty + 1
                    if (day !in 1..daysInMonth) {
                        Box(Modifier.weight(1f).height(44.dp))
                    } else {
                        val date = month.atDay(day)
                        val enabled =
                            (minDate == null || !date.isBefore(minDate)) &&
                                (maxDate == null || !date.isAfter(maxDate))
                        CalendarDay(
                            date = date,
                            selected = date == selectedDate,
                            today = date == today,
                            highlighted = date in highlightedDates,
                            enabled = enabled,
                            onClick = { onSelected(date) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDay(
    date: LocalDate,
    selected: Boolean,
    today: Boolean,
    highlighted: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val shape = CircleShape
    Box(
        modifier = modifier.height(44.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .then(
                    when {
                        selected -> Modifier.background(primary, shape)
                        highlighted -> Modifier.background(primary.copy(alpha = 0.14f), shape)
                        today -> Modifier.border(1.dp, primary, shape)
                        else -> Modifier
                    },
                )
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                    selected -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}
