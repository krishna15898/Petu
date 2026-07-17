package com.example.petu.feature.period.data.repository

import com.example.petu.feature.period.data.db.CycleEntryDao
import com.example.petu.feature.period.data.db.SymptomLogDao
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.data.model.SymptomLog
import com.example.petu.feature.period.domain.model.CycleCalculator
import com.example.petu.feature.period.domain.model.CycleStats
import com.example.petu.feature.period.domain.repository.PeriodRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import javax.inject.Inject

class RoomPeriodRepositoryImpl @Inject constructor(
    private val cycleEntryDao: CycleEntryDao,
    private val symptomLogDao: SymptomLogDao,
    private val preferences: PeriodPreferences,
) : PeriodRepository {

    override fun getAllCycleEntries(): Flow<List<CycleEntry>> = cycleEntryDao.getAll()
    override suspend fun getCycleEntryById(id: Long): CycleEntry? = cycleEntryDao.getById(id)
    override suspend fun upsertCycleEntry(entry: CycleEntry): Long = cycleEntryDao.upsert(entry)
    override suspend fun deleteCycleEntry(id: Long) = cycleEntryDao.deleteById(id)

    override fun getSymptomLogsForDate(date: LocalDate): Flow<List<SymptomLog>> = symptomLogDao.getForDate(date)
    override fun getAllSymptomLogs(): Flow<List<SymptomLog>> = symptomLogDao.getAll()
    override suspend fun upsertSymptomLog(log: SymptomLog): Long = symptomLogDao.upsert(log)
    override suspend fun deleteSymptomLog(id: Long) = symptomLogDao.deleteById(id)

    override fun getCycleStats(today: LocalDate): Flow<CycleStats> =
        combine(
            cycleEntryDao.getAll(),
            preferences.averageCycleLengthOverrideDays,
            preferences.averagePeriodLengthOverrideDays,
        ) { entries, cycleOverride, periodOverride ->
            val raw = CycleCalculator.computeStats(entries, today)
            if (entries.isEmpty()) {
                raw
            } else {
                val effectiveCycleLength = cycleOverride
                    ?: raw.averageCycleLengthDays
                    ?: CycleCalculator.DEFAULT_CYCLE_LENGTH_DAYS
                val mostRecentStart = entries.maxOf { it.startDate }
                val nextPeriodEstimate = mostRecentStart.plusDays(effectiveCycleLength.toLong())
                val ovulationWindow = CycleCalculator.ovulationWindowBeforePeriod(nextPeriodEstimate)
                raw.copy(
                    averageCycleLengthDays = cycleOverride ?: raw.averageCycleLengthDays,
                    averagePeriodLengthDays = periodOverride ?: raw.averagePeriodLengthDays,
                    nextPeriodEstimate = nextPeriodEstimate,
                    ovulationEstimate = ovulationWindow.ovulationDate,
                    fertileWindowStart = ovulationWindow.fertileWindowStart,
                    fertileWindowEnd = ovulationWindow.fertileWindowEnd,
                )
            }
        }

    override val averageCycleLengthOverrideDays: Flow<Int?> = preferences.averageCycleLengthOverrideDays
    override val averagePeriodLengthOverrideDays: Flow<Int?> = preferences.averagePeriodLengthOverrideDays

    override suspend fun setAverageCycleLengthOverrideDays(days: Int?) =
        preferences.setAverageCycleLengthOverrideDays(days)

    override suspend fun setAveragePeriodLengthOverrideDays(days: Int?) =
        preferences.setAveragePeriodLengthOverrideDays(days)

    override suspend fun getAllCycleEntriesSnapshot(): List<CycleEntry> = cycleEntryDao.getAllSnapshot()
    override suspend fun getAllSymptomLogsSnapshot(): List<SymptomLog> = symptomLogDao.getAllSnapshot()

    override suspend fun replaceAllCycleEntries(entries: List<CycleEntry>) = cycleEntryDao.replaceAll(entries)
    override suspend fun replaceAllSymptomLogs(logs: List<SymptomLog>) = symptomLogDao.replaceAll(logs)
}
