package com.mrperfectlyfine.petu.feature.finance.domain.service

import com.mrperfectlyfine.petu.feature.finance.domain.categories.SpendCategoryChoices
import com.mrperfectlyfine.petu.feature.finance.domain.categories.SpendCategorySettings
import androidx.room.withTransaction
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.core.sharing.domain.PeopleRepository
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.*
import com.mrperfectlyfine.petu.feature.finance.domain.async.FinanceLocalAiScheduler
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.FinanceConsentState
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.NotificationRetention
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules
import com.mrperfectlyfine.petu.feature.finance.domain.split.SplitTransfer
import com.mrperfectlyfine.petu.feature.finance.domain.split.splitInfoOrNull
import com.mrperfectlyfine.petu.feature.finance.domain.split.splitJson
import com.mrperfectlyfine.petu.feature.finance.domain.split.validateSettlements
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import javax.inject.Inject
import javax.inject.Singleton
import java.util.UUID
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.TrackedNotificationApp
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationAppTracking

@Serializable
internal data class FinanceBackupPayload(
    val accounts: List<Account>,
    val txns: List<Txn>,
    val rawMessages: List<RawMessageRecord> = emptyList(),
    val categoryRules: List<CategoryRule> = emptyList(),
    val captureConsentGiven: Boolean = false,
    val savedPeople: List<SavedPerson> = emptyList(),
    val pendingSplits: List<PendingSplit> = emptyList(),
    val splitReceipts: List<ReceivedSplit> = emptyList(),
    val ownerDeviceId: String? = null,
    val analysisRules: List<AnalysisRule> = emptyList(),
    val analysisRuleVersions: List<AnalysisRuleVersion> = emptyList(),
    val trackedApps: List<TrackedNotificationApp> = emptyList(),
    val captureConsentVersion: Int = 0,
    val monthlyBudgetMinor: Long? = null,
    val trackingPatterns: List<com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationTrackingPattern> = emptyList(),
    val showCorrectionPrompt: Boolean = true,
    val settlements: List<SplitSettlement> = emptyList(),
    val categories: SpendCategoryChoices = SpendCategoryChoices(),
)

