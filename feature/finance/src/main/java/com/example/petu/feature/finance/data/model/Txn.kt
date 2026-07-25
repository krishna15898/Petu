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
    indices = [Index("accountId"), Index("occurredAt"), Index("category")],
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
    /** Set for ingestion-derived txns; anchors dedup back to the originating RawMessageRecord. */
    val rawMessageHash: String? = null,
)
