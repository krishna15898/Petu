package com.mrperfectlyfine.petu.feature.finance.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.mrperfectlyfine.petu.feature.finance.data.model.PendingSplit
import com.mrperfectlyfine.petu.feature.finance.data.model.ReceivedSplit
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import kotlinx.coroutines.flow.Flow

@Dao
interface SharingDao {
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertPending(items: List<PendingSplit>)
    @Query("SELECT * FROM split_outbox ORDER BY status, nextAttemptAt") fun observeOutbox(): Flow<List<PendingSplit>>
    @Query("SELECT * FROM split_outbox") suspend fun outboxSnapshot(): List<PendingSplit>
    @Query("SELECT * FROM split_outbox WHERE recipientDeviceId = :deviceId AND status = 'PENDING' AND lastError IS NULL AND nextAttemptAt <= :now ORDER BY attempts LIMIT 20")
    suspend fun due(deviceId: String, now: Long): List<PendingSplit>
    @Query("SELECT * FROM split_outbox WHERE transferId = :transferId") suspend fun pending(transferId: String): PendingSplit?
    @Upsert suspend fun upsertPending(item: PendingSplit)
    @Query("UPDATE split_outbox SET status = 'DELIVERED', lastError = NULL WHERE transferId = :transferId AND status = 'PENDING'")
    suspend fun markDelivered(transferId: String)
    @Query("UPDATE split_outbox SET attempts = attempts + 1, nextAttemptAt = :nextAttemptAt, lastError = :error WHERE transferId = :transferId AND status = 'PENDING'")
    suspend fun markFailed(transferId: String, nextAttemptAt: Long, error: String)
    @Query("UPDATE split_outbox SET nextAttemptAt = 0, lastError = NULL WHERE status = 'PENDING'") suspend fun retryAll()
    @Query("SELECT COUNT(*) FROM split_outbox WHERE status = 'PENDING'") suspend fun pendingCount(): Int
    @Query("DELETE FROM split_outbox") suspend fun clearOutbox()
    @Query("DELETE FROM split_outbox WHERE groupId = :groupId AND status = 'PENDING'")
    suspend fun deletePendingForGroup(groupId: String)
    @Query("DELETE FROM split_outbox WHERE groupId = :groupId AND recipientDeviceId IN (:recipientIds) AND status = 'PENDING'")
    suspend fun deletePendingForRecipients(groupId: String, recipientIds: List<String>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreOutbox(items: List<PendingSplit>)

    @Query("SELECT * FROM split_receipts WHERE transferId = :transferId") suspend fun receipt(transferId: String): ReceivedSplit?
    @Query("SELECT * FROM split_receipts") suspend fun receiptSnapshot(): List<ReceivedSplit>
    @Query("SELECT * FROM split_receipts WHERE transferId LIKE :groupPrefix AND revisionJson IS NOT NULL")
    suspend fun revisionsForGroup(groupPrefix: String): List<ReceivedSplit>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertReceipt(receipt: ReceivedSplit)
    @Upsert suspend fun updateReceipt(receipt: ReceivedSplit)
    @Query("DELETE FROM split_receipts") suspend fun clearReceipts()
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun restoreReceipts(receipts: List<ReceivedSplit>)
    @Query("SELECT * FROM txns WHERE splitGroupId = :groupId LIMIT 1") suspend fun txnForGroup(groupId: String): Txn?
}
