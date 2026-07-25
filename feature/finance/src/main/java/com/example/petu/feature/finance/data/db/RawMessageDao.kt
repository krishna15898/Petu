package com.example.petu.feature.finance.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.petu.feature.finance.data.model.RawMessageRecord
import com.example.petu.feature.finance.data.model.RawMessageStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface RawMessageDao {
    /** Returns -1 (Room's documented sentinel) when [record.contentHash] already exists - the dedup path. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(record: RawMessageRecord): Long

    @Query("UPDATE raw_message_records SET status = :status, resultingTxnId = :resultingTxnId WHERE id = :id")
    suspend fun updateResult(id: Long, status: RawMessageStatus, resultingTxnId: Long?)

    @Query("SELECT * FROM raw_message_records WHERE status = 'PENDING_REVIEW' ORDER BY postedAt DESC")
    fun getPendingReview(): Flow<List<RawMessageRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<RawMessageRecord>)

    /** Unfiltered - used by backup export. */
    @Query("SELECT * FROM raw_message_records")
    suspend fun getAllSnapshot(): List<RawMessageRecord>

    @Query("DELETE FROM raw_message_records")
    suspend fun deleteAll()

    /** Used by backup import to restore a full snapshot. */
    @Transaction
    suspend fun replaceAll(records: List<RawMessageRecord>) {
        deleteAll()
        insertAll(records)
    }
}
