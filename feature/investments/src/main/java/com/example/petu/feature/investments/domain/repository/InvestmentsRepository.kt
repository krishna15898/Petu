package com.example.petu.feature.investments.domain.repository

import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.Liability
import com.example.petu.feature.investments.data.model.OwnerType
import com.example.petu.feature.investments.data.model.ValuationSnapshot
import kotlinx.coroutines.flow.Flow

interface InvestmentsRepository {
    fun getActiveInstruments(): Flow<List<Instrument>>
    suspend fun getInstrumentById(id: Long): Instrument?
    suspend fun upsertInstrument(instrument: Instrument): Long
    suspend fun archiveInstrument(id: Long)
    suspend fun getActiveInstrumentsByType(type: InstrumentType): List<Instrument>

    fun getActiveLiabilities(): Flow<List<Liability>>
    suspend fun getLiabilityById(id: Long): Liability?
    suspend fun upsertLiability(liability: Liability): Long
    suspend fun archiveLiability(id: Long)

    suspend fun appendSnapshot(snapshot: ValuationSnapshot)
    fun getSnapshotsForOwner(ownerType: OwnerType, ownerId: Long): Flow<List<ValuationSnapshot>>

    /** Unfiltered snapshots - used by backup export. */
    suspend fun getAllInstrumentsSnapshot(): List<Instrument>
    suspend fun getAllLiabilitiesSnapshot(): List<Liability>
    suspend fun getAllValuationSnapshots(): List<ValuationSnapshot>

    /** Used by backup import to restore a full snapshot. */
    suspend fun replaceAllInstruments(instruments: List<Instrument>)
    suspend fun replaceAllLiabilities(liabilities: List<Liability>)
    suspend fun replaceAllValuationSnapshots(snapshots: List<ValuationSnapshot>)
}
