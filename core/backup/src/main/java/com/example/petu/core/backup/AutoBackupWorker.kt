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
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Debounced by [AutoBackupScheduler]; does nothing if auto-backup isn't configured. */
@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val backupEngine: BackupEngine,
    private val contributorRegistry: BackupContributorRegistry,
    private val preferences: AutoBackupPreferences,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!preferences.isEnabled.first()) return Result.success()
        val folderUriString = preferences.folderUri.first() ?: return Result.success()

        val dir = DocumentFile.fromTreeUri(applicationContext, Uri.parse(folderUriString))
            ?: return Result.failure()
        if (!dir.canWrite()) return Result.failure()

        val fileName = if (preferences.shouldOverride.first()) {
            "petu_auto_backup.zip"
        } else {
            "petu_backup_${SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(Date())}.zip"
        }
        dir.findFile(fileName)?.delete()
        val file = dir.createFile("application/zip", fileName) ?: return Result.failure()

        val appVersionCode = applicationContext.packageManager
            .getPackageInfo(applicationContext.packageName, 0)
            .longVersionCode
            .toInt()

        val outputStream = applicationContext.contentResolver.openOutputStream(file.uri)
            ?: return Result.failure()

        val exportResult = outputStream.use {
            backupEngine.export(it, contributorRegistry.all, appVersionCode)
        }

        return when (exportResult) {
            is AppResult.Success -> Result.success()
            is AppResult.Failure -> Result.retry()
        }
    }
}
