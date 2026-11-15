package com.mrperfectlyfine.petu.feature.period.ui.history

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodHistoryFormattingTest {

    @Test
    fun `current-year dates omit the year`() {
        assertEquals(
            "23 Sep",
            formatCycleHistoryDate(LocalDate.of(2026, 9, 23), currentYear = 2026),
        )
    }

    @Test
    fun `other-year dates include the year`() {
        assertEquals(
            "23 Sep 2025",
            formatCycleHistoryDate(LocalDate.of(2025, 9, 23), currentYear = 2026),
        )
    }
}
