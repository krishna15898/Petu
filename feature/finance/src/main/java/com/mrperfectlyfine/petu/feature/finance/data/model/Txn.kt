package com.mrperfectlyfine.petu.feature.finance.data.model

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
    /** Optional user-defined category label. Built-ins keep this null. */
    val customCategory: String? = null,
    @Serializable(with = InstantSerializer::class) val occurredAt: Instant,
    /** Original capture/creation timestamp, preserved when the user changes the displayed transaction date. */
    val originalOccurredAtEpochMs: Long? = null,
    val note: String? = null,
    // SQL defaults must match the v1 -> v2 migration for in-place upgrades.
    @ColumnInfo(defaultValue = "'INR'") val currency: String = "INR",
    /** Original foreign currency when [amountMinor] was converted to INR. */
    val sourceCurrency: String? = null,
    /** Original amount in that currency's minor units. */
    val sourceAmountMinor: Long? = null,
    @ColumnInfo(defaultValue = "''") val merchantNormalized: String = "",
    @ColumnInfo(defaultValue = "'USER'") val categorySource: CategorySource = CategorySource.USER,
    @ColumnInfo(defaultValue = "'MANUAL'") val source: TxnSource = TxnSource.MANUAL,
    val rawMessageHash: String? = null,
    val sourceApp: String? = null,
    @ColumnInfo(defaultValue = "0") val needsReview: Boolean = false,
    /** Original capture text, retained even after clearing the ingestion audit trail. */
    val sourceMessageBody: String? = null,
    val sourceId: String? = null,
    val sourceSender: String? = null,
    /** Exact rule revision captured at ingestion, including the user-owned prompt. */
    val analysisRuleJson: String? = null,
    val originalAmountMinor: Long? = null,
    val splitGroupId: String? = null,
    val splitInfoJson: String? = null,
    /** PR #94's local-only plan, retained for old installs/backups; never delivered automatically. */
    val splitPlanJson: String? = null,
    /** null for normal/completed transactions; PENDING/RUNNING/FAILED for AI enrichment. */
    val aiAnalysisStatus: String? = null,
    /** Exact selected model pinned when background title/category enrichment was queued. */
    val aiModelId: String? = null,
    /** Invalidates stale WorkManager executions after retry/import/data replacement. */
    val aiJobId: String? = null,
    val aiAnalysisError: String? = null,
    /** Last explicit category choice; independent of the editable transaction date. */
    val categoryUsedAtEpochMs: Long? = null,
)
