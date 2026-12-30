package com.mrperfectlyfine.petu.core.backup

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

// Switching the grant must wait for any export using the previous folder.
internal val automaticBackupMutex = Mutex()

private const val FOLDER_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

private fun ContentResolver.releaseFolder(uri: Uri, flags: Int) {
    if (flags == 0) return
    try {
        releasePersistableUriPermission(uri, flags)
    } catch (_: SecurityException) {
        // Android can revoke a tree grant independently, including during selection.
    }
}

suspend fun AutoBackupPreferences.selectBackupFolder(resolver: ContentResolver, uri: Uri) {
    automaticBackupMutex.withLock {
        val previous = folderUri.first()?.let(Uri::parse)
        // Finish the grant handoff even if the picker screen closes during the DataStore edit.
        withContext(Dispatchers.IO + NonCancellable) {
            val existing = resolver.persistedUriPermissions.firstOrNull { it.uri == uri }
            resolver.takePersistableUriPermission(uri, FOLDER_FLAGS)
            if (previous != uri) {
                try {
                    setFolderUri(uri.toString())
                } catch (error: Exception) {
                    var acquired = 0
                    if (existing?.isReadPermission != true) acquired = acquired or Intent.FLAG_GRANT_READ_URI_PERMISSION
                    if (existing?.isWritePermission != true) acquired = acquired or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    resolver.releaseFolder(uri, acquired)
                    throw error
                }
                if (previous != null) resolver.releaseFolder(previous, FOLDER_FLAGS)
            }
        }
    }
}

private object Keys {
    val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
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
    val folderUri: Flow<String?> = store.data.map { it[Keys.BACKUP_FOLDER_URI] }
    /** Device-local delivery state; excluded from exported application preferences. */
    val lastError: Flow<String?> = store.data.map { it[Keys.LAST_BACKUP_ERROR] }

    suspend fun setLastError(message: String?) {
        store.edit { if (message == null) it.remove(Keys.LAST_BACKUP_ERROR) else it[Keys.LAST_BACKUP_ERROR] = message }
    }

    suspend fun setEnabled(enabled: Boolean) {
        store.edit { it[Keys.AUTO_BACKUP_ENABLED] = enabled }
    }

    suspend fun setFolderUri(uri: String?) {
        store.edit {
            if (uri != null) it[Keys.BACKUP_FOLDER_URI] = uri else it.remove(Keys.BACKUP_FOLDER_URI)
        }
    }
}
