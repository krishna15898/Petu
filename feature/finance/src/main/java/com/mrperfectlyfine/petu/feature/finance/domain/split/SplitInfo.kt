package com.mrperfectlyfine.petu.feature.finance.domain.split

import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import kotlinx.serialization.Serializable
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.UUID

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SplitPerson(
    val deviceId: String,
    val name: String,
    val photoBase64: String? = null,
    val amountMinor: Long,
    /** Retained at zero after removal so revision delivery can clear an older peer share. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val included: Boolean = true,
)

@Serializable
data class SplitRevision(
    val revision: Int,
    val appliedAtEpochMs: Long,
    val participants: List<SplitPerson>,
)

@Serializable
data class SplitInfo(
    val groupId: String,
    val originalAmountMinor: Long,
    val senderDeviceId: String,
    val senderName: String,
    val senderPhotoBase64: String? = null,
    val participants: List<SplitPerson>,
    /** Percent weights when percentage mode was used; null for exact-amount (and legacy) splits. */
    val allocationPercents: List<Int>? = null,
    /** Revision 1 is the initial allocation. Each edit creates a new immutable revision. */
    val revision: Int = 1,
    /** Wall-clock time when the current allocation revision was committed. Zero only for legacy payloads. */
    val appliedAtEpochMs: Long = 0,
    /** Prior allocation revisions, oldest first. Kept in the split payload so both peers see the same audit trail. */
    val editHistory: List<SplitRevision> = emptyList(),
) {
    fun validate() {
        require(UUID.fromString(groupId).toString() == groupId)
        require(originalAmountMinor > 0)
        require(revision >= 1)
        require(appliedAtEpochMs >= 0)
        allocationPercents?.let { percents ->
            require(percents.size == participants.size)
            require(percents.all { it in 0..100 } && percents.sum() == 100)
            require(participants.indices.all { participants[it].included || percents[it] == 0 })
        }
        validateSplitPerson(senderDeviceId, senderName, senderPhotoBase64)
        validateParticipants(participants)
        require(editHistory.size <= 50)
        var previousRevision = 0
        editHistory.forEach { snapshot ->
            require(snapshot.revision in 1 until revision && snapshot.revision > previousRevision)
            require(snapshot.appliedAtEpochMs >= 0)
            validateParticipants(snapshot.participants)
            previousRevision = snapshot.revision
        }
    }

    private fun validateParticipants(value: List<SplitPerson>) {
        require(value.size in 1..15 && value.map { it.deviceId }.distinct().size == value.size)
        require(value.first().deviceId == senderDeviceId)
        require(value.count { it.included && it.deviceId != senderDeviceId } <= 7)
        require(value.any { it.included })
        var remaining = originalAmountMinor
        value.forEach { person ->
            validateSplitPerson(person.deviceId, person.name, person.photoBase64)
            require(person.amountMinor >= 0 && person.amountMinor <= remaining)
            require(person.included || person.amountMinor == 0L)
            remaining -= person.amountMinor
        }
        require(remaining == 0L)
    }

    fun amountFor(deviceId: String): Long = participants.single { it.deviceId == deviceId }.amountMinor

    fun transferIdFor(recipientDeviceId: String): String =
        splitTransferId(groupId, revision, recipientDeviceId)
}

/** Minimal replay watermark; receipts do not duplicate names, photos or edit history. */
@Serializable
data class ReceivedSplitRevision(
    val groupId: String,
    val senderDeviceId: String,
    val participantIds: List<String>,
    val revision: Int,
) {
    fun validate() {
        require(UUID.fromString(groupId).toString() == groupId && revision >= 1)
        require(participantIds.size in 1..15 && participantIds.distinct().size == participantIds.size)
        require(participantIds.first() == senderDeviceId)
        participantIds.forEach { require(UUID.fromString(it).toString() == it) }
    }
    fun transferIdFor(recipientDeviceId: String): String = splitTransferId(groupId, revision, recipientDeviceId)

    companion object {
        fun from(split: SplitInfo) = ReceivedSplitRevision(split.groupId, split.senderDeviceId,
            split.participants.map { it.deviceId }, split.revision)
    }
}

private fun splitTransferId(groupId: String, revision: Int, recipientDeviceId: String): String =
    if (revision == 1) "$groupId:$recipientDeviceId" else "$groupId:r$revision:$recipientDeviceId"

@Serializable
data class SplitTransfer(
    val protocolVersion: Int = 2,
    val transferId: String,
    val recipientDeviceId: String,
    val split: SplitInfo,
    val merchant: String,
    /** Built-in enum name kept wire-compatible with older Petu installs. */
    val category: String,
    /** Optional user-created label; older installs safely ignore this field. */
    val customCategory: String? = null,
    val occurredAtEpochMs: Long,
    val currency: String,
    val sourceMessageBody: String? = null,
    /** Capture/original transaction timestamp; added after split revision support. */
    val originalOccurredAtEpochMs: Long? = null,
) {
    fun validate() {
        require(protocolVersion == 2)
        split.validate()
        require(recipientDeviceId != split.senderDeviceId)
        require(transferId == split.transferIdFor(recipientDeviceId))
        require(split.participants.any { it.deviceId == recipientDeviceId })
        require(merchant.isNotBlank() && merchant.length <= 120 && merchant.none(Char::isISOControl))
        require(Category.entries.any { it.name == category } && currency == "INR")
        require(
            customCategory == null ||
                (customCategory.isNotBlank() && customCategory.length <= 48 && customCategory.none(Char::isISOControl)),
        )
        require(occurredAtEpochMs in 0..32_503_680_000_000L)
        require(originalOccurredAtEpochMs == null || originalOccurredAtEpochMs in 0..32_503_680_000_000L)
        require(sourceMessageBody == null || sourceMessageBody.length <= 20_000)
    }

    fun digest(): String = MessageDigest.getInstance("SHA-256")
        .digest(splitJson.encodeToString(serializer(), this).toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

private fun validateSplitPerson(deviceId: String, name: String, photoBase64: String?) {
    require(UUID.fromString(deviceId).toString() == deviceId)
    require(name.isNotBlank() && name.length <= 40 && name.none(Char::isISOControl))
    require(photoBase64 == null || photoBase64.length <= com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore.MAX_PHOTO_BASE64)
}

internal val splitJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
fun Txn.splitInfoOrNull(): SplitInfo? = splitInfoJson?.let { raw ->
    runCatching { splitJson.decodeFromString(SplitInfo.serializer(), raw).also { it.validate() } }.getOrNull()
}
