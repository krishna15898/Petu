package com.example.petu.feature.finance.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
@Entity(
    tableName = "txns",
    indices = [Index("accountId"), Index("occurredAt"), Index("category"), Index(value = ["splitGroupId"], unique = true)],
)
data class Txn(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val accountId: Long? = null,
    val amountMinor: Long,
    val direction: Direction,
    val merchant: String,
    val category: Category,
    @Serializable(with = InstantSerializer::class)
    val occurredAt: Instant,
    val note: String? = null,
    /**
     * ISO 4217 code. Only INR is actually formatted/displayed today - see CurrencyFormat.kt.
     * [ColumnInfo.defaultValue] must match MIGRATION_1_2's `ALTER TABLE ... DEFAULT 'INR'`
     * exactly, or Room's schema validation fails on first launch after upgrading past v1 -
     * a Kotlin constructor default alone isn't visible to Room's compiled schema.
     */
    @ColumnInfo(defaultValue = "'INR'")
    val currency: String = "INR",
    /** Uppercased/punctuation-stripped [merchant], for CategoryRule lookups. Empty for pre-migration rows until reparsed. */
    @ColumnInfo(defaultValue = "''")
    val merchantNormalized: String = "",
    @ColumnInfo(defaultValue = "'USER'")
    val categorySource: CategorySource = CategorySource.USER,
    @ColumnInfo(defaultValue = "'MANUAL'")
    val source: TxnSource = TxnSource.MANUAL,
    /**
     * Set for ingestion-derived txns or nearby splits; anchors de-dup to the originating message/transfer.
     * Deliberately has no [ColumnInfo.defaultValue]: it's added via a bare
     * `ALTER TABLE ... ADD COLUMN` with no DEFAULT clause, and Room only validates a column's
     * default against the live schema when the annotation sets one - leaving it unspecified
     * makes Room skip that check instead of tripping over a genuinely-omitted default.
     */
    val rawMessageHash: String? = null,
    /**
     * Human-readable capture channel/device (e.g. "SMS", "Google Pay", nearby device name) - null for manual entries.
     * No [ColumnInfo.defaultValue] here on purpose - see [rawMessageHash]'s doc for why.
     */
    val sourceApp: String? = null,
    /** True when ingestion couldn't confidently determine every field (e.g. no merchant found) - surfaced in the UI so the user can fill in the gaps. */
    @ColumnInfo(defaultValue = "0")
    val needsReview: Boolean = false,
    /**
     * The full captured notification/SMS text this txn was created from, if any - kept
     * on the txn itself (not just in `raw_message_records`) so "clearing captured
     * message history" (the dedupe audit trail) never removes a transaction's own
     * ability to show what it was created from. Null for manual entries.
     * No [ColumnInfo.defaultValue] here on purpose - see [rawMessageHash]'s doc for why.
     */
    val sourceMessageBody: String? = null,
    /** Original full payment when [amountMinor] has been reduced to this user's share. */
    val originalAmountMinor: Long? = null,
    /** Stable id shared by every participant; unique locally so replay cannot duplicate a split. */
    val splitGroupId: String? = null,
    /** JSON [com.example.petu.feature.finance.domain.split.SplitInfo] for participant attribution. */
    val splitInfoJson: String? = null,
)
