package com.example.petu.feature.investments.domain.ingestion.notification

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat

/**
 * Checks/requests the "Notification access" special access
 * [InvestmentsNotificationListenerServiceImpl] needs - own copy of finance's
 * identically-shaped `NotificationListenerAccess` (ADR-010). Each listener service
 * shows up as its own separate entry in the system settings screen this opens.
 */
object InvestmentsNotificationListenerAccess {

    fun isEnabled(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun openSettings(context: Context) {
        try {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(
                context,
                "Couldn't open notification access settings on this device.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
}
