package com.example.petu.feature.finance.domain.service

import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.BackupReadContext
import com.example.petu.core.miniapp.BackupWriteContext
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.RawMessageRecord
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.data.db.SharingDao
import com.example.petu.feature.finance.domain.ingestion.FinanceConsentState
import com.example.petu.feature.finance.domain.repository.FinanceRepository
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
    /** Absent in v1 payloads - defaults keep those backups importable. Bodies never leave the device (see finance.md). */
    val rawMessages: List<RawMessageRecord> = emptyList(),
    val categoryRules: List<CategoryRule> = emptyList(),
    val captureConsentGiven: Boolean = false,
    /** Saved peer identities/nicknames are safe to restore; pending deliveries are intentionally not backed up. */
    val savedPeople: List<SavedPerson> = emptyList(),
)

/** Finance's participation in `:core:backup` (see docs/super-app/02-data-and-backup.md). */
@Singleton
class FinanceBackupContributor @Inject constructor(
    private val repository: FinanceRepository,
    private val consentState: FinanceConsentState,
    private val sharingDao: SharingDao,
) : BackupContributor {

    override val domain: String = "finance"
    override val version: Int = 4

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun export(ctx: BackupWriteContext): JsonElement {
        val payload = FinanceBackupPayload(
            accounts = repository.getAllAccountsSnapshot(),
            txns = repository.getAllTxnsSnapshot(),
            rawMessages = repository.getAllRawMessagesSnapshot(),
            categoryRules = repository.getAllCategoryRulesSnapshot(),
            captureConsentGiven = consentState.consentGiven.first(),
            savedPeople = sharingDao.peopleSnapshot(),
        )
        return json.encodeToJsonElement(payload)
    }

    override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
        val decoded = json.decodeFromJsonElement<FinanceBackupPayload>(payload)
        repository.replaceAllAccounts(decoded.accounts)
        repository.replaceAllTxns(decoded.txns)
        repository.replaceAllRawMessages(decoded.rawMessages)
        repository.replaceAllCategoryRules(decoded.categoryRules)
        consentState.setConsentGiven(decoded.captureConsentGiven)
        sharingDao.replacePeople(decoded.savedPeople)
    }
}
