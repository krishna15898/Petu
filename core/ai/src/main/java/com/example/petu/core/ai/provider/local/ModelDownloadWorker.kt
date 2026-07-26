package com.example.petu.core.ai.provider.local

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.core.ai.di.ModelDownloadHttpClient
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import io.ktor.client.HttpClient
import io.ktor.client.plugins.onDownload
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Downloads one [ModelCatalog] local model to app-private storage, verifying its
 * SHA-256 before the file is considered usable. Streams straight to disk (models
 * are ~1.5GB, too big to buffer in memory) and reports progress via [setProgress]
 * so [ModelManager.downloadState] can surface it.
 *
 * Runs as a foreground service (`setForeground`) for the whole download: a ~1.5GB
 * transfer over a real connection routinely takes well past WorkManager's ~10-minute
 * background-execution window, so without this the download would get killed (and,
 * since there's no partial-resume support, restart from 0%) the moment the app
 * leaves the foreground. `POST_NOTIFICATIONS` not being granted doesn't fail
 * `setForeground` - the service just runs without a visible notification.
 */
@HiltWorker
class ModelDownloadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    @ModelDownloadHttpClient private val httpClient: HttpClient,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val modelId = inputData.getString(KEY_MODEL_ID)
            ?: return Result.failure(workDataOf(KEY_ERROR_MESSAGE to "No modelId in input data"))
        val localSpec = ModelCatalog.find(modelId)?.local
            ?: return Result.failure(workDataOf(KEY_ERROR_MESSAGE to "Unknown local model: $modelId"))
        val downloadUrl = localSpec.downloadUrl
            ?: return Result.failure(workDataOf(KEY_ERROR_MESSAGE to "No downloadUrl for $modelId"))

        ensureNotificationChannel()
        setForeground(foregroundInfo(0))

        val targetFile = ModelManager.fileFor(applicationContext, modelId)
        targetFile.parentFile?.mkdirs()
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.part")

        return try {
            downloadToFile(downloadUrl, tmpFile)

            val expectedSha256 = localSpec.sha256
            if (expectedSha256 != null) {
                val actualSha256 = ChecksumVerifier.sha256Hex(tmpFile)
                if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    tmpFile.delete()
                    return Result.failure(workDataOf(KEY_ERROR_MESSAGE to "Checksum mismatch after download"))
                }
            }

            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.delete()
                return Result.failure(workDataOf(KEY_ERROR_MESSAGE to "Could not finalize downloaded model file"))
            }
            Result.success()
        } catch (e: CancellationException) {
            tmpFile.delete()
            throw e
        } catch (e: Exception) {
            tmpFile.delete()
            Result.failure(workDataOf(KEY_ERROR_MESSAGE to (e.message ?: "Download failed")))
        }
    }

    private suspend fun downloadToFile(url: String, target: File) {
        var lastReportedPercent = -1
        httpClient.prepareGet(url) {
            onDownload { bytesSentTotal, contentLength ->
                if (contentLength != null && contentLength > 0) {
                    val percent = ((bytesSentTotal * 100) / contentLength).toInt().coerceIn(0, 100)
                    if (percent != lastReportedPercent) {
                        lastReportedPercent = percent
                        setProgress(workDataOf(KEY_PROGRESS_PERCENT to percent))
                        setForeground(foregroundInfo(percent))
                    }
                }
            }
        }.execute { response ->
            // ByteReadChannel -> blocking InputStream so a plain stdlib copyTo can
            // stream straight to disk without buffering the ~1.5GB body in memory.
            withContext(Dispatchers.IO) {
                response.bodyAsChannel().toInputStream().use { input ->
                    target.outputStream().use { out -> input.copyTo(out) }
                }
            }
        }
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManager.IMPORTANCE_LOW)
            .setName("Local AI model download")
            .build()
        NotificationManagerCompat.from(applicationContext).createNotificationChannel(channel)
    }

    private fun buildNotification(progressPercent: Int): Notification =
        NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("Downloading local AI model")
            .setContentText("$progressPercent%")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setProgress(100, progressPercent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun foregroundInfo(progressPercent: Int): ForegroundInfo =
        ForegroundInfo(NOTIFICATION_ID, buildNotification(progressPercent), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

    companion object {
        const val KEY_MODEL_ID = "model_id"
        const val KEY_PROGRESS_PERCENT = "progress_percent"
        const val KEY_ERROR_MESSAGE = "error_message"
        private const val CHANNEL_ID = "ai.model_download"
        private const val NOTIFICATION_ID = 4201
    }
}
