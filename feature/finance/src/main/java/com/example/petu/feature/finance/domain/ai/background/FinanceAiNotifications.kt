package com.example.petu.feature.finance.domain.ai.background

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.label

object FinanceAiNotifications {
    const val CHANNEL_ID = "finance.ai-analysis"
    const val CHANNEL_NAME = "Transaction analysis"
    const val CHANNEL_IMPORTANCE = NotificationManager.IMPORTANCE_DEFAULT

    fun notifyCompleted(context: Context, txn: Txn) {
        if (!canPost(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(txn.merchant.ifBlank { "Transaction analyzed" })
            .setContentText("Category: ${txn.category.label}")
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(txn.id.hashCode(), notification) }
    }

    private fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
}
