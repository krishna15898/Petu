package com.example.petu.feature.finance.domain.ingestion.notification

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.datastore.DataStoreFactory
import com.example.petu.feature.finance.domain.ingestion.FinanceConsentState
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
class NotificationTrackingPreferencesTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun concurrentAppSelectionsMergeAtomicallyAndPersistExplicitDisabledDefaults() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope,
                produceFile = { File(files.root, "finance.preferences_pb") })
            val factory = mock<DataStoreFactory>()
            whenever(factory.forFeature("finance")).thenReturn(store)
            val backup = mock<AutoBackupScheduler>()
            val settings = FinanceConsentState(factory, backup, BackupStateGate(context))
            coroutineScope {
                val add = async { settings.setTrackedApps(listOf(
                    TrackedNotificationApp("dev.synthetic.chat", "Synthetic Chat"),
                    TrackedNotificationApp("dev.synthetic.other", "Synthetic Other"))) }
                val disable = async { settings.setTrackedApp(TrackedNotificationApp(
                    "com.google.android.apps.nbu.paisa.user", "Google Pay", false)) }
                awaitAll(add, disable)
            }
            val saved = settings.trackedApps.first()
            assertEquals(3, saved.size)
            assertFalse(NotificationAppTracking.enabled("com.google.android.apps.nbu.paisa.user", "Google Pay", null, saved))
            assertTrue(NotificationAppTracking.enabled("dev.synthetic.chat", "Synthetic Chat", null, saved))
            assertEquals(saved, FinanceConsentState(factory, backup, BackupStateGate(context)).trackedApps.first())
            verify(backup, times(2)).requestBackup()
        } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
    }
}
