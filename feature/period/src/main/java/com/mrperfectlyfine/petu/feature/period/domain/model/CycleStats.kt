package com.mrperfectlyfine.petu.feature.period.domain.model

import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class CycleStats(
    val currentDayOfCycle: Int? = null,
    val averageCycleLengthDays: Int? = null,
    val averagePeriodLengthDays: Int? = null,
    val nextPeriodEstimate: LocalDate? = null,
    val isOnPeriod: Boolean = false,
    /** Calendar-method estimate: LUTEAL_PHASE_DAYS before the next predicted period. */
    val ovulationEstimate: LocalDate? = null,
    val fertileWindowStart: LocalDate? = null,
    val fertileWindowEnd: LocalDate? = null,
    /** Existing future rows are retained, but do not describe a cycle that has started. */
    val futureLoggedPeriodStart: LocalDate? = null,
)

/** An ovulation day plus its surrounding fertile window, either projected forward from
 * averages or reconstructed retrospectively from two real logged cycle starts. */
data class OvulationWindow(
    val ovulationDate: LocalDate,
    val fertileWindowStart: LocalDate,
    val fertileWindowEnd: LocalDate,
)

/** A single future period, calendar-projected from averaged cycle/period length. */
data class CycleProjection(
    val periodStart: LocalDate,
    val periodEnd: LocalDate,
    val ovulationWindow: OvulationWindow,
)

/**
 * Pure cycle-stats math, kept separate from the repository so it's directly testable
 * (keeps date arithmetic independent of UI). v1 doesn't
 * do irregular-cycle detection - see 04-feature-specs/period-tracker.md's "Later slices".
 *
 * Ovulation/fertile-window estimates use the standard calendar method: ovulation is
 * assumed to occur a fixed luteal-phase length before the next period, with a fertile
 * window spanning the days sperm can survive before it plus the day after (egg viability).
 */
object CycleCalculator {

    /** Used to estimate the next period when fewer than two cycles have been logged. */
    const val DEFAULT_CYCLE_LENGTH_DAYS = 28
    const val DEFAULT_PERIOD_LENGTH_DAYS = 5
    const val LUTEAL_PHASE_DAYS = 14L
    const val FERTILE_WINDOW_DAYS_BEFORE_OVULATION = 5L
    const val FERTILE_WINDOW_DAYS_AFTER_OVULATION = 1L

    fun computeStats(
        entries: List<CycleEntry>,
        today: LocalDate = LocalDate.now(),
        cycleLengthOverrideDays: Int? = null,
        periodLengthOverrideDays: Int? = null,
    ): CycleStats {
        val validCycleOverride = cycleLengthOverrideDays?.takeIf { it > 0 }
        val validPeriodOverride = periodLengthOverrideDays?.takeIf { it > 0 }
        if (entries.isEmpty()) return CycleStats(
            averageCycleLengthDays = validCycleOverride,
            averagePeriodLengthDays = validPeriodOverride,
        )

        val sorted = entries.filter { !it.startDate.isAfter(today) }.sortedBy { it.startDate }
        if (sorted.isEmpty()) return CycleStats(
            averageCycleLengthDays = validCycleOverride,
            averagePeriodLengthDays = validPeriodOverride,
            futureLoggedPeriodStart = entries.minOf { it.startDate },
        )
        val mostRecent = sorted.last()

        val averageCycleLength = averageCycleLengthDays(sorted)
        val averagePeriodLength = averagePeriodLengthDays(sorted)
        val cycleLengthForEstimate = validCycleOverride ?: averageCycleLength ?: DEFAULT_CYCLE_LENGTH_DAYS
        // Always anchored on the most recently logged period's own start date - this
        // already IS "based on last period dates"; what previously drifted from it was
        // callers (e.g. calendar projections) not applying the same override this does.
        val nextPeriodEstimate = mostRecent.startDate.plusDays(cycleLengthForEstimate.toLong())
        val ovulationWindow = ovulationWindowBeforePeriod(nextPeriodEstimate)

        return CycleStats(
            currentDayOfCycle = (ChronoUnit.DAYS.between(mostRecent.startDate, today).toInt() + 1)
                .takeIf { !mostRecent.startDate.isAfter(today) },
            averageCycleLengthDays = validCycleOverride ?: averageCycleLength,
            averagePeriodLengthDays = validPeriodOverride ?: averagePeriodLength,
            nextPeriodEstimate = nextPeriodEstimate,
            isOnPeriod = mostRecent.endDate == null,
            ovulationEstimate = ovulationWindow.ovulationDate,
            fertileWindowStart = ovulationWindow.fertileWindowStart,
            fertileWindowEnd = ovulationWindow.fertileWindowEnd,
        )
    }

