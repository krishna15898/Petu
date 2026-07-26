package com.example.petu.feature.investments.data.repository

import com.example.petu.feature.investments.data.db.CapturedMessageDao
import com.example.petu.feature.investments.data.db.InstrumentDao
import com.example.petu.feature.investments.data.db.LiabilityDao
import com.example.petu.feature.investments.data.db.ValuationSnapshotDao
import com.example.petu.feature.investments.data.model.CapturedMessageRecord
import com.example.petu.feature.investments.data.model.CapturedMessageStatus
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.Liability
import com.example.petu.feature.investments.data.model.OwnerType
import com.example.petu.feature.investments.data.model.ValuationSnapshot
import com.example.petu.feature.investments.domain.repository.InvestmentsRepository
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import javax.inject.Inject

class RoomInvestmentsRepositoryImpl @Inject constructor(
    private val instrumentDao: InstrumentDao,
    private val liabilityDao: LiabilityDao,
    private val valuationSnapshotDao: ValuationSnapshotDao,
    private val capturedMessageDao: CapturedMessageDao,
) : InvestmentsRepository {

    override fun getActiveInstruments(): Flow<List<Instrument>> = instrumentDao.getActive()
    override suspend fun getInstrumentById(id: Long): Instrument? = instrumentDao.getById(id)
    override suspend fun upsertInstrument(instrument: Instrument): Long = instrumentDao.upsert(instrument)
    override suspend fun archiveInstrument(id: Long) = instrumentDao.archive(id)
    override suspend fun getActiveInstrumentsByType(type: InstrumentType): List<Instrument> = instrumentDao.getActiveByType(type)
    override suspend fun findInstrumentByAccountTail(tail: String): Instrument? = instrumentDao.findByAccountTail(tail)

    override fun getActiveLiabilities(): Flow<List<Liability>> = liabilityDao.getActive()
    override suspend fun getLiabilityById(id: Long): Liability? = liabilityDao.getById(id)
    override suspend fun upsertLiability(liability: Liability): Long = liabilityDao.upsert(liability)
    override suspend fun archiveLiability(id: Long) = liabilityDao.archive(id)
    override suspend fun findLiabilityByAccountTail(tail: String): Liability? = liabilityDao.findByAccountTail(tail)

    override suspend fun appendSnapshot(snapshot: ValuationSnapshot) = valuationSnapshotDao.insert(snapshot)
    override fun getSnapshotsForOwner(ownerType: OwnerType, ownerId: Long): Flow<List<ValuationSnapshot>> =
        valuationSnapshotDao.getForOwner(ownerType, ownerId)

    override suspend fun insertCapturedMessageIfNew(record: CapturedMessageRecord): Long? =
        capturedMessageDao.insert(record).takeIf { it != -1L }
    override suspend fun updateCapturedMessageResult(
        id: Long,
        status: CapturedMessageStatus,
        ownerType: OwnerType?,
        ownerId: Long?,
        appliedAmountMinor: Long?,
    ) = capturedMessageDao.updateResult(id, status, ownerType, ownerId, appliedAmountMinor)
    override suspend fun findRecentAppliedMessage(
        ownerType: OwnerType,
        ownerId: Long,
        appliedAmountMinor: Long,
        start: Instant,
        end: Instant,
    ): CapturedMessageRecord? = capturedMessageDao.findRecentApplied(ownerType, ownerId, appliedAmountMinor, start, end)
    override fun getPendingMatches(): Flow<List<CapturedMessageRecord>> = capturedMessageDao.getPendingMatches()

    override suspend fun getAllInstrumentsSnapshot(): List<Instrument> = instrumentDao.getAllSnapshot()
    override suspend fun getAllLiabilitiesSnapshot(): List<Liability> = liabilityDao.getAllSnapshot()
    override suspend fun getAllValuationSnapshots(): List<ValuationSnapshot> = valuationSnapshotDao.getAllSnapshot()
    override suspend fun getAllCapturedMessagesSnapshot(): List<CapturedMessageRecord> = capturedMessageDao.getAllSnapshot()

    override suspend fun replaceAllInstruments(instruments: List<Instrument>) = instrumentDao.replaceAll(instruments)
    override suspend fun replaceAllLiabilities(liabilities: List<Liability>) = liabilityDao.replaceAll(liabilities)
    override suspend fun replaceAllValuationSnapshots(snapshots: List<ValuationSnapshot>) = valuationSnapshotDao.replaceAll(snapshots)
    override suspend fun replaceAllCapturedMessages(records: List<CapturedMessageRecord>) = capturedMessageDao.replaceAll(records)
}
