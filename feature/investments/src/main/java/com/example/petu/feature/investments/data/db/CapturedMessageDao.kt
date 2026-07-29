package com.example.petu.feature.investments.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.petu.feature.investments.data.model.CapturedMessageRecord
import com.example.petu.feature.investments.data.model.CapturedMessageStatus
import com.example.petu.feature.investments.data.model.OwnerType
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface CapturedMessageDao {
    /** Returns -1 (Room's documented sentinel) when [record.contentHash] already exists - the dedup path. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(record: CapturedMessageRecord): Long

    @Query(
        "UPDATE captured_message_records SET status = :status, resultingOwnerType = :ownerType, " +
            "resultingOwnerId = :ownerId, appliedAmountMinor = :appliedAmountMinor WHERE id = :id",
    )
    suspend fun updateResult(id: Long, status: CapturedMessageStatus, ownerType: OwnerType?, ownerId: Long?, appliedAmountMinor: Long?)

    /** The ±3-minute cross-source dedupe check for the additive (invested-total) path - see [CapturedMessageRecord]. */
    @Query(
        "SELECT * FROM captured_message_records WHERE status = 'APPLIED' AND resultingOwnerType = :ownerType " +
            "AND resultingOwnerId = :ownerId AND appliedAmountMinor = :appliedAmountMinor " +
            "AND postedAt BETWEEN :start AND :end LIMIT 1",
    )
    suspend fun findRecentApplied(ownerType: OwnerType, ownerId: Long, appliedAmountMinor: Long, start: Instant, end: Instant): CapturedMessageRecord?

    @Query("SELECT * FROM captured_message_records WHERE status = 'PENDING_MATCH' ORDER BY postedAt DESC")
    fun getPendingMatches(): Flow<List<CapturedMessageRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<CapturedMessageRecord>)

    /** Unfiltered - used by backup export. */
    @Query("SELECT * FROM captured_message_records")
    suspend fun getAllSnapshot(): List<CapturedMessageRecord>

    @Query("DELETE FROM captured_message_records")
    suspend fun deleteAll()

    /** Used by backup import to restore a full snapshot. */
    @Transaction
    suspend fun replaceAll(records: List<CapturedMessageRecord>) {
        deleteAll()
        insertAll(records)
    }
}
