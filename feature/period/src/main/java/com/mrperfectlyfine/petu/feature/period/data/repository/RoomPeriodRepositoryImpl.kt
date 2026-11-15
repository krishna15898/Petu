package com.mrperfectlyfine.petu.feature.period.data.repository

import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import androidx.room.withTransaction
import com.mrperfectlyfine.petu.feature.period.data.db.PeriodDatabase
import com.mrperfectlyfine.petu.feature.period.data.db.CycleEntryDao
import com.mrperfectlyfine.petu.feature.period.data.db.SymptomLogDao
import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomLog
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomTag
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleCalculator
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleProjection
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleStats
import com.mrperfectlyfine.petu.feature.period.domain.model.OvulationWindow
import com.mrperfectlyfine.petu.feature.period.domain.repository.PeriodRepository
import com.mrperfectlyfine.petu.feature.period.domain.sharing.PeriodPartnerRepository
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
    private val stability: BackupStateGate? = null,
    private val partners: PeriodPartnerRepository? = null,
    private val database: PeriodDatabase? = null,
) : PeriodRepository {

    override fun getAllCycleEntries(): Flow<List<CycleEntry>> = cycleEntryDao.getAll()
    override suspend fun getCycleEntryById(id: Long): CycleEntry? = cycleEntryDao.getById(id)
    override suspend fun upsertCycleEntry(entry: CycleEntry): Long = stableMutation {
        require(!entry.startDate.isAfter(LocalDate.now())) { "Period start must be today or earlier." }
        require(entry.endDate == null || !entry.endDate.isBefore(entry.startDate)) { "Period end must not precede its start." }
        cycleEntryDao.upsertWithUniqueStart(entry).also {
            partners?.ownDataChangedUnderStableState()
        }
    }

    override suspend fun deleteCycleEntry(id: Long) = stableMutation {
        cycleEntryDao.deleteById(id)
        partners?.ownDataChangedUnderStableState()
        Unit
    }

    override fun getSymptomLogsForDate(date: LocalDate): Flow<List<SymptomLog>> = symptomLogDao.getForDate(date)
    override fun getAllSymptomLogs(): Flow<List<SymptomLog>> = symptomLogDao.getAll()
    override suspend fun getSymptomLogForDateAndTag(date: LocalDate, tag: SymptomTag): SymptomLog? =
        symptomLogDao.getForDateAndTag(date, tag)
    override suspend fun upsertSymptomLog(log: SymptomLog): Long = stableMutation {
        require(!log.date.isAfter(LocalDate.now())) { "Symptoms can be logged for today or earlier." }
        symptomLogDao.upsert(log).also { partners?.ownDataChangedUnderStableState() }
    }

    override suspend fun deleteSymptomLog(id: Long) = stableMutation {
        symptomLogDao.deleteById(id)
        partners?.ownDataChangedUnderStableState()
        Unit
    }

    override suspend fun saveSymptomLogsForDate(date: LocalDate, tags: Set<SymptomTag>, note: String?) = stableMutation {
        require(tags.isEmpty() || !date.isAfter(LocalDate.now())) { "Symptoms can be logged for today or earlier." }
        symptomLogDao.replaceForDate(date, tags, note?.trim()?.ifEmpty { null })
        partners?.ownDataChangedUnderStableState()
        Unit
    }

    override fun getCycleStats(today: LocalDate): Flow<CycleStats> =
        combine(
            cycleEntryDao.getAll(),
            preferences.averageCycleLengthOverrideDays,
            preferences.averagePeriodLengthOverrideDays,
        ) { entries, cycleOverride, periodOverride ->
            CycleCalculator.computeStats(entries, today, cycleOverride, periodOverride)
        }

    override fun getCycleProjections(cyclesAhead: Int, today: LocalDate): Flow<List<CycleProjection>> =
        combine(
            cycleEntryDao.getAll(),
            preferences.averageCycleLengthOverrideDays,
            preferences.averagePeriodLengthOverrideDays,
        ) { entries, cycleOverride, periodOverride ->
            CycleCalculator.projectFutureCycles(entries, cyclesAhead, cycleOverride, periodOverride, today)
        }

    override fun getRetrospectiveOvulations(today: LocalDate): Flow<List<OvulationWindow>> =
        cycleEntryDao.getAll().map { CycleCalculator.retrospectiveOvulations(it, today) }

    override val averageCycleLengthOverrideDays: Flow<Int?> = preferences.averageCycleLengthOverrideDays
    override val averagePeriodLengthOverrideDays: Flow<Int?> = preferences.averagePeriodLengthOverrideDays

    override suspend fun setAverageCycleLengthOverrideDays(days: Int?) = stableMutation {
        require(days == null || days > 0) { "Cycle length must be positive." }
        preferences.setAverageCycleLengthOverrideDays(days)
    }

    override suspend fun setAveragePeriodLengthOverrideDays(days: Int?) = stableMutation {
        require(days == null || days > 0) { "Period length must be positive." }
        preferences.setAveragePeriodLengthOverrideDays(days)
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

    override suspend fun restoreLengthOverrides(cycleDays: Int?, periodDays: Int?) {
        preferences.setAverageCycleLengthOverrideDays(cycleDays?.takeIf { it > 0 })
        preferences.setAveragePeriodLengthOverrideDays(periodDays?.takeIf { it > 0 })
        autoBackupScheduler.requestBackup()
    }

    private suspend fun <T> stableMutation(block: suspend () -> T): T {
        val mutation: suspend () -> T = {
            val result = if (database == null) block() else database.withTransaction { block() }
            autoBackupScheduler.requestBackup()
            result
        }
        return if (stability == null) mutation() else stability.withStableState(block = mutation)
    }
}
