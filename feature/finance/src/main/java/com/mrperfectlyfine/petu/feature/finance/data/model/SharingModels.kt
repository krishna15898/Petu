package com.mrperfectlyfine.petu.feature.finance.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "split_outbox", indices = [Index("recipientDeviceId"), Index("groupId")])
data class PendingSplit(
    @PrimaryKey val transferId: String,
    val groupId: String,
    val recipientDeviceId: String,
    val payloadJson: String,
    val status: String = "PENDING",
    val attempts: Int = 0,
    val nextAttemptAt: Long = 0,
    val lastError: String? = null,
)

@Serializable
@Entity(tableName = "split_receipts")
data class ReceivedSplit(
    @PrimaryKey val transferId: String,
    /** Zero for an acknowledged update that intentionally created no ledger row. */
    val txnId: Long,
    val receivedAt: Long,
    val payloadDigest: String? = null,
    /** Received revision metadata survives ledger deletion and first-seen removal. */
    val revisionJson: String? = null,
)
