package com.mrperfectlyfine.petu.feature.finance.domain.categories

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
class SpendCategorySettingsTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun unusedAndHiddenCategoriesSurviveReopeningAndCanBeRestored() = runBlocking {
        val file = File(files.root, "categories.preferences_pb")
        val backups = mock<AutoBackupScheduler>()
        suspend fun useStore(action: suspend (SpendCategorySettings) -> Unit) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
                val factory = mock<DataStoreFactory>()
                whenever(factory.forFeature("finance_categories")).thenReturn(store)
                action(SpendCategorySettings(factory, backups, BackupStateGate(RuntimeEnvironment.getApplication())))
            } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
        }
        useStore { settings ->
            assertEquals(SpendCategoryChoices(), settings.preferences.first())
            settings.setVisible("Board games", true)
            settings.setVisible("gifts", false)
        }
        useStore { settings ->
            val labels = settings.preferences.first().visibleLabels(listOf("Gifts"))
            assertTrue("Board games" in labels)
            assertFalse("Gifts" in labels)
            settings.setVisible("Gifts", true)
        }
        useStore { settings ->
            assertEquals(1, settings.preferences.first().visibleLabels(listOf("gifts")).count { it == "Gifts" })
        }
        verify(backups, times(3)).requestBackup()
    }
}
