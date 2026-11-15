package com.mrperfectlyfine.petu.feature.period.domain.model

import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CycleCalculatorTest {

    private val jan1 = LocalDate.of(2026, 1, 1)

    @Test
    fun `existing future periods do not hide a cycle already started`() {
        val today = jan1.plusDays(10)
        val future = jan1.plusDays(40)
        val entries = listOf(CycleEntry(startDate = jan1), CycleEntry(startDate = future))
        val stats = CycleCalculator.computeStats(entries, today = today)
        assertEquals(11, stats.currentDayOfCycle)
        assertEquals(jan1.plusDays(28), stats.nextPeriodEstimate)
        assertEquals(jan1.plusDays(28), CycleCalculator.projectFutureCycles(entries, today = today).first().periodStart)
        assertTrue(CycleCalculator.retrospectiveOvulations(entries, today = today).isEmpty())

        val onlyFuture = listOf(CycleEntry(startDate = future))
        assertEquals(future, CycleCalculator.computeStats(onlyFuture, today = today).futureLoggedPeriodStart)
        assertTrue(CycleCalculator.projectFutureCycles(onlyFuture, today = today).isEmpty())
    }

    @Test
    fun `invalid legacy overrides and duplicate starts do not produce zero length estimates`() {
        val entries = listOf(
            CycleEntry(id = 1, startDate = jan1, endDate = jan1.minusDays(1)),
            CycleEntry(id = 2, startDate = jan1, endDate = jan1.plusDays(4)),
        )
        val stats = CycleCalculator.computeStats(entries, today = jan1, cycleLengthOverrideDays = 0, periodLengthOverrideDays = 0)
        val projection = CycleCalculator.projectFutureCycles(entries, cyclesAhead = 1, cycleLengthOverrideDays = 0, periodLengthOverrideDays = 0).single()

        assertNull(stats.averageCycleLengthDays)
        assertEquals(5, stats.averagePeriodLengthDays)
        assertEquals(jan1.plusDays(28), projection.periodStart)
        assertEquals(projection.periodStart.plusDays(4), projection.periodEnd)
        assertEquals(projection.periodStart, stats.nextPeriodEstimate)
    }

    @Test
    fun `computeStats with no entries returns all defaults`() {
        val stats = CycleCalculator.computeStats(emptyList(), today = jan1)

        assertEquals(CycleStats(), stats)
    }

    @Test
    fun `saved length overrides apply before the first period is logged`() {
        val stats = CycleCalculator.computeStats(emptyList(), today = jan1, cycleLengthOverrideDays = 30, periodLengthOverrideDays = 7)
        assertEquals(30, stats.averageCycleLengthDays)
        assertEquals(7, stats.averagePeriodLengthDays)
        assertNull(stats.currentDayOfCycle)
        assertNull(stats.nextPeriodEstimate)
    }

    @Test
    fun `computeStats with a single ongoing entry uses the default cycle length`() {
        val stats = CycleCalculator.computeStats(
            listOf(CycleEntry(startDate = jan1)),
            today = jan1,
        )

        assertEquals(1, stats.currentDayOfCycle)
        assertTrue(stats.isOnPeriod)
        assertNull(stats.averageCycleLengthDays)
        assertNull(stats.averagePeriodLengthDays)
        assertEquals(jan1.plusDays(CycleCalculator.DEFAULT_CYCLE_LENGTH_DAYS.toLong()), stats.nextPeriodEstimate)
    }

    @Test
    fun `computeStats currentDayOfCycle counts inclusively from the start date`() {
        val stats = CycleCalculator.computeStats(
            listOf(CycleEntry(startDate = jan1)),
            today = jan1.plusDays(3),
        )

        // Day 1 is the start date itself, so 3 days later is day 4, not day 3.
        assertEquals(4, stats.currentDayOfCycle)
    }

    @Test
    fun `computeStats is not on period once an end date is logged`() {
        val stats = CycleCalculator.computeStats(
            listOf(CycleEntry(startDate = jan1, endDate = jan1.plusDays(4))),
            today = jan1.plusDays(10),
        )

        assertEquals(false, stats.isOnPeriod)
        assertEquals(5, stats.averagePeriodLengthDays) // Jan 1..Jan 5 inclusive
    }

    @Test
    fun `computeStats averages cycle length across multiple logged starts`() {
        val entries = listOf(
            CycleEntry(startDate = jan1),
            CycleEntry(startDate = jan1.plusDays(30)),
            CycleEntry(startDate = jan1.plusDays(58)), // gaps: 30, 28 -> average 29
        )

        val stats = CycleCalculator.computeStats(entries, today = jan1.plusDays(58))

        assertEquals(29, stats.averageCycleLengthDays)
        assertEquals(jan1.plusDays(58).plusDays(29), stats.nextPeriodEstimate)
    }

    @Test
    fun `computeStats ignores entry order in the input list`() {
        val inOrder = listOf(CycleEntry(startDate = jan1), CycleEntry(startDate = jan1.plusDays(30)))
        val reversed = inOrder.reversed()

        assertEquals(
            CycleCalculator.computeStats(inOrder, today = jan1.plusDays(30)),
            CycleCalculator.computeStats(reversed, today = jan1.plusDays(30)),
        )
    }

    @Test
    fun `computeStats ovulation estimate is 14 days before the next predicted period`() {
        val stats = CycleCalculator.computeStats(listOf(CycleEntry(startDate = jan1)), today = jan1)

        val expectedOvulation = stats.nextPeriodEstimate!!.minusDays(14)
        assertEquals(expectedOvulation, stats.ovulationEstimate)
        assertEquals(expectedOvulation.minusDays(5), stats.fertileWindowStart)
        assertEquals(expectedOvulation.plusDays(1), stats.fertileWindowEnd)
    }

    @Test
    fun `ovulationWindowBeforePeriod computes a 7-day fertile window ending the day after ovulation`() {
        val periodStart = LocalDate.of(2026, 2, 1)

        val window = CycleCalculator.ovulationWindowBeforePeriod(periodStart)

        assertEquals(LocalDate.of(2026, 1, 18), window.ovulationDate) // 14 days before Feb 1
        assertEquals(LocalDate.of(2026, 1, 13), window.fertileWindowStart)
        assertEquals(LocalDate.of(2026, 1, 19), window.fertileWindowEnd)
    }

    @Test
    fun `projectFutureCycles with no entries returns an empty list`() {
        assertEquals(emptyList<CycleProjection>(), CycleCalculator.projectFutureCycles(emptyList()))
    }

    @Test
    fun `projectFutureCycles chains periods forward using the averaged cycle and period length`() {
        val entries = listOf(
            CycleEntry(startDate = jan1, endDate = jan1.plusDays(4)), // 5-day period
            CycleEntry(startDate = jan1.plusDays(28), endDate = jan1.plusDays(32)), // cycle length 28
        )

        val projections = CycleCalculator.projectFutureCycles(entries, cyclesAhead = 3)

        assertEquals(3, projections.size)
        // First projection starts one averaged cycle length (28d) after the most recent logged start.
        assertEquals(jan1.plusDays(28).plusDays(28), projections[0].periodStart)
        assertEquals(projections[0].periodStart.plusDays(4), projections[0].periodEnd) // 5-day period, inclusive
        // Each subsequent projection is chained another cycle length forward.
        assertEquals(projections[0].periodStart.plusDays(28), projections[1].periodStart)
        assertEquals(projections[1].periodStart.plusDays(28), projections[2].periodStart)
    }

    @Test
    fun `projectFutureCycles first ovulation window matches computeStats ovulationEstimate`() {
        val entries = listOf(CycleEntry(startDate = jan1))

        val stats = CycleCalculator.computeStats(entries, today = jan1)
        val projections = CycleCalculator.projectFutureCycles(entries, cyclesAhead = 1)

        assertEquals(stats.ovulationEstimate, projections[0].ovulationWindow.ovulationDate)
        assertEquals(stats.fertileWindowStart, projections[0].ovulationWindow.fertileWindowStart)
        assertEquals(stats.fertileWindowEnd, projections[0].ovulationWindow.fertileWindowEnd)
    }

    @Test
    fun `projectFutureCycles falls back to default lengths with fewer than two entries`() {
        val projections = CycleCalculator.projectFutureCycles(listOf(CycleEntry(startDate = jan1)), cyclesAhead = 1)

        val expectedStart = jan1.plusDays(CycleCalculator.DEFAULT_CYCLE_LENGTH_DAYS.toLong())
        assertEquals(expectedStart, projections[0].periodStart)
        assertEquals(expectedStart.plusDays(CycleCalculator.DEFAULT_PERIOD_LENGTH_DAYS.toLong() - 1), projections[0].periodEnd)
    }

    @Test
    fun `retrospectiveOvulations is empty with fewer than two entries`() {
        assertEquals(emptyList<OvulationWindow>(), CycleCalculator.retrospectiveOvulations(emptyList()))
        assertEquals(
            emptyList<OvulationWindow>(),
            CycleCalculator.retrospectiveOvulations(listOf(CycleEntry(startDate = jan1))),
        )
    }

    @Test
    fun `retrospectiveOvulations pairs consecutive real logged starts`() {
        val second = jan1.plusDays(28)
        val third = jan1.plusDays(56)
        val entries = listOf(CycleEntry(startDate = jan1), CycleEntry(startDate = second), CycleEntry(startDate = third))

        val windows = CycleCalculator.retrospectiveOvulations(entries)

        assertEquals(2, windows.size)
        assertEquals(CycleCalculator.ovulationWindowBeforePeriod(second), windows[0])
        assertEquals(CycleCalculator.ovulationWindowBeforePeriod(third), windows[1])
    }

    @Test
    fun `retrospectiveOvulations sorts entries before pairing regardless of input order`() {
        val second = jan1.plusDays(28)
        val entries = listOf(CycleEntry(startDate = second), CycleEntry(startDate = jan1))

        val windows = CycleCalculator.retrospectiveOvulations(entries)

        assertEquals(1, windows.size)
        assertEquals(CycleCalculator.ovulationWindowBeforePeriod(second), windows[0])
    }

    @Test
    fun `computeStats cycle length override takes precedence over the computed average`() {
        val entries = listOf(CycleEntry(startDate = jan1), CycleEntry(startDate = jan1.plusDays(30))) // avg would be 30

        val stats = CycleCalculator.computeStats(entries, today = jan1.plusDays(30), cycleLengthOverrideDays = 21)

        assertEquals(21, stats.averageCycleLengthDays)
        assertEquals(jan1.plusDays(30).plusDays(21), stats.nextPeriodEstimate)
        assertEquals(stats.nextPeriodEstimate!!.minusDays(14), stats.ovulationEstimate)
    }

    @Test
    fun `computeStats period length override is reported even with no logged periods`() {
        val stats = CycleCalculator.computeStats(
            listOf(CycleEntry(startDate = jan1)),
            today = jan1,
            periodLengthOverrideDays = 6,
        )

        assertEquals(6, stats.averagePeriodLengthDays)
    }

    @Test
    fun `projectFutureCycles applies the same overrides computeStats does, keeping the calendar and summary consistent`() {
        val entries = listOf(CycleEntry(startDate = jan1), CycleEntry(startDate = jan1.plusDays(30))) // avg cycle 30, no period-length history

        val stats = CycleCalculator.computeStats(entries, today = jan1.plusDays(30), cycleLengthOverrideDays = 21, periodLengthOverrideDays = 4)
        val projections = CycleCalculator.projectFutureCycles(entries, cyclesAhead = 1, cycleLengthOverrideDays = 21, periodLengthOverrideDays = 4)

        assertEquals(stats.nextPeriodEstimate, projections[0].periodStart)
        assertEquals(projections[0].periodStart.plusDays(3), projections[0].periodEnd) // 4-day period, inclusive
        assertEquals(stats.ovulationEstimate, projections[0].ovulationWindow.ovulationDate)
    }
}
