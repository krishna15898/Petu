package com.example.petu.feature.period.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
 * A minimal hand-built month grid - no calendar library dependency exists in this
 * codebase, and one week-grid-of-circles doesn't warrant adding one (same call made
 * for :feature:notes' MarkdownText). v1: current month only, no swipe/multi-month.
 */
@Composable
fun MonthCalendar(
    month: YearMonth,
    periodDates: Set<LocalDate>,
    predictedDate: LocalDate?,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
            style = MaterialTheme.typography.titleMedium,
        )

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
                                isPredicted = date == predictedDate,
                                isToday = date == today,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDay(date: LocalDate, isPeriod: Boolean, isPredicted: Boolean, isToday: Boolean) {
    Box(
        modifier = Modifier
            .padding(vertical = 3.dp)
            .size(32.dp)
            .background(
                color = when {
                    isPeriod -> AppTints.Period.accent
                    isPredicted -> AppTints.Period.container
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
    }
}
