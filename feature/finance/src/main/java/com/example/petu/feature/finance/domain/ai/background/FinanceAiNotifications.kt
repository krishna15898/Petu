package com.example.petu.feature.finance.domain.ai.background

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.label

object FinanceAiNotifications {
    const val CHANNEL_ID = "finance.ai-analysis"
    const val CHANNEL_NAME = "Transaction analysis"
    const val CHANNEL_IMPORTANCE = NotificationManager.IMPORTANCE_DEFAULT

    const val PROCESSING_CHANNEL_ID = "finance.ai-processing"
    const val PROCESSING_CHANNEL_NAME = "Transaction analysis progress"
    const val PROCESSING_CHANNEL_IMPORTANCE = NotificationManager.IMPORTANCE_LOW

    fun foregroundInfo(context: Context, job: FinanceAiJob): ForegroundInfo {
        val notification = NotificationCompat.Builder(context, PROCESSING_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Analyzing transaction locally")
            .setContentText(job.initialMerchant.ifBlank { "Finishing transaction details" })
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        return ForegroundInfo(
            notificationId(job.id),
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    fun notifyCompleted(context: Context, txn: Txn, jobId: String) {
        if (!canPost(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(txn.merchant.ifBlank { "Transaction analyzed" })
            .setContentText("Category: ${txn.category.label}")
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId(jobId), notification)
        }
    }

    fun cancelProcessing(context: Context, jobId: String) {
        runCatching { NotificationManagerCompat.from(context).cancel(notificationId(jobId)) }
    }

    private fun notificationId(jobId: String): Int = 41_000 + (jobId.hashCode() and 0x0FFF)

    private fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
}
