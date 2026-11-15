package com.mrperfectlyfine.petu.feature.finance.domain.rules

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** User control over automatic correction prompts, independent of saved rules. */
@Singleton
class AnalysisRulePreferences @Inject constructor(
    factory: DataStoreFactory,
    private val backups: AutoBackupScheduler,
    private val gate: BackupStateGate,
) {
    private val store = factory.forFeature("finance_rule_preferences")
    private val showCorrectionPromptKey = booleanPreferencesKey("show_correction_prompt")
    val showCorrectionPrompt = store.data.map { it[showCorrectionPromptKey] ?: true }

    suspend fun setShowCorrectionPrompt(show: Boolean) = gate.withStableState {
        store.edit { it[showCorrectionPromptKey] = show }
        backups.requestBackup()
    }
}
