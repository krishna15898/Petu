package com.mrperfectlyfine.petu.feature.finance.ui

import androidx.lifecycle.SavedStateHandle
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val FINANCE_HISTORY_MONTH_KEY = "selected_history_month"
internal const val FINANCE_HISTORY_SEARCH_KEY = "history_search_query"

internal fun restoreFinanceHistoryMonth(savedState: SavedStateHandle, initialMonth: String? = null): YearMonth {
    val saved = savedState.get<String>(FINANCE_HISTORY_MONTH_KEY)
    if (saved != null) return YearMonth.parse(saved)
    return (initialMonth?.let(YearMonth::parse) ?: YearMonth.now())
        .also { savedState[FINANCE_HISTORY_MONTH_KEY] = it.toString() }
}

/** Membership follows the same local dates shown on transaction and capture rows. */
internal fun Instant.isInFinanceHistoryMonth(
    month: YearMonth,
    zone: ZoneId = ZoneId.systemDefault(),
): Boolean {
    val start = month.atDay(1).atStartOfDay(zone).toInstant()
    val end = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant()
    return this >= start && this < end
}

internal fun formatFinanceHistoryMonth(month: YearMonth, locale: Locale): String =
    DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(month)
