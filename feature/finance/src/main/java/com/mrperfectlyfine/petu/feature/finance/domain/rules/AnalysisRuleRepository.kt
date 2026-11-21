package com.mrperfectlyfine.petu.feature.finance.domain.rules

import androidx.room.withTransaction
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRuleVersion
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AnalysisRuleRepository @Inject constructor(
    private val db: FinanceDatabase,
    private val backups: AutoBackupScheduler,
    private val backupGate: BackupStateGate,
) {
    val rules get() = db.analysisRuleDao().observeAll()
    suspend fun snapshot(): List<AnalysisRule> = backupGate.withStableState { db.analysisRuleDao().snapshot() }
    suspend fun get(id: String): AnalysisRule? = backupGate.withStableState { db.analysisRuleDao().get(id) }
    suspend fun versions(id: String): List<AnalysisRuleVersion> = backupGate.withStableState { db.analysisRuleDao().versions(id) }

    suspend fun save(input: AnalysisRule): AnalysisRule = backupGate.withStableState {
        val saved = db.withTransaction {
            val dao = db.analysisRuleDao()
            val name = AnalysisRules.accountName(input)
            val resolved = if (input.accountId == null && name != null)
                AnalysisRules.resolveNamedAccount(input, db.accountDao().getAllSnapshot()) else input
            require(!input.enabled || name == null || resolved.accountId != null) {
                "Choose an account for ‘$name’ or select Read from message."
            }
            val ruleToSave = if (resolved.accountId != null && name != null)
                AnalysisRules.selectAccount(resolved, resolved.accountId) else resolved
            AnalysisRules.validate(ruleToSave)
            val previous = dao.get(input.id)
            require(previous?.revision == input.revision || (previous == null && input.revision == 0)) {
                "This rule changed while you were editing. Reopen it to review the latest version."
            }
            require(dao.snapshot().none { other ->
                other.id != input.id && other.enabled && input.enabled &&
                    other.priority == input.priority && AnalysisRules.sameConditions(other, input)
            }) { "Another enabled rule matches these messages. Edit or disable that rule first." }
            val now = System.currentTimeMillis()
            ruleToSave.copy(
                revision = (previous?.revision ?: 0) + 1,
                createdAtEpochMs = previous?.createdAtEpochMs ?: now,
                updatedAtEpochMs = now,
            ).also { rule ->
                dao.upsert(rule)
                dao.upsertVersion(AnalysisRuleVersion(
                    id = "${rule.id}:${rule.revision}",
                    ruleId = rule.id,
                    revision = rule.revision,
                    snapshotJson = AnalysisRules.encode(rule),
                ))
            }
        }
        backups.requestBackup()
        saved
    }

    suspend fun delete(id: String) = backupGate.withStableState {
        db.analysisRuleDao().delete(id)
        backups.requestBackup()
    }
}
