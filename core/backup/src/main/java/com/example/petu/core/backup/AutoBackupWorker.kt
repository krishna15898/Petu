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
    private val stateGate: BackupStateGate,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = automaticBackupMutex.withLock {
        try {
            val expected = inputData.takeIf { it.keyValueMap.containsKey(KEY_EXPECTED_GENERATION) }
                ?.getLong(KEY_EXPECTED_GENERATION, -1)
            val generation = stateGate.withStableState(expectedGeneration = expected) { expected ?: stateGate.state.value.generation }
            stateGate.withCommandGeneration(generation) {
                try { performBackup() }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (blocked: BackupStateException) { blockedResult(blocked) }
                catch (_: Exception) { failure("Couldn't save the automatic backup. Check the selected folder and try again.") }
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (blocked: BackupStateException) { blockedResult(blocked) }
    }

    private fun blockedResult(blocked: BackupStateException): Result =
        Result.failure(Data.Builder().putString("error", blocked.message).build())

    private suspend fun failure(message: String): Result {
        stateGate.withStableState { preferences.setLastError(message) }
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

        val override = preferences.shouldOverride.first()
        val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss-SSS", Locale.getDefault()).format(Date())
        val finalName = if (override) "petu_auto_backup.petu" else "petu_backup_$timestamp.petu"
        // Never stream into/delete the last known-good override file. A complete
        // timestamped replacement is written first; only then is the old file retired.
        val writeName = if (override) "petu_auto_backup_$timestamp.petu" else finalName
        val appVersionCode = applicationContext.packageManager
            .getPackageInfo(applicationContext.packageName, 0)
            .longVersionCode
            .toInt()

        var directory: DocumentFile? = null
        var written: DocumentFile? = null
        var destinationError: String? = null
        fun cannotWrite(message: String): Nothing {
            destinationError = message
            throw java.io.IOException(message)
        }
        val exportResult = try {
            backupEngine.export(
                destination = {
                    val dir = DocumentFile.fromTreeUri(applicationContext, Uri.parse(folderUriString))
                        ?: cannotWrite("The backup folder is unavailable. Choose it again in Backup & Restore.")
                    if (!dir.canWrite()) cannotWrite("Petu can't write to the backup folder. Choose it again in Backup & Restore.")
                    directory = dir
                    val file = dir.createFile("application/octet-stream", writeName)
                        ?: cannotWrite("Couldn't create a backup file. Check the folder and available space.")
                    written = file
                    val raw = applicationContext.contentResolver.openOutputStream(file.uri)
                        ?: cannotWrite("Couldn't open the backup file. Check the folder and try again.")
                    try { backupCrypto.encryptingStream(raw, passphrase) }
                    catch (failure: Throwable) { raw.close(); throw failure }
                },
                contributors = contributorRegistry.all,
                appVersionCode = appVersionCode,
            )
        } catch (cancelled: CancellationException) {
            written?.delete()
            throw cancelled
        }

        if (exportResult is AppResult.Failure) {
            written?.delete()
            return failure(destinationError ?: "Couldn't export the automatic backup. Your previous backup has been kept. Try again.")
        }

        return stateGate.withStableState {
            preferences.setLastError(null)
            if (override) {
                val previous = checkNotNull(directory).findFile(finalName)
                if (previous != null && !previous.delete()) return@withStableState Result.success()
                // Keep the complete timestamped archive when a provider cannot rename.
                checkNotNull(written).renameTo(finalName)
            }
            Result.success()
        }
    }

    companion object {
        const val KEY_EXPLICIT_RETRY = "explicit_backup_retry"
        const val KEY_EXPECTED_GENERATION = "backup_command_generation"

        // Ordinary debounced work and explicit retry have separate unique names.
        // Check the gate only after the active export finishes so mutations queued
        // during a successful retry still produce a current backup.
        private val automaticBackupMutex = Mutex()
    }
}
