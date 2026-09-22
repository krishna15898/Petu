package com.example.petu.feature.finance.domain.ai

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object FinanceAiNotifications {
    const val CHANNEL_ID = "finance.ai_analysis"
    const val CHANNEL_NAME = "Transaction analysis"
    const val CHANNEL_IMPORTANCE = NotificationManager.IMPORTANCE_DEFAULT
    const val CHANNEL_DESCRIPTION = "Background local-AI transaction enrichment"

    fun ensureChannel(context: Context) {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, CHANNEL_IMPORTANCE)
            .setName(CHANNEL_NAME)
            .setDescription(CHANNEL_DESCRIPTION)
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    /** Deliberately generic: do not expose financial details on the lock screen. */
    fun foreground(context: Context): Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Analyzing transaction locally")
            .setContentText("Petu is improving the transaction title and category.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(0, 0, true)
            .build()

    fun showCompleted(context: Context, txnId: Long) =
        show(
            context,
            completionId(txnId),
            "Transaction analysis finished",
            "Open Spends to review the updated transaction.",
            success = true,
        )

    fun showFailed(context: Context, txnId: Long) =
        show(
            context,
            completionId(txnId),
            "Transaction analysis needs attention",
            "Open Spends to review or retry the transaction.",
            success = false,
        )

    private fun show(context: Context, id: Int, title: String, text: String, success: Boolean) {
        if (!canPost(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(if (success) android.R.drawable.stat_notify_sync_noanim else android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun foregroundNotificationId(txnId: Long): Int = 71_000 + (txnId % 8_000).toInt()
    private fun completionId(txnId: Long): Int = 79_000 + (txnId % 8_000).toInt()
}
