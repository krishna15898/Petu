package com.example.petu.feature.finance.domain.split

import com.example.petu.feature.finance.data.model.Category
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
        require(senderDeviceId.length in 1..80 && senderDeviceId.none(Char::isISOControl))
        require(senderName.isNotBlank() && senderName.length <= 40 && senderName.none(Char::isISOControl))
        require(senderPhotoBase64 == null || senderPhotoBase64.length <= 32_768)
        require(participants.size in 2..8)
        require(participants.map { it.deviceId }.distinct().size == participants.size)
        require(participants.all {
            it.amountMinor > 0 &&
                it.deviceId.length in 1..80 &&
                it.deviceId.none(Char::isISOControl) &&
                it.name.isNotBlank() &&
                it.name.length <= 40 &&
                it.name.none(Char::isISOControl) &&
                (it.photoBase64 == null || it.photoBase64.length <= 32_768)
        })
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
) {
    fun validate() {
        require(protocolVersion == 2)
        split.validate()
        require(recipientDeviceId.length in 1..80 && recipientDeviceId.none(Char::isISOControl))
        require(transferId == "${split.groupId}:$recipientDeviceId")
        require(split.participants.any { it.deviceId == recipientDeviceId })
        require(merchant.isNotBlank() && merchant.length <= 120 && merchant.none(Char::isISOControl))
        require(Category.entries.any { it.name == category })
        require(currency == "INR")
        require(occurredAtEpochMs in 0..32_503_680_000_000L)
        require(sourceMessageBody == null || sourceMessageBody.length <= 20_000)
    }
}

internal val splitJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }


fun Txn.splitInfoOrNull(): SplitInfo? =
    splitInfoJson?.let { raw -> runCatching { splitJson.decodeFromString(SplitInfo.serializer(), raw) }.getOrNull() }
