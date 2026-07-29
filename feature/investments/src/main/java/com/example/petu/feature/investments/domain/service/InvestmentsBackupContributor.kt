package com.example.petu.feature.investments.domain.service

import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.BackupReadContext
import com.example.petu.core.miniapp.BackupWriteContext
import com.example.petu.feature.investments.data.model.CapturedMessageRecord
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.Liability
import com.example.petu.feature.investments.data.model.ValuationSnapshot
import com.example.petu.feature.investments.domain.repository.InvestmentsRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
internal data class InvestmentsBackupPayload(
    val instruments: List<Instrument>,
    val liabilities: List<Liability>,
    val valuationSnapshots: List<ValuationSnapshot>,
    /** Absent in v1 payloads - default keeps those backups importable. Bodies never leave the device. */
    val capturedMessages: List<CapturedMessageRecord> = emptyList(),
)

/** Investments' participation in `:core:backup` (see docs/super-app/02-data-and-backup.md). */
@Singleton
class InvestmentsBackupContributor @Inject constructor(
    private val repository: InvestmentsRepository,
) : BackupContributor {

    override val domain: String = "investments"
    override val version: Int = 2

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun export(ctx: BackupWriteContext): JsonElement {
        val payload = InvestmentsBackupPayload(
            instruments = repository.getAllInstrumentsSnapshot(),
            liabilities = repository.getAllLiabilitiesSnapshot(),
            valuationSnapshots = repository.getAllValuationSnapshots(),
            capturedMessages = repository.getAllCapturedMessagesSnapshot(),
        )
        return json.encodeToJsonElement(payload)
    }

    override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
        val decoded = json.decodeFromJsonElement<InvestmentsBackupPayload>(payload)
        repository.replaceAllInstruments(decoded.instruments)
        repository.replaceAllLiabilities(decoded.liabilities)
        repository.replaceAllValuationSnapshots(decoded.valuationSnapshots)
        repository.replaceAllCapturedMessages(decoded.capturedMessages)
    }
}
