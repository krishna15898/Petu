package com.example.petu.feature.period.data.repository

import com.example.petu.feature.period.data.db.CycleEntryDao
import com.example.petu.feature.period.data.db.SymptomLogDao
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.data.model.SymptomLog
import com.example.petu.feature.period.domain.model.CycleCalculator
import com.example.petu.feature.period.domain.model.CycleStats
import com.example.petu.feature.period.domain.repository.PeriodRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

class RoomPeriodRepositoryImpl @Inject constructor(
    private val cycleEntryDao: CycleEntryDao,
    private val symptomLogDao: SymptomLogDao,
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
        cycleEntryDao.getAll().map { CycleCalculator.computeStats(it, today) }

    override suspend fun getAllCycleEntriesSnapshot(): List<CycleEntry> = cycleEntryDao.getAllSnapshot()
    override suspend fun getAllSymptomLogsSnapshot(): List<SymptomLog> = symptomLogDao.getAllSnapshot()

    override suspend fun replaceAllCycleEntries(entries: List<CycleEntry>) = cycleEntryDao.replaceAll(entries)
    override suspend fun replaceAllSymptomLogs(logs: List<SymptomLog>) = symptomLogDao.replaceAll(logs)
}
