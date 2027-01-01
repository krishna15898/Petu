package com.mrperfectlyfine.petu.feature.period.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mrperfectlyfine.petu.feature.period.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PeriodPartnerDao {
    @Query("SELECT * FROM period_partner_links") fun observeLinks(): Flow<List<PeriodPartnerLink>>
    @Query("SELECT * FROM period_partner_records") fun observeRecords(): Flow<List<PeriodPartnerRecord>>
    @Query("SELECT * FROM period_partner_sent") fun observeSent(): Flow<List<PeriodPartnerSentRecord>>
    @Query("SELECT * FROM period_partner_outbox ORDER BY queueOrder") fun observeOutbox(): Flow<List<PeriodPartnerDelivery>>
    @Query("SELECT * FROM period_partner_links") suspend fun links(): List<PeriodPartnerLink>
    @Query("SELECT * FROM period_partner_links WHERE linkId = :id") suspend fun link(id: String): PeriodPartnerLink?
    @Query("SELECT * FROM period_partner_records") suspend fun records(): List<PeriodPartnerRecord>
    @Query("SELECT * FROM period_partner_records WHERE linkId = :linkId AND recordKey = :key") suspend fun record(linkId: String, key: String): PeriodPartnerRecord?
    @Query("SELECT * FROM period_partner_sent") suspend fun sent(): List<PeriodPartnerSentRecord>
    @Query("SELECT * FROM period_partner_outbox ORDER BY queueOrder") suspend fun outbox(): List<PeriodPartnerDelivery>
    @Query("SELECT * FROM period_partner_outbox WHERE linkId = :linkId ORDER BY queueOrder LIMIT 1") suspend fun firstDelivery(linkId: String): PeriodPartnerDelivery?
    @Query("SELECT * FROM period_partner_outbox WHERE transferId = :id") suspend fun delivery(id: String): PeriodPartnerDelivery?
    @Query("SELECT * FROM period_partner_receipts") suspend fun receipts(): List<PeriodPartnerReceipt>
    @Query("SELECT * FROM period_partner_receipts WHERE transferId = :id") suspend fun receipt(id: String): PeriodPartnerReceipt?
    @Query("SELECT COALESCE(MAX(queueOrder), 0) FROM period_partner_outbox") suspend fun lastQueueOrder(): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putLink(link: PeriodPartnerLink)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putRecord(record: PeriodPartnerRecord)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSent(record: PeriodPartnerSentRecord)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putDelivery(delivery: PeriodPartnerDelivery)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putReceipt(receipt: PeriodPartnerReceipt)
    @Query("UPDATE period_partner_outbox SET status = 'FAILED', error = :error WHERE transferId = :id AND status != 'DELIVERED'")
    suspend fun failUndelivered(id: String, error: String): Int
    @Query("DELETE FROM period_partner_records WHERE linkId = :linkId") suspend fun clearRecords(linkId: String)
    @Query("DELETE FROM period_partner_sent WHERE linkId = :linkId") suspend fun clearSent(linkId: String)
    @Query("DELETE FROM period_partner_sent WHERE error IS NOT NULL") suspend fun clearFailedSent()
    @Query("DELETE FROM period_partner_outbox WHERE linkId = :linkId AND status != 'DELIVERED'") suspend fun clearPending(linkId: String)
    @Query("DELETE FROM period_partner_outbox WHERE transferId = :id") suspend fun deleteDelivery(id: String)
    @Query("DELETE FROM period_partner_links") suspend fun clearLinks()
    @Query("DELETE FROM period_partner_records") suspend fun clearAllRecords()
    @Query("DELETE FROM period_partner_sent") suspend fun clearAllSent()
    @Query("DELETE FROM period_partner_outbox") suspend fun clearOutbox()
    @Query("DELETE FROM period_partner_receipts") suspend fun clearReceipts()
}
