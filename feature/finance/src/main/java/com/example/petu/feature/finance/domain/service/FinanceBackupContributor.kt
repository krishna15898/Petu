package com.example.petu.feature.finance.domain.service

import androidx.room.withTransaction
import com.example.petu.core.datastore.profile.ProfileStore
import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.BackupReadContext
import com.example.petu.core.miniapp.BackupWriteContext
import com.example.petu.feature.finance.data.db.FinanceDatabase
import com.example.petu.feature.finance.data.model.*
import com.example.petu.feature.finance.domain.ingestion.FinanceConsentState
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import com.example.petu.feature.finance.domain.split.SplitTransfer
import com.example.petu.feature.finance.domain.split.splitJson
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import javax.inject.Inject
import javax.inject.Singleton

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
)

@Singleton
class FinanceBackupContributor @Inject constructor(
    private val repository: FinanceRepository,
    private val consentState: FinanceConsentState,
    private val db: FinanceDatabase,
    private val profiles: ProfileStore,
) : BackupContributor {
    override val domain = "finance"
    override val version = 5
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun export(ctx: BackupWriteContext): JsonElement {
        val owner = profiles.ensureDeviceId()
        val consent = consentState.consentGiven.first()
        val payload = db.withTransaction {
            FinanceBackupPayload(repository.getAllAccountsSnapshot(), repository.getAllTxnsSnapshot(),
                repository.getAllRawMessagesSnapshot(), repository.getAllCategoryRulesSnapshot(), consent,
                db.sharingDao().peopleSnapshot(), db.sharingDao().outboxSnapshot(), db.sharingDao().receiptSnapshot(), owner)
        }
        return json.encodeToJsonElement(payload)
    }

    override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
        require(payloadVersion in 1..version)
        val decoded = json.decodeFromJsonElement<FinanceBackupPayload>(payload)
        val localId = profiles.ensureDeviceId()
        val outbox = decoded.pendingSplits.map { item ->
            val transfer = splitJson.decodeFromString(SplitTransfer.serializer(), item.payloadJson).also { it.validate() }
            require(transfer.transferId == item.transferId && transfer.recipientDeviceId == item.recipientDeviceId && transfer.split.groupId == item.groupId)
            if (transfer.split.senderDeviceId != localId && item.status != "DELIVERED") {
                item.copy(status = "NEEDS_REPAIR", lastError = "Restored from another installation. Automatic delivery is paused.")
            } else item
        }
        db.withTransaction {
            // Keep delivered/received tombstones when restoring an older backup on this installation.
            // Other devices cannot be rolled back; a retry must never resurrect their deleted entry.
            val delivered = db.sharingDao().outboxSnapshot().filter { it.status == "DELIVERED" }.associateBy { it.transferId }
            repository.replaceAllAccounts(decoded.accounts)
            repository.replaceAllTxns(decoded.txns)
            repository.replaceAllRawMessages(decoded.rawMessages)
            repository.replaceAllCategoryRules(decoded.categoryRules)
            db.sharingDao().replacePeople(decoded.savedPeople)
            db.sharingDao().clearOutbox()
            db.sharingDao().restoreOutbox(outbox.map { delivered[it.transferId] ?: it })
            db.sharingDao().restoreReceipts(decoded.splitReceipts)
        }
        consentState.setConsentGiven(decoded.captureConsentGiven)
    }
}
