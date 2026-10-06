package com.example.petu.feature.finance.domain.rules

import androidx.room.withTransaction
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.feature.finance.data.db.FinanceDatabase
import com.example.petu.feature.finance.data.model.AnalysisRule
import com.example.petu.feature.finance.data.model.AnalysisRuleVersion
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AnalysisRuleRepository @Inject constructor(
    private val db: FinanceDatabase,
    private val backups: AutoBackupScheduler,
) {
    val rules get() = db.analysisRuleDao().observeAll()
    suspend fun snapshot(): List<AnalysisRule> = db.analysisRuleDao().snapshot()
    suspend fun get(id: String): AnalysisRule? = db.analysisRuleDao().get(id)
    suspend fun versions(id: String): List<AnalysisRuleVersion> = db.analysisRuleDao().versions(id)

    suspend fun save(input: AnalysisRule): AnalysisRule {
        AnalysisRules.validate(input)
        val saved = db.withTransaction {
            val dao = db.analysisRuleDao()
            val previous = dao.get(input.id)
            require(previous?.revision == input.revision || (previous == null && input.revision == 0)) {
                "This rule changed while you were editing. Reopen it to review the latest version."
            }
            require(dao.snapshot().none { other ->
                other.id != input.id && other.enabled && input.enabled &&
                    other.priority == input.priority && AnalysisRules.sameConditions(other, input)
            }) { "Another enabled rule already has this scope and priority. Edit that rule or change the scope." }
            val now = System.currentTimeMillis()
            input.copy(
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
        return saved
    }

    suspend fun delete(id: String) {
        db.analysisRuleDao().delete(id)
        backups.requestBackup()
    }
}
