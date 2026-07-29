package com.example.petu.feature.period.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.PetuInk
import com.example.petu.core.designsystem.theme.PetuInkMuted
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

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
 * for :feature:notes' MarkdownText). Supports paging to any month (past or future) so
 * logged history and calendar-projected period/ovulation days are both browsable.
 */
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
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onPreviousMonth != null) {
                Text(
                    text = "‹",
                    style = MaterialTheme.typography.titleMedium,
                    color = PetuInkMuted,
                    modifier = Modifier.padding(end = 12.dp).clickable(onClick = onPreviousMonth),
                )
            }
            Text(
                text = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (onNextMonth != null) {
                Text(
                    text = "›",
                    style = MaterialTheme.typography.titleMedium,
                    color = PetuInkMuted,
                    modifier = Modifier.padding(start = 12.dp).clickable(onClick = onNextMonth),
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)) {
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
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        ) {
            LegendDot(color = AppTints.Period.accent, label = "Period")
            LegendDot(color = AppTints.Period.container, label = "Predicted", modifier = Modifier.padding(start = 14.dp))
            LegendDot(color = OvulationColor, label = "Ovulation", modifier = Modifier.padding(start = 14.dp), small = true)
        }
        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            LegendDot(color = FertileWindowColor, label = "Fertile window")
            LegendDot(color = SymptomColor, label = "Symptom logged", modifier = Modifier.padding(start = 14.dp), small = true)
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
) {
    Box(
        modifier = Modifier
            .padding(vertical = 3.dp)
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
