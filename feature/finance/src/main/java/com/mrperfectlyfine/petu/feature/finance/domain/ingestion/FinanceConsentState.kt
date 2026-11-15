package com.mrperfectlyfine.petu.feature.finance.domain.ingestion

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationTrackingPattern
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationTrackingPatterns
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.TrackedNotificationApp
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationAppTracking
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import androidx.datastore.preferences.core.edit
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private object ConsentKeys {
    val TRACKING_PATTERNS = stringPreferencesKey("notification_tracking_patterns")
    val TRACKED_APPS = stringPreferencesKey("tracked_notification_apps")
    val CAPTURE_CONSENT_GIVEN = booleanPreferencesKey("capture_consent_given")
    val CAPTURE_CONSENT_VERSION = androidx.datastore.preferences.core.intPreferencesKey("capture_consent_version")
}

/**
 * Tracks whether the user has explicitly agreed to automatic transaction capture via
 * notification access - shown once by
 * [com.mrperfectlyfine.petu.feature.finance.ui.settings.FinanceSourcesScreen] before it's
 * enabled for the first time.
 */
@Singleton
class FinanceConsentState @Inject constructor(
    dataStoreFactory: DataStoreFactory,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val backupGate: BackupStateGate,
) {
    private val store = dataStoreFactory.forFeature("finance")

    private val json = Json { ignoreUnknownKeys = true }
    val trackedApps: Flow<List<TrackedNotificationApp>> = store.data.map { preferences ->
        preferences[ConsentKeys.TRACKED_APPS]?.let { json.decodeFromString<List<TrackedNotificationApp>>(it) }.orEmpty()
    }

    val trackingPatterns: Flow<List<NotificationTrackingPattern>> = store.data.map { prefs ->
        prefs[ConsentKeys.TRACKING_PATTERNS]?.let { json.decodeFromString<List<NotificationTrackingPattern>>(it) }.orEmpty()
    }

    suspend fun addTrackingPattern(pattern: NotificationTrackingPattern) = backupGate.withStableState {
        NotificationTrackingPatterns.validate(listOf(pattern))
        store.edit { prefs ->
            val current = prefs[ConsentKeys.TRACKING_PATTERNS]?.let { json.decodeFromString<List<NotificationTrackingPattern>>(it) }.orEmpty()
            if (current.none { it.sourceId == pattern.sourceId && it.sender == pattern.sender && it.format == pattern.format }) {
                val next = current + pattern
                NotificationTrackingPatterns.validate(next)
                prefs[ConsentKeys.TRACKING_PATTERNS] = json.encodeToString(next)
            }
        }
        autoBackupScheduler.requestBackup()
    }

    suspend fun removeTrackingPattern(id: String) = backupGate.withStableState {
        store.edit { prefs ->
            val current = prefs[ConsentKeys.TRACKING_PATTERNS]?.let { json.decodeFromString<List<NotificationTrackingPattern>>(it) }.orEmpty()
            val next = current.filterNot { it.id == id }
            if (next.isEmpty()) prefs.remove(ConsentKeys.TRACKING_PATTERNS)
            else prefs[ConsentKeys.TRACKING_PATTERNS] = json.encodeToString(next)
        }
        autoBackupScheduler.requestBackup()
    }

    suspend fun replaceTrackingPatterns(patterns: List<NotificationTrackingPattern>) = backupGate.withStableState {
        NotificationTrackingPatterns.validate(patterns)
        store.edit { prefs ->
            if (patterns.isEmpty()) prefs.remove(ConsentKeys.TRACKING_PATTERNS)
            else prefs[ConsentKeys.TRACKING_PATTERNS] = json.encodeToString(patterns)
        }
        autoBackupScheduler.requestBackup()
    }

    suspend fun setTrackedApp(app: TrackedNotificationApp) = setTrackedApps(listOf(app))

    suspend fun setTrackedApps(apps: List<TrackedNotificationApp>) = backupGate.withStableState {
        NotificationAppTracking.validate(apps)
        store.edit { preferences ->
            val current = preferences[ConsentKeys.TRACKED_APPS]?.let { json.decodeFromString<List<TrackedNotificationApp>>(it) }.orEmpty()
            val packages = apps.mapTo(mutableSetOf()) { it.packageName }
            val changed = current.filterNot { it.packageName in packages } + apps
            NotificationAppTracking.validate(changed)
            preferences[ConsentKeys.TRACKED_APPS] = json.encodeToString(changed)
        }
        autoBackupScheduler.requestBackup()
    }

    suspend fun replaceTrackedApps(apps: List<TrackedNotificationApp>) = backupGate.withStableState {
        NotificationAppTracking.validate(apps)
        store.edit { it[ConsentKeys.TRACKED_APPS] = json.encodeToString(apps) }
        autoBackupScheduler.requestBackup()
    }

    // Consent to the former bank/UPI scope must not enable all-app history on upgrade.
    val consentGiven: Flow<Boolean> = store.data.map {
        it[ConsentKeys.CAPTURE_CONSENT_GIVEN] == true &&
            it[ConsentKeys.CAPTURE_CONSENT_VERSION] == ALL_APPS_CONSENT_VERSION
    }

    suspend fun setConsentGiven(given: Boolean) = backupGate.withStableState {
        store.edit {
            it[ConsentKeys.CAPTURE_CONSENT_GIVEN] = given
            it[ConsentKeys.CAPTURE_CONSENT_VERSION] = if (given) ALL_APPS_CONSENT_VERSION else 0
        }
        autoBackupScheduler.requestBackup()
    }

    companion object { const val ALL_APPS_CONSENT_VERSION = 2 }
}
