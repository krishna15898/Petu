package com.mrperfectlyfine.petu.feature.period.domain.repository

import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomLog
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomTag
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleProjection
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleStats
import com.mrperfectlyfine.petu.feature.period.domain.model.OvulationWindow
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class DuplicateCycleStartException : IllegalArgumentException("A period is already logged for this start date.")

interface PeriodRepository {
    fun getAllCycleEntries(): Flow<List<CycleEntry>>
    suspend fun getCycleEntryById(id: Long): CycleEntry?
    suspend fun upsertCycleEntry(entry: CycleEntry): Long
    suspend fun deleteCycleEntry(id: Long)

    fun getSymptomLogsForDate(date: LocalDate): Flow<List<SymptomLog>>
    fun getAllSymptomLogs(): Flow<List<SymptomLog>>
    suspend fun getSymptomLogForDateAndTag(date: LocalDate, tag: SymptomTag): SymptomLog?
    suspend fun upsertSymptomLog(log: SymptomLog): Long
    suspend fun deleteSymptomLog(id: Long)

    /** Commits a day's complete selection and note edits atomically, retaining untouched legacy per-tag notes. */
    suspend fun saveSymptomLogsForDate(date: LocalDate, tags: Set<SymptomTag>, note: String?)

    /**
     * Recomputed reactively whenever cycle entries OR the user's length overrides
     * change - see CycleCalculator (raw math) and PeriodPreferences (overrides).
     */
    fun getCycleStats(today: LocalDate = LocalDate.now()): Flow<CycleStats>

    /** Same override-overlay as [getCycleStats], applied to future calendar projections -
     * kept in the repository (not computed ad hoc by a ViewModel from raw entries) so the
     * calendar's predicted/ovulation/fertile-window highlighting can never drift from what
     * the text summary above it says. */
    fun getCycleProjections(cyclesAhead: Int = 6, today: LocalDate = LocalDate.now()): Flow<List<CycleProjection>>

    /** Ovulation windows for already-completed cycle gaps - real history, not a projection,
     * so no override overlay applies (see CycleCalculator.retrospectiveOvulations). */
    fun getRetrospectiveOvulations(today: LocalDate = LocalDate.now()): Flow<List<OvulationWindow>>

    /** User overrides for the computed averages - see Period Settings. Null = use the computed value. */
    val averageCycleLengthOverrideDays: Flow<Int?>
    val averagePeriodLengthOverrideDays: Flow<Int?>
    suspend fun setAverageCycleLengthOverrideDays(days: Int?)
    suspend fun setAveragePeriodLengthOverrideDays(days: Int?)

    /** Unfiltered snapshots - used by backup export. */
    suspend fun getAllCycleEntriesSnapshot(): List<CycleEntry>
    suspend fun getAllSymptomLogsSnapshot(): List<SymptomLog>

    /** Used by backup import to restore a full snapshot. */
    suspend fun replaceAllCycleEntries(entries: List<CycleEntry>)
    suspend fun replaceAllSymptomLogs(logs: List<SymptomLog>)
    /** Import already holds the global exclusive backup gate. */
    suspend fun restoreLengthOverrides(cycleDays: Int?, periodDays: Int?) {
        setAverageCycleLengthOverrideDays(cycleDays)
        setAveragePeriodLengthOverrideDays(periodDays)
    }
}
