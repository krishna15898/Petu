package com.example.petu.feature.period.data.repository

import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.feature.period.data.db.CycleEntryDao
import com.example.petu.feature.period.data.db.SymptomLogDao
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.data.model.SymptomLog
import com.example.petu.feature.period.data.model.SymptomTag
import com.example.petu.feature.period.domain.model.CycleCalculator
import com.example.petu.feature.period.domain.model.CycleProjection
import com.example.petu.feature.period.domain.model.CycleStats
import com.example.petu.feature.period.domain.model.OvulationWindow
import com.example.petu.feature.period.domain.repository.PeriodRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

class RoomPeriodRepositoryImpl @Inject constructor(
    private val cycleEntryDao: CycleEntryDao,
    private val symptomLogDao: SymptomLogDao,
    private val preferences: PeriodPreferences,
    private val autoBackupScheduler: AutoBackupScheduler,
) : PeriodRepository {

    override fun getAllCycleEntries(): Flow<List<CycleEntry>> = cycleEntryDao.getAll()
    override suspend fun getCycleEntryById(id: Long): CycleEntry? = cycleEntryDao.getById(id)
    override suspend fun upsertCycleEntry(entry: CycleEntry): Long {
        require(!entry.startDate.isAfter(LocalDate.now())) { "Period start must be today or earlier." }
        require(entry.endDate == null || !entry.endDate.isBefore(entry.startDate)) { "Period end must not precede its start." }
        return cycleEntryDao.upsertWithUniqueStart(entry).also { autoBackupScheduler.requestBackup() }
    }

    override suspend fun deleteCycleEntry(id: Long) {
        cycleEntryDao.deleteById(id)
        autoBackupScheduler.requestBackup()
    }

    override fun getSymptomLogsForDate(date: LocalDate): Flow<List<SymptomLog>> = symptomLogDao.getForDate(date)
    override fun getAllSymptomLogs(): Flow<List<SymptomLog>> = symptomLogDao.getAll()
    override suspend fun getSymptomLogForDateAndTag(date: LocalDate, tag: SymptomTag): SymptomLog? =
        symptomLogDao.getForDateAndTag(date, tag)
    override suspend fun upsertSymptomLog(log: SymptomLog): Long =
        symptomLogDao.upsert(log).also { autoBackupScheduler.requestBackup() }

    override suspend fun deleteSymptomLog(id: Long) {
        symptomLogDao.deleteById(id)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun saveSymptomLogsForDate(date: LocalDate, tags: Set<SymptomTag>, note: String?) {
        symptomLogDao.replaceForDate(date, tags, note?.trim()?.ifEmpty { null })
        autoBackupScheduler.requestBackup()
    }

    override fun getCycleStats(today: LocalDate): Flow<CycleStats> =
        combine(
            cycleEntryDao.getAll(),
            preferences.averageCycleLengthOverrideDays,
            preferences.averagePeriodLengthOverrideDays,
        ) { entries, cycleOverride, periodOverride ->
            CycleCalculator.computeStats(entries, today, cycleOverride, periodOverride)
        }

    override fun getCycleProjections(cyclesAhead: Int): Flow<List<CycleProjection>> =
        combine(
            cycleEntryDao.getAll(),
            preferences.averageCycleLengthOverrideDays,
            preferences.averagePeriodLengthOverrideDays,
        ) { entries, cycleOverride, periodOverride ->
            CycleCalculator.projectFutureCycles(entries, cyclesAhead, cycleOverride, periodOverride)
        }

    override fun getRetrospectiveOvulations(): Flow<List<OvulationWindow>> =
        cycleEntryDao.getAll().map { CycleCalculator.retrospectiveOvulations(it) }

    override val averageCycleLengthOverrideDays: Flow<Int?> = preferences.averageCycleLengthOverrideDays
    override val averagePeriodLengthOverrideDays: Flow<Int?> = preferences.averagePeriodLengthOverrideDays

    override suspend fun setAverageCycleLengthOverrideDays(days: Int?) {
        require(days == null || days > 0) { "Cycle length must be positive." }
        preferences.setAverageCycleLengthOverrideDays(days)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun setAveragePeriodLengthOverrideDays(days: Int?) {
        require(days == null || days > 0) { "Period length must be positive." }
        preferences.setAveragePeriodLengthOverrideDays(days)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun getAllCycleEntriesSnapshot(): List<CycleEntry> = cycleEntryDao.getAllSnapshot()
    override suspend fun getAllSymptomLogsSnapshot(): List<SymptomLog> = symptomLogDao.getAllSnapshot()

    override suspend fun replaceAllCycleEntries(entries: List<CycleEntry>) {
        cycleEntryDao.replaceAll(entries)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun replaceAllSymptomLogs(logs: List<SymptomLog>) {
        symptomLogDao.replaceAll(logs)
        autoBackupScheduler.requestBackup()
    }
}
