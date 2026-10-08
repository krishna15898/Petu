package com.example.petu.feature.period.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.PetuInk
import com.example.petu.core.designsystem.theme.PetuInkMuted
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Ovulation/fertile-window get their own hue (lilac/green) rather than another shade
 * of Period's own pink - Period and Predicted-period already read as clearly related
 * (solid vs. light pink, both genuinely "bleeding days"), but Ovulation and Fertile
 * window were previously *also* just shades of that same pink, making all four states
 * hard to tell apart at a glance.
 */
private val OvulationColor = Color(0xFFB39DDB)
private val FertileWindowColor = Color(0xFFC8E6C9)

/** A day with a logged symptom gets its own marker (not a background tint, which
 * would visually compete with period/predicted/fertile shading a symptom day can
 * genuinely overlap with) - amber reads clearly as "noted" against the other three hues. */
private val SymptomColor = Color(0xFFFFB74D)

/**
 * A minimal hand-built month grid - no calendar library dependency exists in this
 * codebase, and one week-grid-of-circles doesn't warrant adding one (same call made
 * for compact content previews). Supports paging to any month (past or future) so
 * logged history and calendar-projected period/ovulation days are both browsable.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthCalendar(
    month: YearMonth,
    periodDates: Set<LocalDate>,
    predictedPeriodDates: Set<LocalDate>,
    ovulationDates: Set<LocalDate>,
    fertileWindowDates: Set<LocalDate>,
    symptomDates: Set<LocalDate>,
    today: LocalDate,
    modifier: Modifier = Modifier,
    onPreviousMonth: (() -> Unit)? = null,
    onNextMonth: (() -> Unit)? = null,
    onDateClick: ((LocalDate) -> Unit)? = null,
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onPreviousMonth != null) {
                IconButton(onClick = onPreviousMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                }
            }
            Text(
                text = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", LocalConfiguration.current.locales[0])),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (onNextMonth != null) {
                IconButton(onClick = onNextMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = PetuInkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        val firstOfMonth = month.atDay(1)
        val leadingBlanks = firstOfMonth.dayOfWeek.value % 7 // Sunday-first grid: Mon=1..Sat=6, Sun=0
        val daysInMonth = month.lengthOfMonth()
        val totalCells = leadingBlanks + daysInMonth
        val rows = (totalCells + 6) / 7

        for (row in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val dayNumber = row * 7 + col - leadingBlanks + 1
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (dayNumber in 1..daysInMonth) {
                            val date = month.atDay(dayNumber)
                            CalendarDay(
                                date = date,
                                isPeriod = date in periodDates,
                                isPredictedPeriod = date in predictedPeriodDates,
                                isOvulation = date in ovulationDates,
                                isFertileWindow = date in fertileWindowDates,
                                hasSymptom = date in symptomDates,
                                isToday = date == today,
                                onClick = onDateClick?.let { callback -> { callback(date) } },
                            )
                        }
                    }
                }
            }
        }

        // Distribute each row across the available width, wrapping sooner on small
        // screens or at large font sizes instead of clipping fixed-width rows.
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 3,
        ) {
            LegendDot(color = AppTints.Period.accent, label = "Period")
            LegendDot(color = AppTints.Period.container, label = "Predicted")
            LegendDot(color = OvulationColor, label = "Ovulation", small = true)
            LegendDot(color = FertileWindowColor, label = "Fertile window")
            LegendDot(color = SymptomColor, label = "Symptom logged", small = true)
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String, modifier: Modifier = Modifier, small: Boolean = false) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(if (small) 6.dp else 9.dp).background(color, CircleShape))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = PetuInkMuted,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

@Composable
private fun CalendarDay(
    date: LocalDate,
    isPeriod: Boolean,
    isPredictedPeriod: Boolean,
    isOvulation: Boolean,
    isFertileWindow: Boolean,
    hasSymptom: Boolean,
    isToday: Boolean,
    onClick: (() -> Unit)?,
) {
    val description = buildList {
        add(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)))
        if (isToday) add("Today")
        if (isPeriod) add("Period")
        if (isPredictedPeriod) add("Predicted period")
        if (isOvulation) add("Estimated ovulation")
        if (isFertileWindow) add("Estimated fertile window")
        if (hasSymptom) add("Symptoms logged")
    }.joinToString(", ")

    // Make the whole day cell tappable, not just the small date glyph/circle.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .let { modifier ->
                if (onClick == null) modifier else modifier.clickable(
                    role = Role.Button,
                    onClickLabel = "Log period or symptoms",
                    onClick = onClick,
                )
            }
            .semantics(mergeDescendants = true) { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(
                    color = when {
                        isPeriod -> AppTints.Period.accent
                        isPredictedPeriod -> AppTints.Period.container
                        isFertileWindow -> FertileWindowColor
                        else -> Color.Transparent
                    },
                    shape = CircleShape,
                )
                .let { if (isToday) it.border(1.5.dp, PetuInk, CircleShape) else it },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodySmall,
                color = if (isPeriod) AppTints.Period.onContainer else PetuInk,
                modifier = Modifier.clearAndSetSemantics { },
            )
            if (isOvulation) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 1.dp)
                        .size(5.dp)
                        .background(OvulationColor, CircleShape),
                )
            }
            if (hasSymptom) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(6.dp)
                        .background(SymptomColor, CircleShape),
                )
            }
        }
    }
}
