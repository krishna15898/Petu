package com.mrperfectlyfine.petu.feature.period.ui.home

import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import java.time.LocalDate

/**
 * A calendar tap edits the period covering that day, not an unrelated open cycle.
 * Both recorded endpoints are inclusive. An ongoing period only covers days through
 * today, matching the calendar's existing shading; future days stay new entries.
 */
internal fun periodEntryForDate(
    entries: List<CycleEntry>,
    date: LocalDate,
    today: LocalDate,
): CycleEntry? = entries
    .filter { entry ->
        !date.isBefore(entry.startDate) && !date.isAfter(entry.endDate ?: today)
    }
    .maxByOrNull { it.startDate }
