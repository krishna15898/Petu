package com.mrperfectlyfine.petu.feature.period.data.model

import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** Ended and declined links are durable tombstones, not removable active consent. */
@Serializable
@Entity(tableName = "period_partner_links")
data class PeriodPartnerLink(
    @PrimaryKey val linkId: String,
    val localDeviceId: String,
    val peerDeviceId: String,
    val peerName: String,
    val peerPublicKey: String,
    val localStreamId: String,
    val peerStreamId: String? = null,
    val status: String,
    val localSharing: Boolean = false,
    val localConsentRevision: Long = 0,
    val remoteSharing: Boolean = false,
    val remoteConsentRevision: Long = 0,
    val nextDataRevision: Long = 0,
) {
    @get:Ignore
    val isActive: Boolean get() = status !in listOf(ENDED, DECLINED)

    companion object {
        const val OUTGOING = "OUTGOING"
        const val INCOMING = "INCOMING"
        const val ACCEPTED = "ACCEPTED"
        const val NEEDS_RELINK = "NEEDS_RELINK"
        const val DISCONNECTED = "DISCONNECTED"
        const val ENDED = "ENDED"
        const val DECLINED = "DECLINED"
        val statuses = setOf(OUTGOING, INCOMING, ACCEPTED, NEEDS_RELINK, DISCONNECTED, ENDED, DECLINED)
    }
}

/** A partner's rows never enter personal cycle/symptom tables or estimates. */
@Serializable
@Entity(tableName = "period_partner_records", primaryKeys = ["linkId", "recordKey"])
data class PeriodPartnerRecord(
    val linkId: String,
    val recordKey: String,
    val revision: Long,
    val contentJson: String?, // null is a delete tombstone
)

@Serializable
@Entity(tableName = "period_partner_sent", primaryKeys = ["linkId", "recordKey"])
data class PeriodPartnerSentRecord(
    val linkId: String,
    val recordKey: String,
    val consentRevision: Long,
    val contentJson: String?,
    val error: String? = null,
)

@Serializable
@Entity(tableName = "period_partner_outbox")
data class PeriodPartnerDelivery(
    @PrimaryKey val transferId: String,
    val linkId: String,
    val senderDeviceId: String,
    val recipientDeviceId: String,
    val payloadJson: String,
    val queueOrder: Long,
    val status: String = PENDING,
    val error: String? = null,
) {
    companion object {
        const val PENDING = "PENDING"
        const val FAILED = "FAILED"
        const val DELIVERED = "DELIVERED"
    }
}

@Serializable
@Entity(tableName = "period_partner_receipts")
data class PeriodPartnerReceipt(
    @PrimaryKey val transferId: String,
    val linkId: String,
    val digest: String,
)

@Serializable
data class PeriodPartnerBackup(
    val links: List<PeriodPartnerLink> = emptyList(),
    val records: List<PeriodPartnerRecord> = emptyList(),
    val sent: List<PeriodPartnerSentRecord> = emptyList(),
    val outbox: List<PeriodPartnerDelivery> = emptyList(),
    val receipts: List<PeriodPartnerReceipt> = emptyList(),
    val installationId: String? = null,
)
