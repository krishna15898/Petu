package com.example.petu.feature.finance.domain.split

import androidx.room.withTransaction
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.datastore.profile.ProfileStore
import com.example.petu.core.sharing.data.model.NearbyProfile
import com.example.petu.core.sharing.data.model.SavedPerson
import com.example.petu.core.sharing.domain.PeopleRepository
import com.example.petu.feature.finance.data.db.FinanceDatabase
import com.example.petu.feature.finance.data.model.*
import com.example.petu.feature.finance.domain.parsing.MerchantNormalizer
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class SplitQueueResult(val txnId: Long, val groupId: String, val selfAmountMinor: Long)
data class ReceiveSplitResult(val transferId: String, val created: Boolean, val accepted: Boolean = true)

@Singleton
class SharingRepository @Inject constructor(
    private val db: FinanceDatabase,
    private val profiles: ProfileStore,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val peopleRepository: PeopleRepository,
    private val stateGate: BackupStateGate,
) {
    private val dao get() = db.sharingDao()
    val people: Flow<List<SavedPerson>> = peopleRepository.people
    val outbox: Flow<List<PendingSplit>> = dao.observeOutbox()

    // Split callers share the common directory; Finance owns no peer policy.
    suspend fun remember(profile: NearbyProfile) = peopleRepository.remember(profile)
    suspend fun savedPerson(deviceId: String): SavedPerson? = peopleRepository.savedPerson(deviceId)
    suspend fun savePerson(deviceId: String, nickname: String) = peopleRepository.savePerson(deviceId, nickname)
    suspend fun forgetPerson(deviceId: String) = peopleRepository.forgetPerson(deviceId)

    suspend fun retryPending() = stateGate.withStableState {
        dao.retryAll()
        autoBackupScheduler.requestBackup()
    }
    suspend fun hasPending(): Boolean = dao.pendingCount() > 0
    suspend fun findSplit(groupId: String): Txn? = dao.txnForGroup(groupId)

    suspend fun queueSplit(
        input: Txn,
        recipientIds: List<String>,
        customPercents: List<Int>? = null,
        customAmountsMinor: List<Long>? = null,
        operationId: String = UUID.randomUUID().toString(),
    ): SplitQueueResult = stateGate.withStableState {
        require(input.direction == Direction.DEBIT && input.currency == "INR" && input.source != TxnSource.NEARBY_SPLIT)
        require(customPercents == null || customAmountsMinor == null) { "Choose percentages or amounts, not both." }
        require(input.splitGroupId == null && recipientIds.size in 1..7 && recipientIds.distinct().size == recipientIds.size)
        val self = profiles.snapshot()
        require(self.deviceId !in recipientIds)
        require(UUID.fromString(operationId).toString() == operationId)
        val result = db.withTransaction {
            val existingOperation = dao.txnForGroup(operationId)
            if (existingOperation != null) {
                val info = checkNotNull(existingOperation.splitInfoOrNull())
                check(
                    info.senderDeviceId == self.deviceId &&
                        info.originalAmountMinor == input.amountMinor &&
                        info.participants.drop(1).map { it.deviceId } == recipientIds,
                ) { "Conflicting split operation." }
                return@withTransaction SplitQueueResult(existingOperation.id, operationId, existingOperation.amountMinor)
            }
            if (input.id != 0L) {
                val latest = checkNotNull(db.txnDao().getById(input.id)) { "This transaction was deleted." }
                check(latest.splitGroupId == null) { "This transaction is already split." }
            }
            val recipients = recipientIds.map { id ->
                checkNotNull(peopleRepository.person(id)).also {
                    check(it.isSaved) { "Save this person before splitting." }
                    check(!it.publicKey.isNullOrBlank()) { "Reconnect and re-save this person to enable secure sharing." }
                }
            }
            val amounts = when {
                customAmountsMinor != null -> {
                    requireExactSplitAmounts(input.amountMinor, customAmountsMinor, recipients.size + 1)
                    customAmountsMinor
                }
                customPercents == null -> equalSplitAmounts(input.amountMinor, recipients.size + 1)
                else -> {
                    require(customPercents.size == recipients.size + 1 && customPercents.all { it in 0..100 } && customPercents.sum() == 100)
                    allocateWeightedAmounts(input.amountMinor, customPercents)
                }
            }
            val info = SplitInfo(
                groupId = operationId,
                originalAmountMinor = input.amountMinor,
                senderDeviceId = self.deviceId,
                senderName = self.name,
                senderPhotoBase64 = self.photoBase64,
                participants = listOf(SplitPerson(self.deviceId, self.name, self.photoBase64, amounts.first())) +
                    recipients.mapIndexed { index, person ->
                        SplitPerson(person.deviceId, person.profileName, person.photoBase64, amounts[index + 1])
                    },
                allocationPercents = when {
                    customAmountsMinor != null -> null
                    customPercents != null -> customPercents
                    else -> equalSplitPercentages(recipients.size + 1)
                },
                revision = 1,
                appliedAtEpochMs = System.currentTimeMillis(),
            )
            info.validate()
            val pending = recipients.map { person ->
                val transfer = SplitTransfer(
                    transferId = info.transferIdFor(person.deviceId),
                    recipientDeviceId = person.deviceId,
                    split = info,
                    merchant = input.merchant.trim(),
                    category = input.category.name,
                    customCategory = input.customCategory,
                    occurredAtEpochMs = input.occurredAt.toEpochMilli(),
                    currency = input.currency,
                    sourceMessageBody = input.sourceMessageBody?.take(20_000),
                    originalOccurredAtEpochMs = input.originalOccurredAtEpochMs ?: input.occurredAt.toEpochMilli(),
                ).also { it.validate() }
                PendingSplit(
                    transfer.transferId,
                    operationId,
                    person.deviceId,
                    splitJson.encodeToString(SplitTransfer.serializer(), transfer),
                )
            }
            val txnId = db.txnDao().upsert(
                input.copy(
                    amountMinor = amounts.first(),
                    originalAmountMinor = input.amountMinor,
                    splitGroupId = operationId,
                    splitInfoJson = splitJson.encodeToString(SplitInfo.serializer(), info),
                    originalOccurredAtEpochMs = input.originalOccurredAtEpochMs ?: input.occurredAt.toEpochMilli(),
                    needsReview = false,
                ),
            )
            dao.insertPending(pending)
            SplitQueueResult(txnId, operationId, amounts.first())
        }
        autoBackupScheduler.requestBackup()
        result
    }

    suspend fun editSplit(
        input: Txn,
        customPercents: List<Int>? = null,
        customAmountsMinor: List<Long>? = null,
        includedParticipantIds: Set<String>? = null,
    ): SplitQueueResult = stateGate.withStableState {
        require(input.id != 0L && input.source != TxnSource.NEARBY_SPLIT)
        require((customPercents == null) != (customAmountsMinor == null)) { "Choose percentages or amounts." }
        val self = profiles.snapshot()
        val result = db.withTransaction {
            val latest = checkNotNull(db.txnDao().getById(input.id)) { "This transaction was deleted." }
            val current = checkNotNull(latest.splitInfoOrNull()) { "This transaction is not split." }
            require(current.senderDeviceId == self.deviceId && latest.splitGroupId == current.groupId)
            val includedIds = includedParticipantIds ?: current.participants.filter { it.included }.map { it.deviceId }.toSet()
            require(includedIds.isNotEmpty() && includedIds.all { id -> current.participants.any { it.deviceId == id } })

            val amounts = if (customAmountsMinor != null) {
                requireExactSplitAmounts(current.originalAmountMinor, customAmountsMinor, current.participants.size)
                customAmountsMinor
            } else {
                val percents = checkNotNull(customPercents)
                require(percents.size == current.participants.size)
                require(percents.all { it in 0..100 } && percents.sum() == 100)
                require(current.participants.indices.all { current.participants[it].deviceId in includedIds || percents[it] == 0 })
                allocateWeightedAmounts(current.originalAmountMinor, percents)
            }
            require(current.participants.indices.all { current.participants[it].deviceId in includedIds || amounts[it] == 0L })
            val inclusionChanged = current.participants.any { it.included != (it.deviceId in includedIds) }
            require(amounts != current.participants.map { it.amountMinor } || inclusionChanged || customPercents != current.allocationPercents) { "Split is unchanged." }

            val priorAppliedAt = current.appliedAtEpochMs.takeIf { it > 0 }
                ?: latest.originalOccurredAtEpochMs
                ?: latest.occurredAt.toEpochMilli()
            val priorRevision = SplitRevision(
                revision = current.revision,
                appliedAtEpochMs = priorAppliedAt,
                participants = current.participants,
            )
            val updatedInfo = current.copy(
                participants = current.participants.mapIndexed { index, person ->
                    person.copy(amountMinor = amounts[index], included = person.deviceId in includedIds)
                },
                allocationPercents = customPercents,
                revision = current.revision + 1,
                appliedAtEpochMs = System.currentTimeMillis(),
                editHistory = (current.editHistory + priorRevision).takeLast(50),
            ).also { it.validate() }

            val updatedTxn = input.copy(
                id = latest.id,
                amountMinor = amounts.first(),
                originalAmountMinor = current.originalAmountMinor,
                splitGroupId = current.groupId,
                splitInfoJson = splitJson.encodeToString(SplitInfo.serializer(), updatedInfo),
                originalOccurredAtEpochMs = latest.originalOccurredAtEpochMs ?: latest.occurredAt.toEpochMilli(),
                needsReview = false,
            )
            db.txnDao().upsert(updatedTxn)

            // Send removal once, then stop sharing later edits with excluded people.
            // Preserve their pending/failed revocation rather than reviving or rewriting it.
            val recipients = updatedInfo.participants.drop(1).filterIndexed { index, person ->
                person.included || current.participants[index + 1].included
            }
            dao.deletePendingForRecipients(current.groupId, recipients.map { it.deviceId })
            val pending = recipients.map { person ->
                val transfer = SplitTransfer(
                    transferId = updatedInfo.transferIdFor(person.deviceId),
                    recipientDeviceId = person.deviceId,
                    split = updatedInfo,
                    merchant = updatedTxn.merchant.trim(),
                    category = updatedTxn.category.name,
                    customCategory = updatedTxn.customCategory,
                    occurredAtEpochMs = updatedTxn.occurredAt.toEpochMilli(),
                    currency = updatedTxn.currency,
                    sourceMessageBody = updatedTxn.sourceMessageBody?.take(20_000),
                    originalOccurredAtEpochMs = updatedTxn.originalOccurredAtEpochMs
                        ?: updatedTxn.occurredAt.toEpochMilli(),
                ).also { it.validate() }
                PendingSplit(
                    transferId = transfer.transferId,
                    groupId = current.groupId,
                    recipientDeviceId = person.deviceId,
                    payloadJson = splitJson.encodeToString(SplitTransfer.serializer(), transfer),
                )
            }
            dao.insertPending(pending)
            SplitQueueResult(updatedTxn.id, current.groupId, amounts.first())
        }
        autoBackupScheduler.requestBackup()
        result
    }

    private fun requireExactSplitAmounts(totalMinor: Long, amounts: List<Long>, participantCount: Int) {
        require(amounts.size == participantCount)
        require(amounts.all { it >= 0 && it <= totalMinor })
        val exactTotal = runCatching {
            amounts.fold(0L) { subtotal, amount -> Math.addExact(subtotal, amount) }
        }.getOrNull()
        require(exactTotal == totalMinor) { "Split amounts must add up to the original expense." }
    }

    suspend fun refreshPendingSplitMetadata(txn: Txn) = stateGate.withStableState {
        val groupId = txn.splitGroupId ?: return@withStableState
        if (txn.source == TxnSource.NEARBY_SPLIT) return@withStableState
        val info = txn.splitInfoOrNull() ?: return@withStableState

        var changed = false
        db.withTransaction {
            dao.outboxSnapshot()
                // Once a transfer has been attempted, the recipient may already have
                // committed that transfer and only the ACK may be missing. Changing
                // the payload under the same stable transferId would then create a
                // conflicting replay. Only never-attempted offline deliveries may
                // inherit later sender metadata edits.
                .filter { it.groupId == groupId && it.status == "PENDING" && it.attempts == 0 }
                .forEach { item ->
                    val transfer = splitJson.decodeFromString(SplitTransfer.serializer(), item.payloadJson)
                    if (transfer.split.revision != info.revision ||
                        info.participants.none { it.deviceId == item.recipientDeviceId && it.included }
                    ) return@forEach
                    val updated = transfer.copy(
                        split = info,
                        merchant = txn.merchant.trim(),
                        category = txn.category.name,
                        customCategory = txn.customCategory,
                        occurredAtEpochMs = txn.occurredAt.toEpochMilli(),
                        currency = txn.currency,
                        sourceMessageBody = txn.sourceMessageBody?.take(20_000),
                        originalOccurredAtEpochMs = txn.originalOccurredAtEpochMs ?: txn.occurredAt.toEpochMilli(),
                    ).also { it.validate() }
                    val payload = splitJson.encodeToString(SplitTransfer.serializer(), updated)
                    if (payload != item.payloadJson) {
                        dao.upsertPending(item.copy(payloadJson = payload, nextAttemptAt = 0, lastError = null))
                        changed = true
                    }
                }
        }
        if (changed) autoBackupScheduler.requestBackup()
    }

    suspend fun receiveSplit(sender: NearbyProfile, transfer: SplitTransfer): ReceiveSplitResult = stateGate.withStableState {
        sender.validate()
        transfer.validate()
        val local = profiles.snapshot()
        require(local.nearbyEnabled && transfer.recipientDeviceId == local.deviceId)
        require(sender.deviceId == transfer.split.senderDeviceId && sender.deviceId != local.deviceId)
        val digest = transfer.digest()
        val receivedBuiltInCategory = Category.valueOf(transfer.category)
        val receivedCustomCategory = transfer.customCategory
            ?.let(::normalizeCustomCategoryLabel)
            ?.takeIf { it.isNotBlank() }
        val result = db.withTransaction {
            dao.receipt(transfer.transferId)?.let { receipt ->
                receipt.revisionJson?.let { raw ->
                    val known = splitJson.decodeFromString(ReceivedSplitRevision.serializer(), raw).also { it.validate() }
                    require(known.groupId == transfer.split.groupId && known.senderDeviceId == sender.deviceId &&
                        known.revision == transfer.split.revision && known.participantIds == transfer.split.participants.map { it.deviceId }
                    ) { "Conflicting replay." }
                }
                require(receipt.payloadDigest == null || receipt.payloadDigest == digest) { "Conflicting replay." }
                if (receipt.payloadDigest == null) dao.updateReceipt(receipt.copy(payloadDigest = digest))
                return@withTransaction ReceiveSplitResult(transfer.transferId, created = false)
            }

            val approved = peopleRepository.person(sender.deviceId)
            if (approved?.isSaved != true || approved.publicKey == null || approved.publicKey != sender.publicKey) {
                return@withTransaction ReceiveSplitResult(transfer.transferId, created = false, accepted = false)
            }

            val existing = dao.txnForGroup(transfer.split.groupId)
            val infoJson = splitJson.encodeToString(SplitInfo.serializer(), transfer.split)
            val revisionJson = splitJson.encodeToString(ReceivedSplitRevision.serializer(), ReceivedSplitRevision.from(transfer.split))
            val latestReceived = dao.revisionsForGroup("${transfer.split.groupId}:%")
                .map { splitJson.decodeFromString(ReceivedSplitRevision.serializer(), checkNotNull(it.revisionJson)).also { revision -> revision.validate() } }
                .maxByOrNull { it.revision }
            latestReceived?.let { prior ->
                require(prior.senderDeviceId == sender.deviceId &&
                    prior.participantIds == transfer.split.participants.map { it.deviceId }
                ) { "Conflicting expense." }
            }
            if (existing == null && (
                    transfer.split.participants.none { it.deviceId == local.deviceId && it.included } ||
                        (latestReceived != null && transfer.split.revision <= latestReceived.revision)
                    )) {
                // Acknowledge without creating an expense. Retain the revision so a
                // delayed original cannot recreate a split that was already removed.
                dao.insertReceipt(ReceivedSplit(transfer.transferId, 0L, System.currentTimeMillis(), digest, revisionJson))
                return@withTransaction ReceiveSplitResult(transfer.transferId, created = false)
            }
            if (existing != null) {
                require(existing.source == TxnSource.NEARBY_SPLIT) { "Conflicting expense." }
                val existingInfo = checkNotNull(existing.splitInfoOrNull()) { "Conflicting expense." }
                require(
                    existingInfo.senderDeviceId == transfer.split.senderDeviceId &&
                        existingInfo.participants.map { it.deviceId } == transfer.split.participants.map { it.deviceId },
                ) { "Conflicting expense." }

                when {
                    transfer.split.revision < maxOf(existingInfo.revision, latestReceived?.revision ?: 0) -> Unit
                    transfer.split.revision == existingInfo.revision -> {
                        require(existing.splitInfoJson == infoJson) { "Conflicting replay." }
                    }
                    else -> {
                        db.txnDao().upsert(
                            existing.copy(
                                amountMinor = transfer.split.amountFor(local.deviceId),
                                originalAmountMinor = transfer.split.originalAmountMinor,
                                splitInfoJson = infoJson,
                                merchant = transfer.merchant.trim(),
                                merchantNormalized = MerchantNormalizer.normalize(transfer.merchant),
                                category = receivedBuiltInCategory,
                    customCategory = receivedCustomCategory,
                                categorySource = CategorySource.USER,
                                occurredAt = Instant.ofEpochMilli(transfer.occurredAtEpochMs),
                                originalOccurredAtEpochMs = existing.originalOccurredAtEpochMs
                                    ?: transfer.originalOccurredAtEpochMs
                                    ?: transfer.occurredAtEpochMs,
                                sourceMessageBody = transfer.sourceMessageBody,
                            ),
                        )
                    }
                }
                dao.insertReceipt(ReceivedSplit(transfer.transferId, existing.id, System.currentTimeMillis(), digest, revisionJson))
                return@withTransaction ReceiveSplitResult(transfer.transferId, created = false)
            }
            val txnId = db.txnDao().upsert(
                Txn(
                    amountMinor = transfer.split.amountFor(local.deviceId),
                    originalAmountMinor = transfer.split.originalAmountMinor,
                    splitGroupId = transfer.split.groupId,
                    splitInfoJson = infoJson,
                    direction = Direction.DEBIT,
                    merchant = transfer.merchant.trim(),
                    merchantNormalized = MerchantNormalizer.normalize(transfer.merchant),
                    category = receivedBuiltInCategory,
                                customCategory = receivedCustomCategory,
                    categorySource = CategorySource.USER,
                    occurredAt = Instant.ofEpochMilli(transfer.occurredAtEpochMs),
                    originalOccurredAtEpochMs = transfer.originalOccurredAtEpochMs ?: transfer.occurredAtEpochMs,
                    currency = transfer.currency,
                    source = TxnSource.NEARBY_SPLIT,
                    sourceApp = transfer.split.senderName,
                    rawMessageHash = "nearby-split:${transfer.transferId}",
                    sourceMessageBody = transfer.sourceMessageBody,
                ),
            )
            dao.insertReceipt(ReceivedSplit(transfer.transferId, txnId, System.currentTimeMillis(), digest, revisionJson))
            ReceiveSplitResult(transfer.transferId, created = true)
        }
        if (result.accepted) autoBackupScheduler.requestBackup()
        result
    }

    suspend fun dueFor(deviceId: String): List<PendingSplit> = dao.due(deviceId, System.currentTimeMillis())
    suspend fun pendingSplit(transferId: String): PendingSplit? = dao.pending(transferId)
    suspend fun markDelivered(transferId: String) = stateGate.withStableState {
        dao.markDelivered(transferId)
        autoBackupScheduler.requestBackup()
    }

    suspend fun markFailed(transferId: String, waitingForApproval: Boolean = false) = stateGate.withStableState {
        val current = dao.pending(transferId) ?: return@withStableState
        val name = peopleRepository.person(current.recipientDeviceId)?.displayName ?: "saved person"
        dao.markFailed(
            transferId,
            0,
            if (waitingForApproval) "Ask $name to reconnect and save your profile again, then retry."
            else "Couldn't send to $name. Retry when they are nearby.",
        )
        autoBackupScheduler.requestBackup()
    }

    suspend fun blockForeignDelivery(item: PendingSplit) = stateGate.withStableState {
        dao.upsertPending(
            item.copy(
                status = "NEEDS_REPAIR",
                lastError = "Restored from another device. Reconnect and save each other again to resume delivery.",
            ),
        )
        autoBackupScheduler.requestBackup()
    }
}
