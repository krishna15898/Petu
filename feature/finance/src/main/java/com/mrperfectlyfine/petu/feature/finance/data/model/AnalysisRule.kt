package com.mrperfectlyfine.petu.feature.finance.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "analysis_rules")
data class AnalysisRule(
    @PrimaryKey val id: String,
    val name: String,
    val scope: String = FORMAT,
    val sourceId: String? = null,
    val sender: String? = null,
    /** A normalized message format, or the normalized merchant for merchant scope. */
    val matchText: String,
    /** Comma-separated editable fields: title, category, amount, direction. */
    val fields: String,
    /** User-owned prompt. Recognized field directives are also applied without AI. */
    val prompt: String,
    val exampleMessage: String,
    val enabled: Boolean = true,
    val priority: Int = 0,
    val revision: Int = 0,
    val createdAtEpochMs: Long = 0,
    val updatedAtEpochMs: Long = 0,
    /** User-selected account; independent of AI output and stable across account renames. */
    val accountId: Long? = null,
) {
    companion object {
        const val FORMAT = "FORMAT"
        const val MERCHANT = "MERCHANT"
    }
}

@Serializable
@Entity(tableName = "analysis_rule_versions", indices = [Index("ruleId")])
data class AnalysisRuleVersion(
    @PrimaryKey val id: String,
    val ruleId: String,
    val revision: Int,
    val snapshotJson: String,
)

/** Disposable background-preview state, deliberately excluded from user backups. */
@Entity(tableName = "analysis_rule_previews")
data class AnalysisRulePreview(
    @PrimaryKey val id: String,
    val ruleJson: String,
    val modelId: String,
    val postedAtEpochMs: Long,
    val status: String = "PENDING",
    val resultJson: String? = null,
    val error: String? = null,
)
