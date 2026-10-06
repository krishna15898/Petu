package com.example.petu.core.ai.provider.local

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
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
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException

/**
 * Resumable, checksum-verified local-model download. A network failure or user
 * cancellation deliberately leaves the .part file in app-private storage; retrying
 * sends an HTTP Range request and continues when the host supports it.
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

        val targetFile = ModelManager.fileFor(applicationContext, modelId)
        targetFile.parentFile?.mkdirs()
        val tmpFile = ModelManager.partFileFor(applicationContext, modelId)

        val expected = expectedModelBytes(localSpec.sizeMb)
        if (expected != null && tmpFile.length() > expected + DOWNLOAD_FREE_SPACE_HEADROOM_BYTES) {
            // A stale/corrupt partial from a prior catalog entry must not poison resume.
            tmpFile.delete()
        }
        val initialPartialBytes = tmpFile.length()
        val remaining = remainingDownloadBytes(localSpec.sizeMb, initialPartialBytes)
        val usable = targetFile.parentFile?.usableSpace ?: 0L
        if (!hasEnoughDownloadSpace(usable, remaining)) {
            return failure(
                "Not enough free storage for this model. Free some space and retry.",
                modelInfo.displayName,
            )
        }

        val initialPercent = expected?.takeIf { it > 0 }
            ?.let { ((tmpFile.length() * 100) / it).toInt().coerceIn(0, 99) }
            ?: 0
        setForeground(foregroundInfo(initialPercent, modelInfo.displayName))

        return try {
            downloadToFile(downloadUrl, tmpFile, modelInfo.displayName)

            localSpec.sha256?.let { expectedSha ->
                var actual = ChecksumVerifier.sha256Hex(tmpFile)
                if (!actual.equals(expectedSha, ignoreCase = true) && initialPartialBytes > 0L) {
                    // The upstream file behind a mutable URL can change while an old
                    // .part file is still on disk. A valid Range response would then
                    // produce old-prefix + new-suffix bytes. Retry once from byte zero
                    // before blaming the catalog or the network.
                    tmpFile.delete()
                    setProgress(workDataOf(KEY_PROGRESS_PERCENT to 0))
                    setForeground(foregroundInfo(0, modelInfo.displayName))
                    downloadToFile(downloadUrl, tmpFile, modelInfo.displayName)
                    actual = ChecksumVerifier.sha256Hex(tmpFile)
                }
                if (!actual.equals(expectedSha, ignoreCase = true)) {
                    tmpFile.delete()
                    return failure(
                        "Checksum mismatch after a fresh download (expected ${expectedSha.take(8)}…, got ${actual.take(8)}…). " +
                            "The model file may have changed upstream; update Petu or try again later.",
                        modelInfo.displayName,
                    )
                }
            }

            if (targetFile.exists() && !targetFile.delete()) {
                return failure("Could not replace the previous model file", modelInfo.displayName)
            }
            if (!tmpFile.renameTo(targetFile)) {
                return failure("Could not finalize downloaded model file", modelInfo.displayName)
            }

            showTerminalNotification("Model downloaded", "${modelInfo.displayName} is ready to use.", true)
            Result.success()
        } catch (cancelled: CancellationException) {
            // Keep the partial for a user-initiated retry.
            throw cancelled
        } catch (linkage: LinkageError) {
            // Dependency ABI mismatches (for example LiteRT-LM vs kotlinx.coroutines)
            // are Errors, not Exceptions. Keep the partial and fail gracefully so the
            // Settings row can explain the problem instead of WorkManager crashing.
            failure(
                "Local AI runtime mismatch. Update Petu and retry; the partial download was kept.",
                modelInfo.displayName,
            )
        } catch (e: Exception) {
            failure(
                "Download paused. Retry will resume it. ${e.message ?: "Network error"}",
                modelInfo.displayName,
            )
        }
    }

    private suspend fun downloadToFile(url: String, target: File, modelName: String) {
        var allowResume = true

        repeat(2) {
            val resumeFrom = if (allowResume) target.length().coerceAtLeast(0L) else 0L
            if (!allowResume && target.exists()) target.delete()
            var lastReportedPercent = -1
            var restartFresh = false

            httpClient.prepareGet(url) {
                // Byte ranges are defined over the stored representation. Avoid a
                // transparent content encoding changing the bytes under our checksum.
                header(HttpHeaders.AcceptEncoding, "identity")
                if (resumeFrom > 0) header(HttpHeaders.Range, "bytes=$resumeFrom-")
                onDownload { receivedForResponse, responseLength ->
                    val total = resumeFrom + receivedForResponse
                    val expectedTotal = responseLength?.takeIf { it > 0 }?.plus(resumeFrom)
                    if (expectedTotal != null && expectedTotal > 0) {
                        val percent = ((total * 100) / expectedTotal).toInt().coerceIn(0, 100)
                        if (percent != lastReportedPercent) {
                            lastReportedPercent = percent
                            setProgress(workDataOf(KEY_PROGRESS_PERCENT to percent))
                            setForeground(foregroundInfo(percent, modelName))
                        }
                    }
                }
            }.execute { response ->
                if (!response.status.isSuccess()) {
                    throw IOException("HTTP ${response.status.value}")
                }

                val partial = response.status == HttpStatusCode.PartialContent
                if (
                    resumeFrom > 0 &&
                    partial &&
                    contentRangeStart(response.headers[HttpHeaders.ContentRange]) != resumeFrom
                ) {
                    // Never append bytes unless the server proves they start exactly
                    // where our local prefix ends. Retry once as a clean download.
                    restartFresh = true
                    return@execute
                }

                val append = resumeFrom > 0 && partial
                copyDownloadChannelToFile(
                    channel = response.bodyAsChannel(),
                    target = target,
                    append = append,
                )
            }

            if (!restartFresh) return
            allowResume = false
        }

        throw IOException("Server returned an invalid resume range twice")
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
            .setContentIntent(modelSettingsContentIntent())
            .build()

    private fun foregroundInfo(progressPercent: Int, modelName: String): ForegroundInfo =
        ForegroundInfo(
            NOTIFICATION_ID,
            buildNotification(progressPercent, modelName),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )

    private fun failure(message: String, modelName: String): Result {
        showTerminalNotification("Model download failed", "$modelName: $message", false)
        return Result.failure(workDataOf(KEY_ERROR_MESSAGE to message))
    }

    private fun showTerminalNotification(title: String, text: String, success: Boolean) {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(if (success) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
            .setAutoCancel(true)
            .setOngoing(false)
            .setContentIntent(modelSettingsContentIntent())
            .build()
        val canPost =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        if (canPost) {
            runCatching { NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification) }
        }
    }

    private fun modelSettingsContentIntent(): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("petu://settings/ai-models")).apply {
            setPackage(applicationContext.packageName)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        return PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    companion object {
        const val KEY_MODEL_ID = "model_id"
        const val KEY_PROGRESS_PERCENT = "progress_percent"
        const val KEY_ERROR_MESSAGE = "error_message"
        private const val CHANNEL_ID = "ai.model_download"
        private const val NOTIFICATION_ID = 4201
    }
}
