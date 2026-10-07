package com.example.petu.feature.finance.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.Transaction
import com.example.petu.feature.finance.data.model.PendingSplit
import com.example.petu.feature.finance.data.model.ReceivedSplit
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.data.model.Txn
import kotlinx.coroutines.flow.Flow

@Dao
interface SharingDao {
    @Query("SELECT * FROM saved_people ORDER BY isSaved DESC, nickname COLLATE NOCASE, profileName COLLATE NOCASE")
    fun observePeople(): Flow<List<SavedPerson>>
    @Query("SELECT * FROM saved_people WHERE deviceId = :deviceId") suspend fun person(deviceId: String): SavedPerson?
    @Query("SELECT * FROM saved_people") suspend fun peopleSnapshot(): List<SavedPerson>
    @Query("SELECT COUNT(*) FROM saved_people") suspend fun peopleCount(): Int
    @Upsert suspend fun upsertPerson(person: SavedPerson)
    @Query("UPDATE saved_people SET nickname = :nickname, isSaved = 1 WHERE deviceId = :deviceId")
    suspend fun savePerson(deviceId: String, nickname: String): Int
    @Query("UPDATE saved_people SET nickname = '', isSaved = 0 WHERE deviceId = :deviceId") suspend fun forgetPerson(deviceId: String)
    @Query("DELETE FROM saved_people") suspend fun deleteAllPeople()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertPeople(people: List<SavedPerson>)
    @Transaction suspend fun replacePeople(people: List<SavedPerson>) { deleteAllPeople(); insertPeople(people) }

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
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreOutbox(items: List<PendingSplit>)

    @Query("SELECT * FROM split_receipts WHERE transferId = :transferId") suspend fun receipt(transferId: String): ReceivedSplit?
    @Query("SELECT * FROM split_receipts") suspend fun receiptSnapshot(): List<ReceivedSplit>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertReceipt(receipt: ReceivedSplit)
    @Upsert suspend fun updateReceipt(receipt: ReceivedSplit)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun restoreReceipts(receipts: List<ReceivedSplit>)
    @Query("SELECT * FROM txns WHERE splitGroupId = :groupId LIMIT 1") suspend fun txnForGroup(groupId: String): Txn?
}
