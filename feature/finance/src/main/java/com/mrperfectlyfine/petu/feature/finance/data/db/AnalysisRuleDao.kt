package com.mrperfectlyfine.petu.feature.finance.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRulePreview
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRuleVersion
import kotlinx.coroutines.flow.Flow

@Dao
abstract class AnalysisRuleDao {
    @Query("SELECT * FROM analysis_rules ORDER BY priority DESC, updatedAtEpochMs DESC, id")
    abstract fun observeAll(): Flow<List<AnalysisRule>>

    @Query("SELECT * FROM analysis_rules ORDER BY priority DESC, updatedAtEpochMs DESC, id")
    abstract suspend fun snapshot(): List<AnalysisRule>

    @Query("SELECT * FROM analysis_rules WHERE id = :id")
    abstract suspend fun get(id: String): AnalysisRule?

    @Upsert abstract suspend fun upsert(rule: AnalysisRule)
    @Upsert abstract suspend fun upsertVersion(version: AnalysisRuleVersion)

    @Query("SELECT * FROM analysis_rule_versions ORDER BY ruleId, revision")
    abstract suspend fun versionsSnapshot(): List<AnalysisRuleVersion>

    @Query("SELECT * FROM analysis_rule_versions WHERE ruleId = :id ORDER BY revision DESC")
    abstract suspend fun versions(id: String): List<AnalysisRuleVersion>

    @Query("DELETE FROM analysis_rules WHERE id = :id")
    abstract suspend fun deleteRule(id: String)
    @Query("DELETE FROM analysis_rule_versions WHERE ruleId = :id")
    abstract suspend fun deleteVersions(id: String)
    @Query("DELETE FROM analysis_rules") abstract suspend fun clearRules()
    @Query("DELETE FROM analysis_rule_versions") abstract suspend fun clearVersions()
    @Query("DELETE FROM analysis_rule_previews") abstract suspend fun clearPreviews()

    @Upsert abstract suspend fun upsertPreview(preview: AnalysisRulePreview)
    @Query("SELECT * FROM analysis_rule_previews WHERE id = :id")
    abstract suspend fun getPreview(id: String): AnalysisRulePreview?
    @Query("SELECT * FROM analysis_rule_previews WHERE id = :id")
    abstract fun observePreview(id: String): Flow<AnalysisRulePreview?>
    @Query("UPDATE analysis_rule_previews SET status = :status, resultJson = :result, error = :error WHERE id = :id")
    abstract suspend fun finishPreview(id: String, status: String, result: String?, error: String?)

    @Transaction
    open suspend fun delete(id: String) {
        deleteRule(id)
        deleteVersions(id)
    }

    @Transaction
    open suspend fun replaceAll(rules: List<AnalysisRule>, versions: List<AnalysisRuleVersion>) {
        clearRules()
        clearVersions()
        clearPreviews()
        rules.forEach { upsert(it) }
        versions.forEach { upsertVersion(it) }
    }
}
