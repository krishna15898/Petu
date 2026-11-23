package com.mrperfectlyfine.petu.core.ai.provider.local

import android.content.Context
import android.os.StatFs
import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.Operation
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Owns local model files and their resumable WorkManager downloads. */
@Singleton
class ModelManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val runtimeCompatibility: LocalRuntimeCompatibility = LocalRuntimeCompatibility(),
) {
    private val invalidations = MutableStateFlow(0)

    val isRuntimeCompatible: Boolean get() = runtimeCompatibility.isSupported

    /** Free bytes on the filesystem that actually holds model downloads. */
    fun availableStorageBytes(): Long? = try {
        StatFs(context.filesDir.absolutePath).availableBytes
    } catch (_: IllegalArgumentException) {
        null
    }

    fun isDownloaded(modelId: String): Boolean = localModelFile(modelId) != null
    fun localModelFile(modelId: String): File? =
        ModelCatalog.find(modelId)?.local?.let { fileFor(context, modelId).takeIf { it.exists() } }

    fun downloadState(modelId: String): Flow<ModelDownloadState> =
        combine(
            WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(uniqueWorkName(modelId)),
            invalidations,
        ) { infos, _ -> infos }.map { infos ->
            val info = infos.firstOrNull()
            when {
                isDownloaded(modelId) -> ModelDownloadState.Downloaded
                info == null -> ModelDownloadState.NotDownloaded
                info.state == WorkInfo.State.RUNNING ->
                    ModelDownloadState.Downloading(info.progress.getInt(ModelDownloadWorker.KEY_PROGRESS_PERCENT, 0))
                info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED ->
                    ModelDownloadState.Downloading(0, isQueued = true)
                info.state == WorkInfo.State.FAILED -> ModelDownloadState.Failed(
                    info.outputData.getString(ModelDownloadWorker.KEY_ERROR_MESSAGE) ?: "Download failed",
                )
                else -> ModelDownloadState.NotDownloaded
            }
        }

    fun requestDownload(modelId: String): Operation? {
        if (!isRuntimeCompatible) return null
        if (ModelCatalog.find(modelId)?.local == null) return null
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(workDataOf(ModelDownloadWorker.KEY_MODEL_ID to modelId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        // A replacement worker reuses the existing .part file rather than restarting
        // from zero, so retry/double-tap remains safe and cheap.
        return WorkManager.getInstance(context)
            .enqueueUniqueWork(uniqueWorkName(modelId), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelDownload(modelId: String) {
        // Cancellation keeps the .part file intentionally; a later retry resumes it.
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(modelId))
    }

    fun delete(modelId: String) {
        fileFor(context, modelId).delete()
        partFileFor(context, modelId).delete()
        invalidations.value++
    }

    companion object {
        private const val MODELS_DIR = "models"

        fun fileFor(context: Context, modelId: String): File =
            File(File(context.filesDir, MODELS_DIR), "$modelId.litertlm")

        fun partFileFor(context: Context, modelId: String): File =
            File(File(context.filesDir, MODELS_DIR), "$modelId.litertlm.part")

        private fun uniqueWorkName(modelId: String) = "model_download_$modelId"
    }
}
