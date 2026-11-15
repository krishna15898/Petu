package com.mrperfectlyfine.petu.feature.period.ui.home

import java.time.LocalDate

/** Clip before expanding: a long historical period must not allocate years of days. */
internal fun datesInRangeForMonth(
    start: LocalDate,
    end: LocalDate,
    monthStart: LocalDate,
    monthEnd: LocalDate,
): List<LocalDate> {
    val first = maxOf(start, monthStart)
    val last = minOf(end, monthEnd)
    if (last.isBefore(first)) return emptyList()
    return generateSequence(first) { day -> if (day.isBefore(last)) day.plusDays(1) else null }.toList()
}
