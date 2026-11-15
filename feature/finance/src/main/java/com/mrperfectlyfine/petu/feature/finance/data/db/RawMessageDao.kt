package com.mrperfectlyfine.petu.feature.finance.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageRecord
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageStatus
import kotlinx.coroutines.flow.Flow

// Preserve the old link as a replay tombstone while presenting deletions from older
// app versions and restored backups accurately. Observing this join also invalidates
// the audit list when a transaction is deleted.
private const val CAPTURED_MESSAGES =
    "SELECT r.id, r.sourceId, r.sender, r.sourceLabel, r.body, r.postedAt, r.contentHash, r.resultingTxnId, " +
        "CASE WHEN r.resultingTxnId IS NOT NULL AND t.id IS NULL THEN 'DELETED' ELSE r.status END AS status " +
        "FROM raw_message_records r LEFT JOIN txns t ON t.id = r.resultingTxnId "

// Older source snapshots outlive raw-history retention. Keep one copy while its
// capture is available; selecting a message never tracks/recreates a transaction.
private const val RULE_MESSAGE_SOURCES = """
    SELECT 0 AS sourceKind, r.id AS rowId, r.postedAt AS postedAtEpochMs,
        r.sourceId, r.sender, r.sourceLabel, r.body, r.resultingTxnId AS transactionId
    FROM raw_message_records r
    WHERE TRIM(r.body) != '' AND r.body != 'Notification text is unavailable.'
    UNION ALL
    SELECT 1 AS sourceKind, t.id AS rowId,
        COALESCE(t.originalOccurredAtEpochMs, t.occurredAt) AS postedAtEpochMs,
        COALESCE(t.sourceId, 'notification') AS sourceId,
        COALESCE(t.sourceSender, t.sourceApp, '') AS sender,
        'Saved transaction' AS sourceLabel, t.sourceMessageBody AS body, t.id AS transactionId
    FROM txns t
    WHERE t.source != 'NEARBY_SPLIT' AND t.sourceMessageBody IS NOT NULL
        AND TRIM(t.sourceMessageBody) != '' AND t.sourceMessageBody != 'Notification text is unavailable.'
        AND NOT EXISTS (SELECT 1 FROM raw_message_records r
            WHERE r.contentHash = t.rawMessageHash
                OR (r.resultingTxnId = t.id AND r.body = t.sourceMessageBody))
"""

@Dao
interface RawMessageDao {
    @Query("""
        SELECT sourceKind, rowId, postedAtEpochMs, sourceId, sender, sourceLabel,
            SUBSTR(body, 1, 360) AS preview, LENGTH(body) AS bodyLength, transactionId
        FROM (""" + RULE_MESSAGE_SOURCES + """)
        WHERE (:beforeAt IS NULL OR postedAtEpochMs < :beforeAt
            OR (postedAtEpochMs = :beforeAt AND (sourceKind < :beforeKind
                OR (sourceKind = :beforeKind AND rowId < :beforeId))))
            AND (:query = '' OR INSTR(LOWER(body), LOWER(:query)) > 0
                OR INSTR(LOWER(COALESCE(sourceLabel, '')), LOWER(:query)) > 0
                OR INSTR(LOWER(sender), LOWER(:query)) > 0)
        ORDER BY postedAtEpochMs DESC, sourceKind DESC, rowId DESC LIMIT :limit
    """)
    suspend fun ruleMessagePage(beforeAt: Long?, beforeKind: Int, beforeId: Long, query: String, limit: Int): List<RuleMessageSource>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(record: RawMessageRecord): Long

    @Query(CAPTURED_MESSAGES + "WHERE r.contentHash = :contentHash LIMIT 1")
    suspend fun getByHash(contentHash: String): RawMessageRecord?

    @Query(CAPTURED_MESSAGES + "WHERE r.id = :id LIMIT 1")
    suspend fun getById(id: Long): RawMessageRecord?

    @Query(CAPTURED_MESSAGES + "ORDER BY r.postedAt DESC, r.id DESC")
    fun observeAll(): Flow<List<RawMessageRecord>>

    @Query("UPDATE raw_message_records SET status = :status, resultingTxnId = :resultingTxnId WHERE id = :id")
    suspend fun updateResult(id: Long, status: RawMessageStatus, resultingTxnId: Long?)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<RawMessageRecord>)

    // Backups retain the exact stored lifecycle and old link. DELETED is a
    // presentation derived from the ledger and does not rewrite source history.
    @Query("SELECT * FROM raw_message_records")
    suspend fun getAllSnapshot(): List<RawMessageRecord>

    @Query("DELETE FROM raw_message_records WHERE postedAt < :cutoff")
    suspend fun deleteBefore(cutoff: java.time.Instant): Int

    @Query("DELETE FROM raw_message_records")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(records: List<RawMessageRecord>) {
        deleteAll()
        insertAll(records)
    }
}
