package com.example.petu.feature.finance.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
@Entity(tableName = "txns", indices = [Index("accountId"), Index("occurredAt"), Index("category"),
    Index(value = ["splitGroupId"], unique = true)])
data class Txn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long? = null,
    /** This device's share. The original payment is retained separately after splitting. */
    val amountMinor: Long,
    val direction: Direction,
    val merchant: String,
    val category: Category,
    @Serializable(with = InstantSerializer::class) val occurredAt: Instant,
    val note: String? = null,
    // SQL defaults must match the v1 -> v2 migration for in-place upgrades.
    @ColumnInfo(defaultValue = "'INR'") val currency: String = "INR",
    @ColumnInfo(defaultValue = "''") val merchantNormalized: String = "",
    @ColumnInfo(defaultValue = "'USER'") val categorySource: CategorySource = CategorySource.USER,
    @ColumnInfo(defaultValue = "'MANUAL'") val source: TxnSource = TxnSource.MANUAL,
    val rawMessageHash: String? = null,
    val sourceApp: String? = null,
    @ColumnInfo(defaultValue = "0") val needsReview: Boolean = false,
    /** Original capture text, retained even after clearing the ingestion audit trail. */
    val sourceMessageBody: String? = null,
    val originalAmountMinor: Long? = null,
    val splitGroupId: String? = null,
    val splitInfoJson: String? = null,
    /** PR #94's local-only plan, retained for old installs/backups; never delivered automatically. */
    val splitPlanJson: String? = null,
    @ColumnInfo(defaultValue = "'NOT_REQUIRED'") val aiStatus: TxnAiStatus = TxnAiStatus.NOT_REQUIRED,
    /** Exact local model pinned when enrichment is queued. */
    val aiModelId: String? = null,
    /** User-facing retry reason; raw message/provider details are never placed in notifications. */
    val aiError: String? = null,
)