@Singleton
class FinanceBackupContributor @Inject constructor(
    private val repository: FinanceRepository,
    private val consentState: FinanceConsentState,
    private val db: FinanceDatabase,
    private val profiles: ProfileStore,
    private val localAiScheduler: FinanceLocalAiScheduler,
    private val people: PeopleRepository,
    private val budgets: com.mrperfectlyfine.petu.feature.finance.domain.budget.FinanceBudgetSettings,
    private val categories: SpendCategorySettings,
    private val rulePreferences: com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRulePreferences,
) : BackupContributor {
    override val domain = "finance"
    override val restoresProfileIdentity = true
    override val version = 18
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun export(ctx: BackupWriteContext): JsonElement {
        val owner = profiles.ensureDeviceId()
        val consent = consentState.consentGiven.first()
        val tracked = consentState.trackedApps.first()
        val patterns = consentState.trackingPatterns.first()
        val monthlyBudget = budgets.monthlyLimitMinor.first()
        val showCorrectionPrompt = rulePreferences.showCorrectionPrompt.first()
        val categoryChoices = categories.preferences.first()
        val captureCutoff = NotificationRetention.cutoff()
        val payload = db.withTransaction {
            FinanceBackupPayload(repository.getAllAccountsSnapshot(), repository.getAllTxnsSnapshot(),
                repository.getAllRawMessagesSnapshot().filter { !it.postedAt.isBefore(captureCutoff) }, repository.getAllCategoryRulesSnapshot(), consent,
                people.backupSnapshot(), db.sharingDao().outboxSnapshot(), db.sharingDao().receiptSnapshot(), owner,
                db.analysisRuleDao().snapshot(), db.analysisRuleDao().versionsSnapshot(), tracked,
                if (consent) FinanceConsentState.ALL_APPS_CONSENT_VERSION else 0, monthlyBudget, patterns, showCorrectionPrompt, db.settlementDao().snapshot(), categoryChoices)
        }
        return json.encodeToJsonElement(payload)
    }

    override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
        require(payloadVersion in 1..version)
        val decoded = json.decodeFromJsonElement<FinanceBackupPayload>(payload)
        val captureCutoff = NotificationRetention.cutoff()
        require(decoded.monthlyBudgetMinor == null || decoded.monthlyBudgetMinor > 0) { "Invalid monthly budget." }
        if (payloadVersion >= 18) decoded.categories.validate()
        validateSettlements(decoded.settlements)
        NotificationAppTracking.validate(decoded.trackedApps)
        com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationTrackingPatterns.validate(decoded.trackingPatterns)
        decoded.analysisRules.forEach { rule ->
            AnalysisRules.validate(rule)
            require(rule.accountId == null || decoded.accounts.any { it.id == rule.accountId }) { "Rule account is missing from backup." }
        }
        require(decoded.analysisRules.map { it.id }.distinct().size == decoded.analysisRules.size) { "Duplicate analysis rules in backup." }
        require(decoded.analysisRuleVersions.map { it.id }.distinct().size == decoded.analysisRuleVersions.size) { "Duplicate analysis rule versions in backup." }
        decoded.analysisRuleVersions.forEach { version ->
            val snapshot = checkNotNull(AnalysisRules.decode(version.snapshotJson)) { "Invalid analysis rule version." }
            AnalysisRules.validate(snapshot)
            require(snapshot.id == version.ruleId && snapshot.revision == version.revision) { "Invalid analysis rule version reference." }
            require(version.id == "${version.ruleId}:${version.revision}" &&
                decoded.analysisRules.any { it.id == version.ruleId && it.revision >= version.revision }) {
                "Invalid analysis rule history."
            }
        }
        decoded.txns.forEach { txn ->
            txn.analysisRuleJson?.let {
                val pinned = AnalysisRules.decodeAll(it)
                require(pinned.isNotEmpty()) { "Invalid analysis rule attached to a spend." }
                pinned.forEach(AnalysisRules::validate)
            }
        }
        val previousId = profiles.ensureDeviceId()
        val localId = decoded.ownerDeviceId ?: previousId
        if (decoded.ownerDeviceId != null) {
            require(UUID.fromString(localId).toString() == localId &&
                decoded.savedPeople.none { it.deviceId == localId } &&
                decoded.settlements.none { it.peerId == localId }) { "Invalid backup profile identity." }
        }
        val groupsNeedingRebind = decoded.pendingSplits
            .filter { it.status != "DELIVERED" }
            .mapTo(mutableSetOf()) { it.groupId }
        val restoredTxns = decoded.txns.map { input ->
            // Assign the new generation in the same transaction as restored rows,
            // before any old worker can observe them or a new worker is enqueued.
            val txn = if (input.aiAnalysisStatus in setOf(
                    FinanceLocalAiScheduler.STATUS_PENDING,
                    FinanceLocalAiScheduler.STATUS_RUNNING,
                    FinanceLocalAiScheduler.STATUS_FAILED,
                )) input.copy(
                    aiJobId = UUID.randomUUID().toString(),
                    aiAnalysisStatus = if (input.aiAnalysisStatus == FinanceLocalAiScheduler.STATUS_FAILED)
                        FinanceLocalAiScheduler.STATUS_FAILED else FinanceLocalAiScheduler.STATUS_PENDING,
                    aiAnalysisError = input.aiAnalysisError.takeIf { input.aiAnalysisStatus == FinanceLocalAiScheduler.STATUS_FAILED },
                ) else input
            val split = txn.splitInfoOrNull()
            if (
                split != null &&
                txn.source != TxnSource.NEARBY_SPLIT &&
                txn.splitGroupId != null &&
                txn.splitGroupId in groupsNeedingRebind &&
                split.senderDeviceId != localId
            ) {
                val rebound = split.copy(
                    senderDeviceId = localId,
                    participants = split.participants.mapIndexed { index, person ->
                        if (index == 0) person.copy(deviceId = localId) else person
                    },
                    editHistory = split.editHistory.map { snapshot ->
                        snapshot.copy(
                            participants = snapshot.participants.mapIndexed { index, person ->
                                if (index == 0) person.copy(deviceId = localId) else person
                            },
                        )
                    },
                ).also { it.validate() }
                txn.copy(splitInfoJson = splitJson.encodeToString(com.mrperfectlyfine.petu.feature.finance.domain.split.SplitInfo.serializer(), rebound))
            } else {
                txn
            }
        }
        val outbox = decoded.pendingSplits.map { item ->
            val transfer = splitJson.decodeFromString(SplitTransfer.serializer(), item.payloadJson).also { it.validate() }
            require(
                transfer.transferId == item.transferId &&
                    transfer.recipientDeviceId == item.recipientDeviceId &&
                    transfer.split.groupId == item.groupId,
            )
            if (transfer.split.senderDeviceId != localId && item.status != "DELIVERED") {
                // Repair legacy queues whose sender differs from the restored profile.
                val reboundSplit = transfer.split.copy(
                    senderDeviceId = localId,
                    participants = transfer.split.participants.mapIndexed { index, person ->
                        if (index == 0) person.copy(deviceId = localId) else person
                    },
                    editHistory = transfer.split.editHistory.map { snapshot ->
                        snapshot.copy(
                            participants = snapshot.participants.mapIndexed { index, person ->
                                if (index == 0) person.copy(deviceId = localId) else person
                            },
                        )
                    },
                ).also { it.validate() }
                val rebound = transfer.copy(split = reboundSplit).also { it.validate() }
                item.copy(
                    payloadJson = splitJson.encodeToString(SplitTransfer.serializer(), rebound),
                    status = "PENDING",
                    attempts = 0,
                    nextAttemptAt = 0,
                    lastError = "Reconnect with this person so they can save this installation before delivery.",
                )
            } else if (!ctx.isRollback && localId != previousId && item.status == "PENDING") {
                // The profile travels, but the recipient must approve this phone's Keystore key.
                item.copy(attempts = 0, nextAttemptAt = 0,
                    lastError = "Reconnect with this person so they can save this installation before delivery.")
            } else {
                item
            }
        }
        val restoredReceipts = com.mrperfectlyfine.petu.feature.finance.domain.split.hydrateSplitReceiptRevisions(decoded.splitReceipts, decoded.txns)
        restoredReceipts.forEach { receipt ->
            receipt.revisionJson?.let { raw ->
                val split = splitJson.decodeFromString(com.mrperfectlyfine.petu.feature.finance.domain.split.ReceivedSplitRevision.serializer(), raw).also { it.validate() }
                val recipientId = receipt.transferId.takeLast(36)
                require(receipt.txnId >= 0 && receipt.transferId == split.transferIdFor(recipientId))
                require(recipientId != split.senderDeviceId && recipientId in split.participantIds)
                require(receipt.payloadDigest == null || receipt.payloadDigest.matches(Regex("[a-f0-9]{64}")))
            }
        }
        db.withTransaction {
            if (!ctx.isRollback) {
                // Hydrate before replacement removes a newer legacy ledger snapshot.
                val currentReceipts = db.sharingDao().receiptSnapshot()
                val hydrated = com.mrperfectlyfine.petu.feature.finance.domain.split.hydrateSplitReceiptRevisions(currentReceipts, db.txnDao().getAllSnapshot())
                hydrated.zip(currentReceipts).filter { (after, before) -> after != before }
                    .forEach { (receipt, _) -> db.sharingDao().updateReceipt(receipt) }
            }
            // Ordinary older backups keep replay tombstones because other devices cannot
            // be rolled back. Internal recovery instead restores the exact staged state;
            // attempted-import delivery statuses must not suppress pre-import pending work.
            val delivered = if (ctx.isRollback) emptyMap() else
                db.sharingDao().outboxSnapshot().filter { it.status == "DELIVERED" }.associateBy { it.transferId }
            repository.replaceAllAccounts(decoded.accounts)
            repository.replaceAllTxns(restoredTxns)
            db.settlementDao().clear()
            db.settlementDao().insertAll(decoded.settlements)
            repository.replaceAllRawMessages(decoded.rawMessages.filter { !it.postedAt.isBefore(captureCutoff) })
            repository.replaceAllCategoryRules(decoded.categoryRules)
            db.analysisRuleDao().replaceAll(decoded.analysisRules, decoded.analysisRuleVersions)
            people.restorePeople(decoded.savedPeople)
            db.sharingDao().clearOutbox()
            db.sharingDao().restoreOutbox(outbox.map { delivered[it.transferId] ?: it })
            if (ctx.isRollback) db.sharingDao().clearReceipts()
            else restoredReceipts.filter { it.revisionJson != null }.forEach { imported ->
                val retained = db.sharingDao().receipt(imported.transferId)
                if (retained != null && retained.revisionJson == null) {
                    require(retained.payloadDigest == null || imported.payloadDigest == null ||
                        retained.payloadDigest == imported.payloadDigest) { "Conflicting split receipt" }
                    // Transfer identity remains stable even when restored ledger IDs differ.
                    db.sharingDao().updateReceipt(retained.copy(revisionJson = imported.revisionJson))
                }
            }
            db.sharingDao().restoreReceipts(restoredReceipts)
        }
        consentState.setConsentGiven(decoded.captureConsentGiven && payloadVersion >= 11 &&
            decoded.captureConsentVersion == FinanceConsentState.ALL_APPS_CONSENT_VERSION)
        consentState.replaceTrackedApps(decoded.trackedApps)
        consentState.replaceTrackingPatterns(decoded.trackingPatterns)
        budgets.setMonthlyLimit(decoded.monthlyBudgetMinor)
        categories.restore(if (payloadVersion >= 18) decoded.categories else SpendCategoryChoices())
        rulePreferences.setShowCorrectionPrompt(if (payloadVersion >= 16) decoded.showCorrectionPrompt else true)
        if (localId != previousId) profiles.restoreProfileId(localId)
        localAiScheduler.resumeRestoredPending()
    }
}
