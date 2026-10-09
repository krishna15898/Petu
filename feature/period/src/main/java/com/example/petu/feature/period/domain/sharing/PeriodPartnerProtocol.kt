package com.example.petu.feature.period.domain.sharing

import com.example.petu.feature.period.data.model.LocalDateSerializer
import com.example.petu.feature.period.data.model.SymptomTag
import java.security.MessageDigest
import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A record's identity is (senderStreamId, key), never an ID in the receiver's own database. */
@Serializable
internal sealed interface PeriodSharedRecord {
    val key: String

    @Serializable
    @SerialName("cycle")
    data class Cycle(
        val sourceId: Long,
        @Serializable(with = LocalDateSerializer::class) val startDate: LocalDate,
        @Serializable(with = LocalDateSerializer::class) val endDate: LocalDate? = null,
    ) : PeriodSharedRecord {
        override val key: String get() = "cycle:$sourceId"
    }

    @Serializable
    @SerialName("symptoms")
    data class Symptoms(
        @Serializable(with = LocalDateSerializer::class) val date: LocalDate,
        val tags: List<SymptomTag>,
        val note: String? = null,
    ) : PeriodSharedRecord {
        override val key: String get() = "symptoms:${date.toEpochDay()}"
    }
}

@Serializable
internal sealed interface PeriodPartnerBody {
    @Serializable @SerialName("invite") data object Invite : PeriodPartnerBody
    @Serializable @SerialName("accept") data object Accept : PeriodPartnerBody
    @Serializable @SerialName("decline") data object Decline : PeriodPartnerBody
    @Serializable @SerialName("unlink") data object Unlink : PeriodPartnerBody

    @Serializable
    @SerialName("consent")
    data class Consent(val revision: Long, val enabled: Boolean) : PeriodPartnerBody

    @Serializable
    @SerialName("upsert")
    data class Upsert(
        val consentRevision: Long,
        val revision: Long,
        val record: PeriodSharedRecord,
    ) : PeriodPartnerBody

    @Serializable
    @SerialName("delete")
    data class Delete(
        val consentRevision: Long,
        val revision: Long,
        val recordKey: String,
    ) : PeriodPartnerBody
}

/**
 * A new accepted link has a fresh UUID. Ended link IDs remain tombstones; approval
 * in the common People directory is never a substitute for accepting this link.
 */
@Serializable
internal data class PeriodPartnerTransfer(
    val version: Int = 1,
    val transferId: String,
    val linkId: String,
    val senderDeviceId: String,
    val recipientDeviceId: String,
    val senderStreamId: String,
    val body: PeriodPartnerBody,
) {
    fun validate() {
        require(version == 1) { "Unsupported Period sharing version." }
        listOf(transferId, linkId, senderDeviceId, recipientDeviceId, senderStreamId).forEach(::requireUuid)
        require(senderDeviceId != recipientDeviceId) { "A partner must be another device." }
        when (val value = body) {
            is PeriodPartnerBody.Consent -> require(value.revision > 0)
            is PeriodPartnerBody.Upsert -> {
                require(value.consentRevision > 0 && value.revision > 0)
                when (val record = value.record) {
                    is PeriodSharedRecord.Cycle -> {
                        require(record.sourceId > 0)
                        require(record.endDate == null || !record.endDate.isBefore(record.startDate))
                    }
                    is PeriodSharedRecord.Symptoms -> {
                        require(record.tags.isNotEmpty() && record.tags.distinct().size == record.tags.size)
                    }
                }
            }
            is PeriodPartnerBody.Delete -> {
                require(value.consentRevision > 0 && value.revision > 0)
                requireRecordKey(value.recordKey)
            }
            else -> Unit
        }
    }

    fun encode(): String {
        validate()
        return periodPartnerJson.encodeToString(serializer(), this).also {
            // Leave room for the encrypted/base64 envelope and peer profile in
            // the common transport's 512 KiB frame. This is a wire limit, not a
            // limit on locally saved notes; a failed share retains the own log.
            require(it.toByteArray(Charsets.UTF_8).size <= MAX_PAYLOAD_BYTES) { "This Period entry is too large to share nearby." }
        }
    }

    fun digest(): String = MessageDigest.getInstance("SHA-256")
        .digest(encode().toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    companion object {
        const val MAX_PAYLOAD_BYTES = 256 * 1024

        fun decode(payload: String): PeriodPartnerTransfer {
            require(payload.toByteArray(Charsets.UTF_8).size <= MAX_PAYLOAD_BYTES)
            return periodPartnerJson.decodeFromString(serializer(), payload).also { it.validate() }
        }
    }
}

private fun requireUuid(value: String) = require(UUID.fromString(value).toString() == value)

private fun requireRecordKey(value: String) {
    when {
        value.startsWith("cycle:") -> {
            val id = value.removePrefix("cycle:").toLongOrNull()
            require(id != null && id > 0 && value == "cycle:$id")
        }
        value.startsWith("symptoms:") -> {
            val epoch = value.removePrefix("symptoms:").toLongOrNull()
            require(epoch != null && value == "symptoms:$epoch")
            LocalDate.ofEpochDay(epoch)
        }
        else -> error("Unknown Period record key.")
    }
}

internal val periodPartnerJson = Json { encodeDefaults = true }
