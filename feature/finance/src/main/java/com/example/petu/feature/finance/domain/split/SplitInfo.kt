package com.example.petu.feature.finance.domain.split

import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.Txn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.UUID

@Serializable
data class SplitPerson(val deviceId: String, val name: String, val photoBase64: String? = null, val amountMinor: Long)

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
        require(UUID.fromString(groupId).toString() == groupId)
        require(originalAmountMinor > 0)
        validateSplitPerson(senderDeviceId, senderName, senderPhotoBase64)
        require(participants.size in 2..8 && participants.map { it.deviceId }.distinct().size == participants.size)
        require(participants.first().deviceId == senderDeviceId)
        var remaining = originalAmountMinor
        participants.forEach { person ->
            validateSplitPerson(person.deviceId, person.name, person.photoBase64)
            require(person.amountMinor > 0 && person.amountMinor <= remaining)
            remaining -= person.amountMinor
        }
        require(remaining == 0L) // Subtraction avoids an overflowing sum accepting a corrupt total.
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
        require(recipientDeviceId != split.senderDeviceId)
        require(transferId == "${split.groupId}:$recipientDeviceId")
        require(split.participants.any { it.deviceId == recipientDeviceId })
        require(merchant.isNotBlank() && merchant.length <= 120 && merchant.none(Char::isISOControl))
        require(Category.entries.any { it.name == category } && currency == "INR")
        require(occurredAtEpochMs in 0..32_503_680_000_000L)
        require(sourceMessageBody == null || sourceMessageBody.length <= 20_000)
    }
    fun digest(): String = MessageDigest.getInstance("SHA-256")
        .digest(splitJson.encodeToString(serializer(), this).toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

private fun validateSplitPerson(deviceId: String, name: String, photoBase64: String?) {
    require(UUID.fromString(deviceId).toString() == deviceId)
    require(name.isNotBlank() && name.length <= 40 && name.none(Char::isISOControl))
    require(photoBase64 == null || photoBase64.length <= com.example.petu.core.datastore.profile.ProfileStore.MAX_PHOTO_BASE64)
}

internal val splitJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
fun Txn.splitInfoOrNull(): SplitInfo? = splitInfoJson?.let { raw ->
    runCatching { splitJson.decodeFromString(SplitInfo.serializer(), raw).also { it.validate() } }.getOrNull()
}
