package com.example.petu.core.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import com.example.petu.core.common.AppResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.first

@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val backupEngine: BackupEngine,
    private val backupCrypto: BackupCrypto,
    private val passphraseStore: BackupPassphraseStore,
    private val contributorRegistry: BackupContributorRegistry,
    private val preferences: AutoBackupPreferences,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!preferences.isEnabled.first()) return Result.success()
        val folderUriString = preferences.folderUri.first() ?: return Result.success()
        val passphrase = passphraseStore.getPassphrase() ?: return Result.failure()

        val dir = DocumentFile.fromTreeUri(applicationContext, Uri.parse(folderUriString))
            ?: return Result.failure()
        if (!dir.canWrite()) return Result.failure()

        val override = preferences.shouldOverride.first()
        val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss-SSS", Locale.getDefault()).format(Date())
        val finalName = if (override) "petu_auto_backup.petu" else "petu_backup_$timestamp.petu"
        // Never stream into/delete the last known-good override file. A complete
        // timestamped replacement is written first; only then is the old file retired.
        val writeName = if (override) "petu_auto_backup_$timestamp.petu" else finalName
        val file = dir.createFile("application/octet-stream", writeName) ?: return Result.failure()

        val appVersionCode = applicationContext.packageManager
            .getPackageInfo(applicationContext.packageName, 0)
            .longVersionCode
            .toInt()

        val rawOutput = applicationContext.contentResolver.openOutputStream(file.uri)
            ?: run {
                file.delete()
                return Result.failure()
            }

        val exportResult = rawOutput.use { raw ->
            backupEngine.export(
                backupCrypto.encryptingStream(raw, passphrase),
                contributorRegistry.all,
                appVersionCode,
            )
        }

        if (exportResult is AppResult.Failure) {
            file.delete()
            return Result.failure()
        }

        if (!override) return Result.success()

        val previous = dir.findFile(finalName)
        if (previous != null && !previous.delete()) {
            // Keep the newly-created timestamped file: it is a valid recovery point
            // even though the old override file could not be replaced.
            return Result.success()
        }

        // A provider may not support rename. In that case leave the complete
        // timestamped backup in place instead of deleting a valid recovery point.
        file.renameTo(finalName)
        return Result.success()
    }
}
