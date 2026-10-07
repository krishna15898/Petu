package com.example.petu.core.backup

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.petu.core.datastore.DataStoreFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private object Keys {
    val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
    val OVERRIDE_BACKUP = booleanPreferencesKey("override_backup")
    val BACKUP_FOLDER_URI = stringPreferencesKey("backup_folder_uri")
    val LAST_BACKUP_ERROR = stringPreferencesKey("last_auto_backup_error")
}

/**
 * Auto-backup is a shell-level concern, not any one feature's - but the keys
 * physically stay in the legacy "settings" DataStore file that nutrition's old
 * UserPreferencesRepository used to own (same "don't move bytes, move access"
 * migration approach as the nutrition profile keys - see 02-data-and-backup.md).
 */
@Singleton
class AutoBackupPreferences @Inject constructor(
    dataStoreFactory: DataStoreFactory,
) {
    private val store = dataStoreFactory.forFeature("settings")

    val isEnabled: Flow<Boolean> = store.data.map { it[Keys.AUTO_BACKUP_ENABLED] ?: false }
    val shouldOverride: Flow<Boolean> = store.data.map { it[Keys.OVERRIDE_BACKUP] ?: true }
    val folderUri: Flow<String?> = store.data.map { it[Keys.BACKUP_FOLDER_URI] }
    /** Device-local delivery state; excluded from exported application preferences. */
    val lastError: Flow<String?> = store.data.map { it[Keys.LAST_BACKUP_ERROR] }

    suspend fun setLastError(message: String?) {
        store.edit { if (message == null) it.remove(Keys.LAST_BACKUP_ERROR) else it[Keys.LAST_BACKUP_ERROR] = message }
    }

    suspend fun setEnabled(enabled: Boolean) {
        store.edit { it[Keys.AUTO_BACKUP_ENABLED] = enabled }
    }

    suspend fun setShouldOverride(shouldOverride: Boolean) {
        store.edit { it[Keys.OVERRIDE_BACKUP] = shouldOverride }
    }

    suspend fun setFolderUri(uri: String?) {
        store.edit {
            if (uri != null) it[Keys.BACKUP_FOLDER_URI] = uri else it.remove(Keys.BACKUP_FOLDER_URI)
        }
    }
}
