package com.mrperfectlyfine.petu.feature.finance.domain.rules

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class AnalysisRulePreferencesTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun choiceDefaultsOnAndPersistsAcrossStoreReopenWithAutomaticBackup() = runBlocking {
        val file = File(files.root, "rules.preferences_pb")
        val backups = mock<AutoBackupScheduler>()
        suspend fun useStore(action: suspend (AnalysisRulePreferences) -> Unit) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
                val factory = mock<DataStoreFactory>()
                whenever(factory.forFeature("finance_rule_preferences")).thenReturn(store)
                action(AnalysisRulePreferences(factory, backups, BackupStateGate(RuntimeEnvironment.getApplication())))
            } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
        }
        useStore { assertTrue(it.showCorrectionPrompt.first()); it.setShowCorrectionPrompt(false) }
        useStore { assertFalse(it.showCorrectionPrompt.first()) }
        verify(backups, times(1)).requestBackup()
    }
}
