package com.example.petu.core.ai.provider.local

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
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
        ensureNotificationChannel()

        val modelId = inputData.getString(KEY_MODEL_ID)
            ?: return failure("No model specified", "Local AI model")
        val modelInfo = ModelCatalog.find(modelId)
            ?: return failure("Unknown local model", modelId)
        val localSpec = modelInfo.local
            ?: return failure("This model cannot be downloaded", modelInfo.displayName)
        val downloadUrl = localSpec.downloadUrl
            ?: return failure("No download URL is configured", modelInfo.displayName)

        setForeground(foregroundInfo(0, modelInfo.displayName))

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
                    return failure("Checksum mismatch after download", modelInfo.displayName)
                }
            }

            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.delete()
                return failure("Could not finalize downloaded model file", modelInfo.displayName)
            }
            showTerminalNotification(
                title = "Model downloaded",
                text = "${modelInfo.displayName} is ready to use.",
                success = true,
            )
            Result.success()
        } catch (e: CancellationException) {
            tmpFile.delete()
            throw e
        } catch (e: Exception) {
            tmpFile.delete()
            failure(e.message ?: "Download failed", modelInfo.displayName)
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
                        val modelName = inputData.getString(KEY_MODEL_ID)
                            ?.let(ModelCatalog::find)
                            ?.displayName
                            ?: "Local AI model"
                        setForeground(foregroundInfo(percent, modelName))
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

    private fun buildNotification(progressPercent: Int, modelName: String): Notification =
        NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("Downloading $modelName")
            .setContentText("$progressPercent%")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setProgress(100, progressPercent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun foregroundInfo(progressPercent: Int, modelName: String): ForegroundInfo =
        ForegroundInfo(
            NOTIFICATION_ID,
            buildNotification(progressPercent, modelName),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )

    private fun failure(message: String, modelName: String): Result {
        showTerminalNotification(
            title = "Model download failed",
            text = "$modelName: $message",
            success = false,
        )
        return Result.failure(workDataOf(KEY_ERROR_MESSAGE to message))
    }

    private fun showTerminalNotification(title: String, text: String, success: Boolean) {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(
                if (success) android.R.drawable.stat_sys_download_done
                else android.R.drawable.stat_notify_error,
            )
            .setAutoCancel(true)
            .setOngoing(false)
            .build()
        val canPostNotification =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    applicationContext,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
        if (canPostNotification) {
            runCatching {
                NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
            }
        }
    }

    companion object {
        const val KEY_MODEL_ID = "model_id"
        const val KEY_PROGRESS_PERCENT = "progress_percent"
        const val KEY_ERROR_MESSAGE = "error_message"
        private const val CHANNEL_ID = "ai.model_download"
        private const val NOTIFICATION_ID = 4201
    }
}
