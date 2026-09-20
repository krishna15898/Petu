package com.example.petu.feature.finance.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "saved_people")
data class SavedPerson(
    @PrimaryKey val deviceId: String,
    val profileName: String,
    val nickname: String = "",
    val photoBase64: String? = null,
    val isSaved: Boolean = false,
    val lastSeenAt: Long = 0,
) {
    val displayName: String get() = nickname.ifBlank { profileName }
}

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

/** A receipt survives deletion of its transaction, so retries cannot resurrect it. */
@Serializable
@Entity(tableName = "split_receipts")
data class ReceivedSplit(
    @PrimaryKey val transferId: String,
    val txnId: Long,
    val receivedAt: Long,
    /** Null only for a receipt from the provisional v5 build. */
    val payloadDigest: String? = null,
)
