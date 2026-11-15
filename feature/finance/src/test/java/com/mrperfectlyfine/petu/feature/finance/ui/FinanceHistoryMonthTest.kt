package com.mrperfectlyfine.petu.feature.finance.ui

import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageRecord
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.ui.list.FinanceTransactionsUiState
import com.mrperfectlyfine.petu.feature.finance.ui.settings.FinanceCapturedMessagesUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.TimeZone

class FinanceHistoryMonthTest {
    @Test fun localMonthIncludesStartAndExcludesNextStartAtNanosecondPrecision() {
        val month = YearMonth.of(2026, 3)
        val zone = ZoneId.of("America/New_York")
        val start = Instant.parse("2026-03-01T05:00:00Z")
        val end = Instant.parse("2026-04-01T04:00:00Z")
        assertFalse(start.minusNanos(1).isInFinanceHistoryMonth(month, zone))
        assertTrue(start.isInFinanceHistoryMonth(month, zone))
        assertTrue(end.minusNanos(1).isInFinanceHistoryMonth(month, zone))
        assertFalse(end.isInFinanceHistoryMonth(month, zone))
    }

    @Test fun leapFebruaryAndYearRolloverUseCalendarMonths() {
        val utc = ZoneId.of("UTC")
        assertTrue(Instant.parse("2024-02-29T23:59:59.999999999Z").isInFinanceHistoryMonth(YearMonth.of(2024, 2), utc))
        assertFalse(Instant.parse("2024-03-01T00:00:00Z").isInFinanceHistoryMonth(YearMonth.of(2024, 2), utc))
        assertFalse(Instant.parse("2025-03-01T00:00:00Z").isInFinanceHistoryMonth(YearMonth.of(2025, 2), utc))
        assertTrue(Instant.parse("2026-12-31T23:59:59.999999999Z").isInFinanceHistoryMonth(YearMonth.of(2026, 12), utc))
        assertFalse(Instant.parse("2027-01-01T00:00:00Z").isInFinanceHistoryMonth(YearMonth.of(2026, 12), utc))
    }

    @Test fun membershipUsesTheDisplayedDeviceDateRatherThanTheUtcMonth() {
        val timestamp = Instant.parse("2026-02-28T18:30:00Z")
        val march = YearMonth.of(2026, 3)
        assertTrue(timestamp.isInFinanceHistoryMonth(march, ZoneId.of("Asia/Kolkata")))
        assertFalse(timestamp.isInFinanceHistoryMonth(march, ZoneId.of("UTC")))
        assertFalse(timestamp.minusNanos(1).isInFinanceHistoryMonth(march, ZoneId.of("Asia/Kolkata")))
    }

    @Test fun historyPagesUseTransactionOccurrenceAndCapturePostingTimesAndKeepOrder() {
        val originalZone = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val month = YearMonth.of(2026, 3)
            val inside = Instant.parse("2026-03-15T12:00:00Z")
            val outside = Instant.parse("2026-02-28T12:00:00Z")
            val txns = listOf(txn(3, inside), txn(2, outside).copy(merchant = "Only elsewhere"), txn(1, inside))
            val captures = listOf(capture(3, outside).copy(body = "Only elsewhere"), capture(2, inside), capture(1, inside))
            val txnState = FinanceTransactionsUiState(selectedMonth = month, allTxns = txns)
            val captureState = FinanceCapturedMessagesUiState(selectedMonth = month, messages = captures)
            assertEquals(listOf(3L, 1L), txnState.visibleTxns.map { it.id })
            assertEquals(listOf(2L, 1L), captureState.visibleMessages.map { it.id })
            assertTrue(txnState.copy(searchQuery = "Only elsewhere").visibleTxns.isEmpty())
            assertTrue(captureState.copy(searchQuery = "Only elsewhere").visibleMessages.isEmpty())
        } finally {
            TimeZone.setDefault(originalZone)
        }
    }

    private fun txn(id: Long, at: Instant) = Txn(
        id = id, amountMinor = 100, direction = Direction.DEBIT,
        merchant = "History", category = Category.OTHER, occurredAt = at,
    )

    private fun capture(id: Long, at: Instant) = RawMessageRecord(
        id = id, sourceId = "sms", sender = "Bank", body = "Capture",
        postedAt = at, contentHash = "capture-$id", resultingTxnId = id,
    )
}
