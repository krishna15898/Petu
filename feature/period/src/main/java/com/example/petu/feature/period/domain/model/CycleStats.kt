package com.example.petu.feature.period.domain.model

import com.example.petu.feature.period.data.model.CycleEntry
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class CycleStats(
    val currentDayOfCycle: Int? = null,
    val averageCycleLengthDays: Int? = null,
    val averagePeriodLengthDays: Int? = null,
    val nextPeriodEstimate: LocalDate? = null,
    val isOnPeriod: Boolean = false,
)

/**
 * Pure cycle-stats math, kept separate from the repository so it's directly testable
 * (mirrors Recurrence.nextOccurrenceAfter's separation in :feature:todo). v1 doesn't
 * do irregular-cycle detection - see 04-feature-specs/period-tracker.md's "Later slices".
 */
object CycleCalculator {

    /** Used to estimate the next period when fewer than two cycles have been logged. */
    const val DEFAULT_CYCLE_LENGTH_DAYS = 28

    fun computeStats(entries: List<CycleEntry>, today: LocalDate = LocalDate.now()): CycleStats {
        if (entries.isEmpty()) return CycleStats()

        val sorted = entries.sortedBy { it.startDate }
        val mostRecent = sorted.last()

        val averageCycleLength = averageCycleLengthDays(sorted)
        val averagePeriodLength = averagePeriodLengthDays(sorted)
        val cycleLengthForEstimate = averageCycleLength ?: DEFAULT_CYCLE_LENGTH_DAYS

        return CycleStats(
            currentDayOfCycle = (ChronoUnit.DAYS.between(mostRecent.startDate, today).toInt() + 1)
                .takeIf { !mostRecent.startDate.isAfter(today) },
            averageCycleLengthDays = averageCycleLength,
            averagePeriodLengthDays = averagePeriodLength,
            nextPeriodEstimate = mostRecent.startDate.plusDays(cycleLengthForEstimate.toLong()),
            isOnPeriod = mostRecent.endDate == null,
        )
    }

    private fun averageCycleLengthDays(sortedByStartDateAsc: List<CycleEntry>): Int? {
        if (sortedByStartDateAsc.size < 2) return null
        val gaps = sortedByStartDateAsc.zipWithNext { a, b -> ChronoUnit.DAYS.between(a.startDate, b.startDate) }
        return gaps.average().toInt()
    }

    private fun averagePeriodLengthDays(entries: List<CycleEntry>): Int? {
        val completed = entries.filter { it.endDate != null }
        if (completed.isEmpty()) return null
        val lengths = completed.map { ChronoUnit.DAYS.between(it.startDate, it.endDate) + 1 }
        return lengths.average().toInt()
    }
}
