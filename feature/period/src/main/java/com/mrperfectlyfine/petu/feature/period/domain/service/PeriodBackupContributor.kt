package com.mrperfectlyfine.petu.feature.period.domain.service

import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomLog
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerBackup
import com.mrperfectlyfine.petu.feature.period.domain.sharing.PeriodPartnerRepository
import com.mrperfectlyfine.petu.feature.period.domain.repository.PeriodRepository
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
internal data class PeriodBackupPayload(
    val cycleEntries: List<CycleEntry>,
    val symptomLogs: List<SymptomLog>,
    val averageCycleLengthOverrideDays: Int?,
    val averagePeriodLengthOverrideDays: Int?,
    val sharing: PeriodPartnerBackup = PeriodPartnerBackup(),
)

/**
 * Period's participation in `:core:backup` (see docs/super-app/02-data-and-backup.md).
 * Period never existed in the pre-v2 app, so there's no LegacyV1BackupImporter here -
 * nothing to migrate from. Covers the length-override settings too, not just the
 * entities, same as ShellBackupContributor/NutritionBackupContributor do for theirs.
 */
@Singleton
class PeriodBackupContributor @Inject constructor(
    private val repository: PeriodRepository,
    private val partners: PeriodPartnerRepository? = null,
) : BackupContributor {

    override val domain: String = "period"
    override val version: Int = 2

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun export(ctx: BackupWriteContext): JsonElement {
        val payload = PeriodBackupPayload(
            cycleEntries = repository.getAllCycleEntriesSnapshot(),
            symptomLogs = repository.getAllSymptomLogsSnapshot(),
            averageCycleLengthOverrideDays = repository.averageCycleLengthOverrideDays.first(),
            averagePeriodLengthOverrideDays = repository.averagePeriodLengthOverrideDays.first(),
            sharing = partners?.backup() ?: PeriodPartnerBackup(),
        )
        return json.encodeToJsonElement(payload)
    }

    override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
        val decoded = json.decodeFromJsonElement<PeriodBackupPayload>(payload)
        repository.replaceAllCycleEntries(decoded.cycleEntries)
        repository.replaceAllSymptomLogs(decoded.symptomLogs)
        repository.restoreLengthOverrides(decoded.averageCycleLengthOverrideDays?.takeIf { it > 0 }, decoded.averagePeriodLengthOverrideDays?.takeIf { it > 0 })
        partners?.restore(decoded.sharing, rollback = ctx.isRollback)
    }
}
