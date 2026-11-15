package com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.FinanceConsentState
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

    @Test fun legacyPermissionDoesNotExpandAndExplicitConsentSurvivesStoreReopen() = runBlocking {
        val file = File(files.root, "migration.preferences_pb")
        suspend fun useStore(action: suspend (FinanceConsentState) -> Unit) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
                val factory = mock<DataStoreFactory>()
                whenever(factory.forFeature("finance")).thenReturn(store)
                val settings = FinanceConsentState(factory, mock(), BackupStateGate(RuntimeEnvironment.getApplication()))
                if (!file.exists()) store.edit {
                    it[androidx.datastore.preferences.core.booleanPreferencesKey("capture_consent_given")] = true
                }
                action(settings)
            } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
        }
        useStore { assertFalse(it.consentGiven.first()); it.setConsentGiven(true); assertTrue(it.consentGiven.first()) }
        useStore { assertTrue(it.consentGiven.first()); it.setConsentGiven(false); assertFalse(it.consentGiven.first()) }
        useStore { assertFalse(it.consentGiven.first()) }
    }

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
    @Test fun savedFormatsSurviveReopenDeduplicateAndNeverGrantCaptureConsent() = runBlocking {
        val file = File(files.root, "formats.preferences_pb")
        val backups = mock<AutoBackupScheduler>()
        val pattern = NotificationTrackingPattern("owned-format", "notification", "dev.synthetic.messages", "Messages", "bank event rs.{number} to {merchant}", 1)
        suspend fun useStore(action: suspend (FinanceConsentState) -> Unit) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val store = PreferenceDataStoreFactory.create(scope=scope, produceFile={file})
                val factory=mock<DataStoreFactory>();whenever(factory.forFeature("finance")).thenReturn(store)
                action(FinanceConsentState(factory,backups,BackupStateGate(RuntimeEnvironment.getApplication())))
            } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
        }
        useStore {
            it.addTrackingPattern(pattern);it.addTrackingPattern(pattern.copy(id="other-id"))
            assertEquals(listOf(pattern),it.trackingPatterns.first());assertFalse(it.consentGiven.first())
            assertTrue(it.trackedApps.first().isEmpty())
        }
        useStore {
            assertEquals(listOf(pattern),it.trackingPatterns.first())
            it.removeTrackingPattern(pattern.id);assertTrue(it.trackingPatterns.first().isEmpty())
        }
        useStore { assertTrue(it.trackingPatterns.first().isEmpty());assertFalse(it.consentGiven.first()) }
        verify(backups, atLeast(2)).requestBackup()
    }

}
