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
    /** Pinned install public key. Null only for people saved by pre-v3 sharing builds. */
    val publicKey: String? = null,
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

@Serializable
@Entity(tableName = "split_receipts")
data class ReceivedSplit(
    @PrimaryKey val transferId: String,
    val txnId: Long,
    val receivedAt: Long,
    val payloadDigest: String? = null,
)
