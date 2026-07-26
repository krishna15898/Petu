package com.example.petu.feature.investments.domain.repository

import com.example.petu.feature.investments.data.model.CapturedMessageRecord
import com.example.petu.feature.investments.data.model.CapturedMessageStatus
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.Liability
import com.example.petu.feature.investments.data.model.OwnerType
import com.example.petu.feature.investments.data.model.ValuationSnapshot
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface InvestmentsRepository {
    fun getActiveInstruments(): Flow<List<Instrument>>
    suspend fun getInstrumentById(id: Long): Instrument?
    suspend fun upsertInstrument(instrument: Instrument): Long
    suspend fun archiveInstrument(id: Long)
    suspend fun getActiveInstrumentsByType(type: InstrumentType): List<Instrument>
    suspend fun findInstrumentByAccountTail(tail: String): Instrument?

    fun getActiveLiabilities(): Flow<List<Liability>>
    suspend fun getLiabilityById(id: Long): Liability?
    suspend fun upsertLiability(liability: Liability): Long
    suspend fun archiveLiability(id: Long)
    suspend fun findLiabilityByAccountTail(tail: String): Liability?

    suspend fun appendSnapshot(snapshot: ValuationSnapshot)
    fun getSnapshotsForOwner(ownerType: OwnerType, ownerId: Long): Flow<List<ValuationSnapshot>>

    /** Returns null when [record.contentHash] already exists - the dedup path (mirrors finance's `insertRawMessageIfNew`). */
    suspend fun insertCapturedMessageIfNew(record: CapturedMessageRecord): Long?
    suspend fun updateCapturedMessageResult(id: Long, status: CapturedMessageStatus, ownerType: OwnerType?, ownerId: Long?, appliedAmountMinor: Long?)
    suspend fun findRecentAppliedMessage(ownerType: OwnerType, ownerId: Long, appliedAmountMinor: Long, start: Instant, end: Instant): CapturedMessageRecord?
    fun getPendingMatches(): Flow<List<CapturedMessageRecord>>

    /** Unfiltered snapshots - used by backup export. */
    suspend fun getAllInstrumentsSnapshot(): List<Instrument>
    suspend fun getAllLiabilitiesSnapshot(): List<Liability>
    suspend fun getAllValuationSnapshots(): List<ValuationSnapshot>
    suspend fun getAllCapturedMessagesSnapshot(): List<CapturedMessageRecord>

    /** Used by backup import to restore a full snapshot. */
    suspend fun replaceAllInstruments(instruments: List<Instrument>)
    suspend fun replaceAllLiabilities(liabilities: List<Liability>)
    suspend fun replaceAllValuationSnapshots(snapshots: List<ValuationSnapshot>)
    suspend fun replaceAllCapturedMessages(records: List<CapturedMessageRecord>)
}
