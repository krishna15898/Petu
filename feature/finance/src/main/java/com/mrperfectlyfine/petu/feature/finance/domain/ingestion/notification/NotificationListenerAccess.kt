package com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat

/**
 * Checks/requests the "Notification access" special access
 * [NotificationListenerServiceImpl] needs. There's no in-app permission dialog for
 * this (unlike a manifest runtime permission) - granting/revoking only happens
 * through a system settings screen.
 */
object NotificationListenerAccess {

    fun isEnabled(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /** Mirrors GoogleHealthConnectLauncher's try/catch+Toast fallback for launching outside the normal permission flow. */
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
