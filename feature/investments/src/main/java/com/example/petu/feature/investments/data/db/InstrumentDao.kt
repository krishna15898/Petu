package com.example.petu.feature.investments.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.InstrumentType
import kotlinx.coroutines.flow.Flow

@Dao
interface InstrumentDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(instrument: Instrument): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(instruments: List<Instrument>)

    @Query("SELECT * FROM instruments WHERE isArchived = 0 ORDER BY id ASC")
    fun getActive(): Flow<List<Instrument>>

    @Query("SELECT * FROM instruments WHERE id = :id")
    suspend fun getById(id: Long): Instrument?

    /** For the FD-accrual worker, which only ever needs one type at a time; also reused by the ingest pipeline's identifier-matching. */
    @Query("SELECT * FROM instruments WHERE type = :type AND isArchived = 0")
    suspend fun getActiveByType(type: InstrumentType): List<Instrument>

    /** Matches a parsed BANK_BALANCE message's account reference to an existing instrument. */
    @Query("SELECT * FROM instruments WHERE accountTail = :tail AND isArchived = 0 LIMIT 1")
    suspend fun findByAccountTail(tail: String): Instrument?

    @Query("UPDATE instruments SET isArchived = 1 WHERE id = :id")
    suspend fun archive(id: Long)

    /** Unfiltered - used by backup export. */
    @Query("SELECT * FROM instruments")
    suspend fun getAllSnapshot(): List<Instrument>

    @Query("DELETE FROM instruments")
    suspend fun deleteAll()

    /** Used by backup import to restore a full snapshot. */
    @Transaction
    suspend fun replaceAll(instruments: List<Instrument>) {
        deleteAll()
        insertAll(instruments)
    }
}
