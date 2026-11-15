package com.mrperfectlyfine.petu.feature.period.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CalendarDatesTest {
    private val monthStart = LocalDate.of(2026, 10, 1)
    private val monthEnd = LocalDate.of(2026, 10, 31)

    @Test
    fun `extreme ranges expand only the visible month inclusive endpoints`() {
        val days = datesInRangeForMonth(LocalDate.MIN, LocalDate.MAX, monthStart, monthEnd)
        assertEquals(31, days.size)
        assertEquals(monthStart, days.first())
        assertEquals(monthEnd, days.last())
    }

    @Test
    fun `invalid and disjoint ranges have no dates while month edges remain inclusive`() {
        assertTrue(datesInRangeForMonth(monthEnd, monthStart, monthStart, monthEnd).isEmpty())
        assertTrue(datesInRangeForMonth(monthStart.minusDays(10), monthStart.minusDays(1), monthStart, monthEnd).isEmpty())
        assertEquals(listOf(monthEnd), datesInRangeForMonth(monthEnd, monthEnd.plusDays(4), monthStart, monthEnd))
    }
}
