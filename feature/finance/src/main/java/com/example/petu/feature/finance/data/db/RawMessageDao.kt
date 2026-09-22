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
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(record: RawMessageRecord): Long

    @Query("SELECT * FROM raw_message_records WHERE contentHash = :contentHash LIMIT 1")
    suspend fun getByHash(contentHash: String): RawMessageRecord?

    @Query("SELECT * FROM raw_message_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RawMessageRecord?

    @Query(
        "SELECT resultingTxnId FROM raw_message_records " +
            "WHERE status = 'AI_PENDING' AND resultingTxnId IS NOT NULL",
    )
    fun getPendingAiTxnIds(): Flow<List<Long>>

    @Query("UPDATE raw_message_records SET status = :status, resultingTxnId = :resultingTxnId WHERE id = :id")
    suspend fun updateResult(id: Long, status: RawMessageStatus, resultingTxnId: Long?)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<RawMessageRecord>)

    @Query("SELECT * FROM raw_message_records")
    suspend fun getAllSnapshot(): List<RawMessageRecord>

    @Query("DELETE FROM raw_message_records")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(records: List<RawMessageRecord>) {
        deleteAll()
        insertAll(records)
    }
}
