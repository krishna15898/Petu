package com.example.petu.core.ai.provider.local

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns local-model files on disk (app-private storage, never on shared/external
 * storage) and drives their download via WorkManager. Per ADR-004, downloads are
 * explicit (never automatic) and wifi-gated (NetworkType.UNMETERED) - a ~1.5GB
 * model on a metered connection is a real cost to spring on someone.
 */
@Singleton
class ModelManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {

    fun isDownloaded(modelId: String): Boolean = fileFor(context, modelId).exists()

    /** The on-disk path for a downloaded model, or null if it hasn't been downloaded (yet). */
    fun localModelFile(modelId: String): File? = fileFor(context, modelId).takeIf { it.exists() }

    fun downloadState(modelId: String): Flow<ModelDownloadState> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(uniqueWorkName(modelId)).map { infos ->
            // Unique work, so there's at most one relevant WorkInfo at a time.
            val info = infos.firstOrNull()
            when {
                isDownloaded(modelId) -> ModelDownloadState.Downloaded
                info == null -> ModelDownloadState.NotDownloaded
                info.state == WorkInfo.State.RUNNING ->
                    ModelDownloadState.Downloading(info.progress.getInt(ModelDownloadWorker.KEY_PROGRESS_PERCENT, 0))
                info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED ->
                    ModelDownloadState.Downloading(0)
                info.state == WorkInfo.State.FAILED -> ModelDownloadState.Failed(
                    info.outputData.getString(ModelDownloadWorker.KEY_ERROR_MESSAGE) ?: "Download failed",
                )
                else -> ModelDownloadState.NotDownloaded
            }
        }

    fun requestDownload(modelId: String) {
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(workDataOf(ModelDownloadWorker.KEY_MODEL_ID to modelId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
            .build()
        // REPLACE (not KEEP) so retrying after a Failed state - or a stray double-tap
        // of the Download button - always starts a fresh attempt, same policy
        // AutoBackupScheduler uses for the same "collapse repeats into one fresh
        // job" reasoning.
        WorkManager.getInstance(context).enqueueUniqueWork(uniqueWorkName(modelId), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelDownload(modelId: String) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(modelId))
    }

    fun delete(modelId: String) {
        fileFor(context, modelId).delete()
    }

    companion object {
        private const val MODELS_DIR = "models"

        fun fileFor(context: Context, modelId: String): File =
            File(File(context.filesDir, MODELS_DIR), "$modelId.litertlm")

        private fun uniqueWorkName(modelId: String) = "model_download_$modelId"
    }
}
