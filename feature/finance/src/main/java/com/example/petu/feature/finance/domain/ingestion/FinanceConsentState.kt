package com.example.petu.feature.finance.domain.ingestion

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.datastore.DataStoreFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private object ConsentKeys {
    val CAPTURE_CONSENT_GIVEN = booleanPreferencesKey("capture_consent_given")
}

/**
 * Tracks whether the user has explicitly agreed to automatic transaction capture via
 * notification access - shown once by
 * [com.example.petu.feature.finance.ui.settings.FinanceSourcesScreen] before it's
 * enabled for the first time.
 */
@Singleton
class FinanceConsentState @Inject constructor(
    dataStoreFactory: DataStoreFactory,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val backupGate: BackupStateGate,
) {
    private val store = dataStoreFactory.forFeature("finance")

    val consentGiven: Flow<Boolean> = store.data.map { it[ConsentKeys.CAPTURE_CONSENT_GIVEN] ?: false }

    suspend fun setConsentGiven(given: Boolean) = backupGate.withStableState {
        store.edit { it[ConsentKeys.CAPTURE_CONSENT_GIVEN] = given }
        autoBackupScheduler.requestBackup()
    }
}