    /**
     * Projects [cyclesAhead] future periods forward from the most recent logged start,
     * chained using the averaged cycle/period length (or defaults with fewer than two
     * logged cycles, or the user's own override from Period Settings when set - same
     * override [computeStats]/the repository's CycleStats already apply, so the calendar's
     * predicted/ovulation/fertile-window highlighting never drifts from the text summary).
     * The first projection's ovulation window covers the currently running cycle, matching
     * [computeStats]'s ovulationEstimate.
     */
    fun projectFutureCycles(
        entries: List<CycleEntry>,
        cyclesAhead: Int = 6,
        cycleLengthOverrideDays: Int? = null,
        periodLengthOverrideDays: Int? = null,
        today: LocalDate = LocalDate.now(),
    ): List<CycleProjection> {
        if (entries.isEmpty()) return emptyList()
        val sorted = entries.filter { !it.startDate.isAfter(today) }.sortedBy { it.startDate }
        if (sorted.isEmpty()) return emptyList()
        val mostRecent = sorted.last()
        val cycleLength = (cycleLengthOverrideDays?.takeIf { it > 0 } ?: averageCycleLengthDays(sorted) ?: DEFAULT_CYCLE_LENGTH_DAYS).toLong()
        val periodLength = (periodLengthOverrideDays?.takeIf { it > 0 } ?: averagePeriodLengthDays(sorted) ?: DEFAULT_PERIOD_LENGTH_DAYS).toLong()

        var periodStart = mostRecent.startDate.plusDays(cycleLength)
        return (0 until cyclesAhead).map {
            val projection = CycleProjection(
                periodStart = periodStart,
                periodEnd = periodStart.plusDays(periodLength - 1),
                ovulationWindow = ovulationWindowBeforePeriod(periodStart),
            )
            periodStart = periodStart.plusDays(cycleLength)
            projection
        }
    }

    /** Ovulation windows for already-completed cycle gaps - reconstructed from two real
     * logged starts, not a projection, since that cycle has already fully happened. */
    fun retrospectiveOvulations(entries: List<CycleEntry>, today: LocalDate = LocalDate.now()): List<OvulationWindow> =
        entries.filter { !it.startDate.isAfter(today) }.sortedBy { it.startDate }
            .zipWithNext { _, next -> ovulationWindowBeforePeriod(next.startDate) }

    /** The calendar-method ovulation window (ovulation date + fertile window) ending
     * LUTEAL_PHASE_DAYS before the given period start. Public so callers that need to
     * recompute it after adjusting a predicted period date (e.g. a user override) don't
     * have to duplicate the luteal-phase math. */
    fun ovulationWindowBeforePeriod(periodStart: LocalDate): OvulationWindow {
        val ovulation = periodStart.minusDays(LUTEAL_PHASE_DAYS)
        return OvulationWindow(
            ovulationDate = ovulation,
            fertileWindowStart = ovulation.minusDays(FERTILE_WINDOW_DAYS_BEFORE_OVULATION),
            fertileWindowEnd = ovulation.plusDays(FERTILE_WINDOW_DAYS_AFTER_OVULATION),
        )
    }

    private fun averageCycleLengthDays(sortedByStartDateAsc: List<CycleEntry>): Int? {
        if (sortedByStartDateAsc.size < 2) return null
        val gaps = sortedByStartDateAsc.zipWithNext { a, b -> ChronoUnit.DAYS.between(a.startDate, b.startDate) }.filter { it > 0 }
        if (gaps.isEmpty()) return null
        return gaps.average().toInt()
    }

    private fun averagePeriodLengthDays(entries: List<CycleEntry>): Int? {
        val completed = entries.filter { it.endDate != null && !it.endDate.isBefore(it.startDate) }
        if (completed.isEmpty()) return null
        val lengths = completed.map { ChronoUnit.DAYS.between(it.startDate, it.endDate) + 1 }
        return lengths.average().toInt()
    }
}
