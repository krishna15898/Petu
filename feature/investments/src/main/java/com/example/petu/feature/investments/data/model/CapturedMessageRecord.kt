package com.example.petu.feature.investments.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * A captured notification/SMS body, kept for audit/reparse and for the
 * cross-source dedupe check on the additive (invested-total) path - mirrors
 * finance's `RawMessageRecord`. [body] never leaves the device.
 * [appliedAmountMinor] is set only for an applied [ParsedInvestmentMessage.InstrumentPurchase]
 * (the additive path) - null for an applied balance overwrite, since overwriting the
 * same figure twice is already naturally idempotent and doesn't need a dedupe check.
 */
@Serializable
@Entity(
    tableName = "captured_message_records",
    indices = [Index("contentHash", unique = true), Index("status")],
)
data class CapturedMessageRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: String,
    val sender: String,
    val body: String,
    @Serializable(with = InstantSerializer::class) val postedAt: Instant,
    val contentHash: String,
    val resultingOwnerType: OwnerType? = null,
    val resultingOwnerId: Long? = null,
    val appliedAmountMinor: Long? = null,
    val status: CapturedMessageStatus = CapturedMessageStatus.PENDING_MATCH,
)
