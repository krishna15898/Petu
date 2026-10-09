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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.work.Data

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

    override suspend fun doWork(): Result = automaticBackupMutex.withLock {
        try {
            performBackup()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failure("Couldn't save the automatic backup. Check the selected folder and try again.") }
    }

    private suspend fun failure(message: String): Result {
        preferences.setLastError(message)
        return Result.failure(Data.Builder().putString("error", message).build())
    }

    private suspend fun performBackup(): Result {
        if (!preferences.isEnabled.first()) return Result.success()
        // Keep the delivery failure across startup and unrelated data changes.
        // Retry carries its own permission for one attempt; retain the error until
        // that attempt succeeds rather than clearing it while work is queued.
        if (!inputData.getBoolean(KEY_EXPLICIT_RETRY, false) && preferences.lastError.first() != null) {
            return Result.success()
        }
        val folderUriString = preferences.folderUri.first() ?: return failure("Choose a backup folder in Backup & Restore.")
        val passphrase = passphraseStore.getPassphrase() ?: return failure("Set a backup password in Backup & Restore.")

        val dir = DocumentFile.fromTreeUri(applicationContext, Uri.parse(folderUriString))
            ?: return failure("The backup folder is unavailable. Choose it again in Backup & Restore.")
        if (!dir.canWrite()) return failure("Petu can't write to the backup folder. Choose it again in Backup & Restore.")

        val override = preferences.shouldOverride.first()
        val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss-SSS", Locale.getDefault()).format(Date())
        val finalName = if (override) "petu_auto_backup.petu" else "petu_backup_$timestamp.petu"
        // Never stream into/delete the last known-good override file. A complete
        // timestamped replacement is written first; only then is the old file retired.
        val writeName = if (override) "petu_auto_backup_$timestamp.petu" else finalName
        val file = dir.createFile("application/octet-stream", writeName) ?: return failure("Couldn't create a backup file. Check the folder and available space.")

        val appVersionCode = applicationContext.packageManager
            .getPackageInfo(applicationContext.packageName, 0)
            .longVersionCode
            .toInt()

        val rawOutput = applicationContext.contentResolver.openOutputStream(file.uri)
            ?: run {
                file.delete()
                return failure("Couldn't open the backup file. Check the folder and try again.")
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
            return failure("Couldn't export the automatic backup. Your previous backup has been kept. Try again.")
        }

        preferences.setLastError(null)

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

    companion object {
        const val KEY_EXPLICIT_RETRY = "explicit_backup_retry"

        // Ordinary debounced work and explicit retry have separate unique names.
        // Check the gate only after the active export finishes so mutations queued
        // during a successful retry still produce a current backup.
        private val automaticBackupMutex = Mutex()
    }
}
