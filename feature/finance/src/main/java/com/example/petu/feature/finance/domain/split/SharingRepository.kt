package com.example.petu.feature.finance.domain.split

import androidx.room.withTransaction
import com.example.petu.core.datastore.profile.LocalProfile
import com.example.petu.core.datastore.profile.ProfileStore
import com.example.petu.feature.finance.data.db.FinanceDatabase
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.PendingSplit
import com.example.petu.feature.finance.data.model.ReceivedSplit
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.domain.parsing.MerchantNormalizer
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class SplitQueueResult(
    val txnId: Long,
    val groupId: String,
    val selfAmountMinor: Long,
)

data class ReceiveSplitResult(
    val transferId: String,
    val created: Boolean,
)

@Singleton
class SharingRepository @Inject constructor(
    private val db: FinanceDatabase,
    private val profiles: ProfileStore,
) {
    private val dao get() = db.sharingDao()

    val people: Flow<List<SavedPerson>> = dao.observePeople()
    val outbox: Flow<List<PendingSplit>> = dao.observeOutbox()

    suspend fun remember(profile: NearbyProfile) {
        profile.validate()
        db.withTransaction {
            val existing = dao.person(profile.deviceId)
            dao.upsertPerson(
                if (existing == null) {
                    SavedPerson(
                        deviceId = profile.deviceId,
                        profileName = profile.name,
                        photoBase64 = profile.photoBase64,
                        lastSeenAt = System.currentTimeMillis(),
                    )
                } else {
                    existing.copy(
                        profileName = profile.name,
                        photoBase64 = profile.photoBase64,
                        lastSeenAt = System.currentTimeMillis(),
                    )
                },
            )
        }
    }

    suspend fun savePerson(deviceId: String, nickname: String) {
        val cleaned = nickname.trim()
        require(cleaned.length <= 40 && cleaned.none(Char::isISOControl))
        check(dao.savePerson(deviceId, cleaned) == 1)
    }

    suspend fun forgetPerson(deviceId: String) = dao.forgetPerson(deviceId)

    suspend fun retryPending() = dao.retryAll()

    suspend fun hasPending(): Boolean = dao.pendingCount() > 0

    suspend fun queueSplit(
        input: Txn,
        recipientIds: List<String>,
        customPercents: List<Int>? = null,
    ): SplitQueueResult {
        require(input.direction == Direction.DEBIT)
        require(input.splitGroupId == null)
        require(recipientIds.isNotEmpty() && recipientIds.distinct().size == recipientIds.size)
        val local = profiles.snapshot()
        val self = local.toNearbyProfile()
        val recipients = recipientIds.map { id ->
            val person = checkNotNull(dao.person(id)) { "Save this person before splitting." }
            check(person.isSaved) { "Save this person before splitting." }
            person
        }
        val participantCount = recipients.size + 1
        val amounts = if (customPercents == null) {
            equalSplitAmounts(input.amountMinor, participantCount)
        } else {
            require(customPercents.size == participantCount && customPercents.sum() == 100)
            allocateWeightedAmounts(input.amountMinor, customPercents)
        }
        val groupId = UUID.randomUUID().toString()
        val splitInfo = SplitInfo(
            groupId = groupId,
            originalAmountMinor = input.amountMinor,
            senderDeviceId = self.deviceId,
            senderName = self.name,
            senderPhotoBase64 = self.photoBase64,
            participants = listOf(
                SplitPerson(self.deviceId, self.name, self.photoBase64, amounts.first()),
            ) + recipients.mapIndexed { index, person ->
                SplitPerson(
                    deviceId = person.deviceId,
                    // Nicknames are private to the sender; transmit the peer's own
                    // profile name so another participant never receives a private alias.
                    name = person.profileName,
                    photoBase64 = person.photoBase64,
                    amountMinor = amounts[index + 1],
                )
            },
        )
        splitInfo.validate()
        val infoJson = splitJson.encodeToString(SplitInfo.serializer(), splitInfo)
        return db.withTransaction {
            if (input.id != 0L) {
                val current = checkNotNull(db.txnDao().getById(input.id))
                check(current.splitGroupId == null) { "This transaction is already split." }
            }
            val txnId = db.txnDao().upsert(
                input.copy(
                    amountMinor = amounts.first(),
                    originalAmountMinor = input.amountMinor,
                    splitGroupId = groupId,
                    splitInfoJson = infoJson,
                    needsReview = false,
                ),
            )
            val pending = recipients.map { person ->
                val transferId = "$groupId:${person.deviceId}"
                val transfer = SplitTransfer(
                    transferId = transferId,
                    recipientDeviceId = person.deviceId,
                    split = splitInfo,
                    merchant = input.merchant,
                    category = input.category.name,
                    occurredAtEpochMs = input.occurredAt.toEpochMilli(),
                    currency = input.currency,
                    sourceMessageBody = input.sourceMessageBody,
                )
                PendingSplit(
                    transferId = transferId,
                    groupId = groupId,
                    recipientDeviceId = person.deviceId,
                    payloadJson = splitJson.encodeToString(SplitTransfer.serializer(), transfer),
                )
            }
            dao.insertPending(pending)
            SplitQueueResult(txnId, groupId, amounts.first())
        }
    }

    suspend fun receiveSplit(sender: NearbyProfile, transfer: SplitTransfer): ReceiveSplitResult = db.withTransaction {
        sender.validate()
        require(transfer.protocolVersion == 2)
        val localDeviceId = profiles.snapshot().deviceId
        require(transfer.recipientDeviceId == localDeviceId)
        transfer.split.validate()
        require(transfer.split.senderDeviceId == sender.deviceId)
        require(transfer.transferId == "${transfer.split.groupId}:${transfer.recipientDeviceId}")
        val existingReceipt = dao.receipt(transfer.transferId)
        if (existingReceipt != null) return@withTransaction ReceiveSplitResult(transfer.transferId, false)

        val existingTxn = db.txnDao().getAllSnapshot().firstOrNull { it.splitGroupId == transfer.split.groupId }
        if (existingTxn != null) {
            dao.insertReceipt(ReceivedSplit(transfer.transferId, existingTxn.id, System.currentTimeMillis()))
            return@withTransaction ReceiveSplitResult(transfer.transferId, false)
        }

        val share = transfer.split.amountFor(transfer.recipientDeviceId)
        val txnId = db.txnDao().upsert(
            Txn(
                amountMinor = share,
                originalAmountMinor = transfer.split.originalAmountMinor,
                splitGroupId = transfer.split.groupId,
                splitInfoJson = splitJson.encodeToString(SplitInfo.serializer(), transfer.split),
                direction = Direction.DEBIT,
                merchant = transfer.merchant.trim(),
                merchantNormalized = MerchantNormalizer.normalize(transfer.merchant),
                category = Category.entries.first { it.name == transfer.category },
                categorySource = CategorySource.USER,
                occurredAt = Instant.ofEpochMilli(transfer.occurredAtEpochMs),
                currency = transfer.currency,
                note = null,
                source = TxnSource.NEARBY_SPLIT,
                sourceApp = sender.name,
                rawMessageHash = "nearby-split:${transfer.transferId}",
                sourceMessageBody = transfer.sourceMessageBody,
                needsReview = false,
            ),
        )
        dao.insertReceipt(ReceivedSplit(transfer.transferId, txnId, System.currentTimeMillis()))
        ReceiveSplitResult(transfer.transferId, true)
    }

    suspend fun dueFor(deviceId: String): List<PendingSplit> =
        dao.due(deviceId, System.currentTimeMillis())

    suspend fun markDelivered(transferId: String) = dao.markDelivered(transferId)

    suspend fun markFailed(transferId: String) {
        val current = dao.pending(transferId) ?: return
        val delay = minOf(5 * 60_000L, 5_000L * (1L shl current.attempts.coerceAtMost(6)))
        val personName = dao.person(current.recipientDeviceId)?.displayName ?: "saved person"
        dao.markFailed(
            transferId = transferId,
            nextAttemptAt = System.currentTimeMillis() + delay,
            error = "Waiting for $personName to reconnect",
        )
    }
}

@kotlinx.serialization.Serializable
data class NearbyProfile(
    val deviceId: String,
    val name: String,
    val photoBase64: String? = null,
) {
    fun validate() {
        require(deviceId.length in 1..80 && deviceId.none(Char::isISOControl))
        require(name.isNotBlank() && name.length <= 40 && name.none(Char::isISOControl))
        require(photoBase64 == null || photoBase64.length <= ProfileStore.MAX_PHOTO_BASE64)
    }
}

fun LocalProfile.toNearbyProfile() = NearbyProfile(deviceId, name, photoBase64)
