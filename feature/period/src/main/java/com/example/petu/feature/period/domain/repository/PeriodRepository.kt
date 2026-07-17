package com.example.petu.feature.period.domain.repository

import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.data.model.SymptomLog
import com.example.petu.feature.period.domain.model.CycleStats
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface PeriodRepository {
    fun getAllCycleEntries(): Flow<List<CycleEntry>>
    suspend fun getCycleEntryById(id: Long): CycleEntry?
    suspend fun upsertCycleEntry(entry: CycleEntry): Long
    suspend fun deleteCycleEntry(id: Long)

    fun getSymptomLogsForDate(date: LocalDate): Flow<List<SymptomLog>>
    fun getAllSymptomLogs(): Flow<List<SymptomLog>>
    suspend fun upsertSymptomLog(log: SymptomLog): Long
    suspend fun deleteSymptomLog(id: Long)

    /**
     * Recomputed reactively whenever cycle entries OR the user's length overrides
     * change - see CycleCalculator (raw math) and PeriodPreferences (overrides).
     */
    fun getCycleStats(today: LocalDate = LocalDate.now()): Flow<CycleStats>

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
}
