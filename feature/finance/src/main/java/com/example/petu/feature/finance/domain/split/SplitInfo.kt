package com.example.petu.feature.finance.domain.split

import com.example.petu.feature.finance.data.model.Txn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class SplitPerson(
    val deviceId: String,
    val name: String,
    val photoBase64: String? = null,
    val amountMinor: Long,
)

@Serializable
data class SplitInfo(
    val groupId: String,
    val originalAmountMinor: Long,
    val senderDeviceId: String,
    val senderName: String,
    val senderPhotoBase64: String? = null,
    val participants: List<SplitPerson>,
) {
    fun validate() {
        UUID.fromString(groupId)
        require(originalAmountMinor > 0)
        require(senderDeviceId.isNotBlank() && senderName.isNotBlank())
        require(participants.size in 2..8)
        require(participants.map { it.deviceId }.distinct().size == participants.size)
        require(participants.all { it.amountMinor > 0 && it.deviceId.isNotBlank() && it.name.isNotBlank() })
        require(participants.sumOf { it.amountMinor } == originalAmountMinor)
    }

    fun amountFor(deviceId: String): Long = participants.single { it.deviceId == deviceId }.amountMinor
}

@Serializable
data class SplitTransfer(
    val protocolVersion: Int = 2,
    val transferId: String,
    val recipientDeviceId: String,
    val split: SplitInfo,
    val merchant: String,
    val category: String,
    val occurredAtEpochMs: Long,
    val currency: String,
    val sourceMessageBody: String? = null,
)

internal val splitJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }


fun Txn.splitInfoOrNull(): SplitInfo? =
    splitInfoJson?.let { raw -> runCatching { splitJson.decodeFromString(SplitInfo.serializer(), raw) }.getOrNull() }
